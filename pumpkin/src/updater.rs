use serde::Deserialize;
use std::sync::RwLock;

pub const UPDATES_API_URL: &str =
    "https://demonz.org/api/projects/redstonereboot/updates?platform=pumpkin&channel=stable";

#[derive(Debug, Clone, Deserialize, PartialEq, Default)]
pub struct UpdateDownload {
    pub url: Option<String>,
    pub direct_url: Option<String>,
    pub file_name: Option<String>,
}

#[derive(Debug, Clone, Deserialize, PartialEq, Default)]
pub struct UpdateChangelogEntry {
    pub version: Option<String>,
    pub notes: Option<String>,
}

#[derive(Debug, Clone, Deserialize, PartialEq, Default)]
pub struct UpdateChangelog {
    pub latest: Option<UpdateChangelogEntry>,
}

#[derive(Debug, Clone, Deserialize, PartialEq, Default)]
pub struct UpdateResponse {
    pub current_version: Option<String>,
    pub latest_version: String,
    pub has_update: bool,
    pub update_type: Option<String>,
    pub platform: Option<String>,
    pub download: Option<UpdateDownload>,
    pub changelog: Option<UpdateChangelog>,
}

static CACHED_UPDATE: RwLock<Option<UpdateResponse>> = RwLock::new(None);

pub fn get_cached_update() -> Option<UpdateResponse> {
    CACHED_UPDATE.read().ok()?.clone()
}

pub fn set_cached_update(update: UpdateResponse) {
    if let Ok(mut lock) = CACHED_UPDATE.write() {
        *lock = Some(update);
    }
}

pub fn is_newer_version(current: &str, candidate: &str) -> bool {
    let curr_nums = parse_version_numbers(current);
    let cand_nums = parse_version_numbers(candidate);

    let max_len = curr_nums.len().max(cand_nums.len());
    for i in 0..max_len {
        let curr = curr_nums.get(i).copied().unwrap_or(0);
        let cand = cand_nums.get(i).copied().unwrap_or(0);
        if cand != curr {
            return cand > curr;
        }
    }
    false
}

fn parse_version_numbers(v: &str) -> Vec<u32> {
    let clean = v.trim().trim_start_matches(['v', 'V']);
    let base = clean.split('-').next().unwrap_or(clean);
    base.split('.')
        .filter_map(|part| part.parse::<u32>().ok())
        .collect()
}

pub fn latest_modrinth_version(json: &str) -> Option<String> {
    let value: serde_json::Value = serde_json::from_str(json).ok()?;
    latest_modrinth_version_value(&value)
}

fn latest_modrinth_version_value(value: &serde_json::Value) -> Option<String> {
    let items = value.as_array()?;
    let mut latest: Option<String> = None;
    for item in items {
        let Some(version) = item.get("version_number").and_then(|v| v.as_str()) else {
            continue;
        };
        let is_newer = match &latest {
            None => true,
            Some(current_latest) => is_newer_version(current_latest, version),
        };
        if is_newer {
            latest = Some(version.to_string());
        }
    }
    latest
}

#[cfg(target_os = "wasi")]
async fn http_get_text(url: &str) -> Result<String, String> {
    use wasip3::http::types::{
        ErrorCode, Headers, Method, Request, RequestOptions, Scheme, Trailers,
    };
    use wasip3::wit_bindgen::StreamResult;

    let rest = url
        .strip_prefix("https://")
        .ok_or_else(|| "URL must use https".to_string())?;
    let (authority, path) = match rest.split_once('/') {
        Some((authority, remainder)) => (authority, format!("/{}", remainder)),
        None => (rest, "/".to_string()),
    };

    let headers = Headers::new();
    headers
        .append("User-Agent", b"DemonZDevelopment/RedstoneReboot-Pumpkin")
        .map_err(|error| format!("{:?}", error))?;

    let options = RequestOptions::new();
    let _ = options.set_connect_timeout(Some(5_000_000_000u64));

    let (trailers_writer, trailers_reader) =
        wasip3::wit_future::new(|| Ok::<Option<Trailers>, ErrorCode>(None));
    let (request, _transmission) = Request::new(headers, None, trailers_reader, Some(options));
    request
        .set_method(&Method::Get)
        .map_err(|_| "Invalid HTTP method".to_string())?;
    request
        .set_scheme(Some(&Scheme::Https))
        .map_err(|_| "Invalid HTTP scheme".to_string())?;
    request
        .set_authority(Some(authority))
        .map_err(|_| "Invalid HTTP authority".to_string())?;
    request
        .set_path_with_query(Some(&path))
        .map_err(|_| "Invalid HTTP path".to_string())?;
    let _ = trailers_writer.write(Ok(None)).await;

    let response = wasip3::http::client::send(request)
        .await
        .map_err(|error| format!("{:?}", error))?;
    let status = response.get_status_code();

    let (_result_writer, result_reader) = wasip3::wit_future::new(|| Ok(()));
    let (mut stream, _trailers) =
        wasip3::http::types::Response::consume_body(response, result_reader);

    let mut body = Vec::new();
    loop {
        let (result, chunk) = stream.read(Vec::with_capacity(16 * 1024)).await;
        match result {
            StreamResult::Complete(_) => body.extend_from_slice(&chunk),
            StreamResult::Dropped => break,
            StreamResult::Cancelled => {
                return Err("HTTP response stream cancelled".to_string());
            }
        }
    }

    if status != 200 {
        return Err(format!("Server returned HTTP {}", status));
    }
    String::from_utf8(body).map_err(|error| format!("Invalid UTF-8 response: {}", error))
}

