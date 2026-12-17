use serde::Deserialize;
use std::sync::RwLock;

pub const UPDATES_API_URL: &str =
    "https://demonz.org/api/projects/redstonereboot/updates?platform=pumpkin&channel=stable";
#[cfg(target_arch = "wasm32")]
const MAX_REDIRECTS: usize = 4;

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
    let Some((curr_nums, curr_pre)) = parse_semver(current) else {
        return false;
    };
    let Some((cand_nums, cand_pre)) = parse_semver(candidate) else {
        return false;
    };

    let max_len = curr_nums.len().max(cand_nums.len());
    for i in 0..max_len {
        let curr = curr_nums.get(i).copied().unwrap_or(0);
        let cand = cand_nums.get(i).copied().unwrap_or(0);
        if cand != curr {
            return cand > curr;
        }
    }

    match (curr_pre, cand_pre) {
        (Some(_), None) => true,
        (None, Some(_)) => false,
        (Some(curr_tag), Some(cand_tag)) => cand_tag > curr_tag,
        (None, None) => false,
    }
}

fn parse_semver(v: &str) -> Option<(Vec<u32>, Option<String>)> {
    let clean = v.trim().trim_start_matches(['v', 'V']);
    if clean.is_empty() {
        return None;
    }
    let without_build = clean.split('+').next().unwrap_or(clean);
    let (base, pre) = match without_build.split_once('-') {
        Some((b, p)) => (
            b,
            if p.trim().is_empty() {
                None
            } else {
                Some(p.trim().to_ascii_lowercase())
            },
        ),
        None => (without_build, None),
    };

    let mut nums = Vec::new();
    for part in base.split('.') {
        nums.push(part.parse::<u32>().ok()?);
    }
    if nums.is_empty() {
        return None;
    }
    Some((nums, pre))
}

pub fn resolve_redirect_url(current_url: &str, location: &str) -> Result<String, String> {
    let trimmed = location.trim();
    if trimmed.is_empty() {
        return Err("Empty redirect location".to_string());
    }
    if trimmed.starts_with("https://") {
        return Ok(trimmed.to_string());
    }
    if trimmed.starts_with("http://") {
        return Err("Redirect target must use https".to_string());
    }
    let rest = current_url
        .strip_prefix("https://")
        .ok_or_else(|| "Current URL must use https".to_string())?;
    let authority = rest.split('/').next().unwrap_or(rest);
    if trimmed.starts_with('/') {
        Ok(format!("https://{}{}", authority, trimmed))
    } else {
        Ok(format!("https://{}/{}", authority, trimmed))
    }
}

#[cfg(target_os = "wasi")]
async fn http_get_once(url: &str) -> Result<(u16, Option<String>, String), String> {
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
    drop(trailers_writer);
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

    let response = wasip3::http::client::send(request)
        .await
        .map_err(|error| format!("{:?}", error))?;
    let status = response.get_status_code();
    let location = response
        .get_headers()
        .copy_all()
        .into_iter()
        .find(|(name, _)| name.eq_ignore_ascii_case("location"))
        .and_then(|(_, val)| String::from_utf8(val).ok());

    let (result_writer, result_reader) = wasip3::wit_future::new(|| Ok(()));
    let (mut stream, trailers) =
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
    let _ = trailers.await;
    drop(result_writer);

    let text =
        String::from_utf8(body).map_err(|error| format!("Invalid UTF-8 response: {}", error))?;
    Ok((status, location, text))
}

#[cfg(target_os = "wasi")]
async fn http_get_text(url: &str) -> Result<String, String> {
    let mut current_url = url.to_string();
    for _ in 0..=MAX_REDIRECTS {
        let (status, location, body) = http_get_once(&current_url).await?;
        if matches!(status, 301 | 302 | 303 | 307 | 308) {
            let next_location = location
                .ok_or_else(|| format!("Redirect HTTP {} missing Location header", status))?;
            current_url = resolve_redirect_url(&current_url, &next_location)?;
            continue;
        }
        if status != 200 {
            return Err(format!("Server returned HTTP {}", status));
        }
        return Ok(body);
    }
    Err("Too many HTTP redirects".to_string())
}

#[cfg(target_os = "wasi")]
pub async fn fetch_updates_async(current_version: &str) -> Result<UpdateResponse, String> {
    let target_url = format!("{}&current_version={}", UPDATES_API_URL, current_version);
    let body = http_get_text(&target_url).await?;
    let mut parsed = serde_json::from_str::<UpdateResponse>(&body)
        .map_err(|error| format!("Failed to parse JSON response: {}", error))?;
    parsed.has_update =
        parsed.has_update || is_newer_version(current_version, &parsed.latest_version);
    set_cached_update(parsed.clone());
    Ok(parsed)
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