#[cfg(target_os = "wasi")]
async fn fetch_modrinth_latest_version() -> Result<Option<String>, String> {
    let body = http_get_text("https://api.modrinth.com/v2/project/redstonereboot/version").await?;
    Ok(latest_modrinth_version(&body))
}

#[cfg(target_os = "wasi")]
async fn fetch_demonz_update(current_version: &str) -> Result<UpdateResponse, String> {
    let target_url = format!("{}&version={}", UPDATES_API_URL, current_version);
    let body = http_get_text(&target_url).await?;
    let parsed: UpdateResponse = serde_json::from_str(&body)
        .map_err(|error| format!("Failed to parse JSON response: {}", error))?;
    set_cached_update(parsed.clone());
    Ok(parsed)
}

#[cfg(target_os = "wasi")]
pub async fn fetch_updates_async(current_version: &str) -> Result<UpdateResponse, String> {
    let modrinth_latest = fetch_modrinth_latest_version().await.ok().flatten();
    match fetch_demonz_update(current_version).await {
        Ok(mut parsed) => {
            if let Some(latest) =
                modrinth_latest.filter(|version| is_newer_version(&parsed.latest_version, version))
            {
                parsed.latest_version = latest;
                parsed.has_update = true;
                parsed.download = Some(UpdateDownload {
                    url: Some("https://modrinth.com/mod/redstonereboot".to_string()),
                    direct_url: None,
                    file_name: None,
                });
            }
            set_cached_update(parsed.clone());
            Ok(parsed)
        }
        Err(error) => {
            if let Some(latest) =
                modrinth_latest.filter(|version| is_newer_version(current_version, version))
            {
                let parsed = UpdateResponse {
                    current_version: Some(current_version.to_string()),
                    latest_version: latest,
                    has_update: true,
                    update_type: None,
                    platform: Some("pumpkin".to_string()),
                    download: Some(UpdateDownload {
                        url: Some("https://modrinth.com/mod/redstonereboot".to_string()),
                        direct_url: None,
                        file_name: None,
                    }),
                    changelog: None,
                };
                set_cached_update(parsed.clone());
                Ok(parsed)
            } else {
                Err(error)
            }
        }
    }
}

#[cfg(not(target_os = "wasi"))]
pub async fn fetch_updates_async(_current_version: &str) -> Result<UpdateResponse, String> {
    Err("Update checking over WASI HTTP is only available on wasi targets".to_string())
}

pub async fn check_and_log_async(current_version: &str) {
    let result = fetch_updates_async(current_version).await;
    match &result {
        Ok(update) => {
            if update.has_update || is_newer_version(current_version, &update.latest_version) {
                let direct_url = update
                    .download
                    .as_ref()
                    .and_then(|d| d.direct_url.as_deref())
                    .or_else(|| update.download.as_ref().and_then(|d| d.url.as_deref()))
                    .unwrap_or("https://demonz.org/projects/redstonereboot");

                pumpkin_plugin_api::logging::log(
                    pumpkin_plugin_api::logging::LogLevel::Info,
                    "==========================================",
                );
                pumpkin_plugin_api::logging::log(
                    pumpkin_plugin_api::logging::LogLevel::Info,
                    "A new version of RedstoneReboot for Pumpkin is available!",
                );
                pumpkin_plugin_api::logging::log(
                    pumpkin_plugin_api::logging::LogLevel::Info,
                    &format!("Current version: {}", current_version),
                );
                pumpkin_plugin_api::logging::log(
                    pumpkin_plugin_api::logging::LogLevel::Info,
                    &format!("Latest version:  {}", update.latest_version),
                );
                pumpkin_plugin_api::logging::log(
                    pumpkin_plugin_api::logging::LogLevel::Info,
                    &format!("Download: {}", direct_url),
                );
                pumpkin_plugin_api::logging::log(
                    pumpkin_plugin_api::logging::LogLevel::Info,
                    "==========================================",
                );
            } else {
                pumpkin_plugin_api::logging::log(
                    pumpkin_plugin_api::logging::LogLevel::Info,
                    &format!("RedstoneReboot is up to date (v{}).", current_version),
                );
            }
        }
        Err(err) => {
            pumpkin_plugin_api::logging::log(
                pumpkin_plugin_api::logging::LogLevel::Warn,
                &format!("RedstoneReboot update check skipped: {}", err),
            );
        }
    }
}
