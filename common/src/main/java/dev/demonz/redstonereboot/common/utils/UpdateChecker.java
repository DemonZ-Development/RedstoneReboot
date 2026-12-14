package dev.demonz.redstonereboot.common.utils;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Scanner;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class UpdateChecker {

    private static final Pattern VERSION_PATTERN =
        Pattern.compile("\"version_number\"\\s*:\\s*\"([^\"]+)\"");

    private static final Pattern LOADER_VERSION_PATTERN =
        Pattern.compile("\"loaders\"\\s*:\\s*\\[(.*?)\\].*?\"version_number\"\\s*:\\s*\"([^\"]+)\"", Pattern.DOTALL);

    private static final Pattern DEMONZ_PLATFORM_PATTERN =
        Pattern.compile("\"platform\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"version\"\\s*:\\s*\"([^\"]+)\"");

    public record DemonzUpdate(String version, String downloadUrl, String fileName, String checksum) {
    }

    private record UpdateCandidate(String version, String source, String downloadUrl) {
    }

    private final String projectId;
    private final String currentVersion;
    private final Logger logger;
    private final String platformLoader;
    private final String demonzPlatform;
    private final String minecraftVersion;
    private final Supplier<String> updateSourceSupplier;
    private final IntSupplier updateIntervalSupplier;
    private volatile String latestVersion;
    private volatile String latestDownloadUrl;
    private volatile String latestSource;
    private volatile boolean updateAvailable;
    private volatile dev.demonz.redstonereboot.common.scheduler.ScheduledTaskHandle periodicCheckTask;

    public UpdateChecker(String projectId, String currentVersion, Logger logger) {
        this(projectId, currentVersion, logger, null);
    }

    public UpdateChecker(String projectId, String currentVersion, Logger logger, String platformLoader) {
        this(projectId, currentVersion, logger, platformLoader, null, null, platformLoader, null);
    }

    public UpdateChecker(
        String projectId,
        String currentVersion,
        Logger logger,
        String platformLoader,
        Supplier<String> updateSourceSupplier,
        IntSupplier updateIntervalSupplier,
        String demonzPlatform
    ) {
        this(projectId, currentVersion, logger, platformLoader, updateSourceSupplier, updateIntervalSupplier, demonzPlatform, null);
    }

    public UpdateChecker(
        String projectId,
        String currentVersion,
        Logger logger,
        String platformLoader,
        Supplier<String> updateSourceSupplier,
        IntSupplier updateIntervalSupplier,
        String demonzPlatform,
        String minecraftVersion
    ) {
        this.projectId = projectId;
        this.currentVersion = currentVersion;
        this.logger = logger;
        this.platformLoader = platformLoader != null ? platformLoader.toLowerCase(Locale.ROOT) : null;
        this.updateSourceSupplier = updateSourceSupplier;
        this.updateIntervalSupplier = updateIntervalSupplier;
        this.demonzPlatform = demonzPlatform != null ? demonzPlatform.toLowerCase(Locale.ROOT) : null;
        this.minecraftVersion = minecraftVersion;
    }

    public CompletableFuture<Void> checkForUpdates() {
        return checkForUpdates(false);
    }

    public CompletableFuture<Void> checkForUpdates(boolean silent) {
        return CompletableFuture.runAsync(() -> {
            String sourcePreference = updateSourceSupplier == null ? "auto" : updateSourceSupplier.get();
            String preference = sourcePreference == null ? "auto" : sourcePreference.trim().toLowerCase(Locale.ROOT);

            UpdateCandidate demonZCandidate = null;
            UpdateCandidate modrinthCandidate = null;
            if (!preference.equals("modrinth")) {
                demonZCandidate = fetchDemonZUpdate();
            }
            if (!preference.equals("demonz")) {
                modrinthCandidate = fetchModrinthUpdate();
            }

            UpdateCandidate best = newerCandidate(demonZCandidate, modrinthCandidate);
            if (best != null && (preference.equals("demonz") || preference.equals("modrinth"))) {
                best = preference.equals("demonz") ? demonZCandidate : modrinthCandidate;
            }

            if (best == null) {
                latestVersion = null;
                latestDownloadUrl = null;
                latestSource = null;
                updateAvailable = false;
                return;
            }

            latestVersion = best.version();
            latestSource = best.source();
            latestDownloadUrl = best.downloadUrl();
            updateAvailable = isNewerVersion(currentVersion, latestVersion);

            if (updateAvailable) {
                logger.info("==========================================");
                logger.info("A new version of RedstoneReboot is available!");
                logger.info("Current version: " + currentVersion);
                logger.info("Latest version:  " + latestVersion);
                logger.info("Source: " + best.source());
                if (best.downloadUrl() != null && !best.downloadUrl().isBlank()) {
                    logger.info("Download it at: " + best.downloadUrl());
                }
                logger.info("==========================================");
            } else if (!silent) {
                logger.info("RedstoneReboot is up to date (v" + currentVersion + ").");
            }
        });
    }

    private UpdateCandidate fetchDemonZUpdate() {
        if (demonzPlatform == null || demonzPlatform.isBlank()) {
            return null;
        }
        HttpURLConnection conn = null;
        try {
            String encodedPlatform = java.net.URLEncoder.encode(demonzPlatform, StandardCharsets.UTF_8);
            String encodedVersion = java.net.URLEncoder.encode(currentVersion, StandardCharsets.UTF_8);
            StringBuilder requestUrl = new StringBuilder("https://demonz.org/api/projects/redstonereboot/updates?platform=")
                .append(encodedPlatform)
                .append("&version=")
                .append(encodedVersion)
                .append("&channel=stable");
            if (minecraftVersion != null && !minecraftVersion.isBlank()) {
                requestUrl.append("&mc=").append(java.net.URLEncoder.encode(minecraftVersion.trim(), StandardCharsets.UTF_8));
            }
            URL url = java.net.URI.create(requestUrl.toString()).toURL();
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "DemonZDevelopment/RedstoneReboot/" + currentVersion);

            if (conn.getResponseCode() != 200) {
                logger.warning("Update check failed. DemonZ returned HTTP " + conn.getResponseCode());
                return null;
            }

            String response;
            try (Scanner scanner = new Scanner(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                response = scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "";
            }
            DemonzUpdate parsed = parseDemonZUpdate(response, demonzPlatform);
            if (parsed == null) {
                logger.warning("Update check: DemonZ response did not include platform '" + demonzPlatform + "'.");
                return null;
            }
            return new UpdateCandidate(parsed.version(), "demonz.org", parsed.downloadUrl());
        } catch (Exception exception) {
            logger.warning("Update check failed: " + exception.getMessage());
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private UpdateCandidate fetchModrinthUpdate() {
        HttpURLConnection conn = null;
        try {
            URL url = java.net.URI.create("https://api.modrinth.com/v2/project/" + projectId + "/version").toURL();
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "DemonZDevelopment/RedstoneReboot/" + currentVersion);

            if (conn.getResponseCode() != 200) {
                logger.warning("Update check failed. Modrinth returned HTTP " + conn.getResponseCode());
                return null;
            }

            String response;
            try (Scanner scanner = new Scanner(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                response = scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "";
            }
            String resolvedLatest = null;
            if (platformLoader != null && !platformLoader.isBlank()) {
                resolvedLatest = findLatestForLoader(response, platformLoader);
            }
            if (resolvedLatest == null) {
                Matcher matcher = VERSION_PATTERN.matcher(response);
                if (!matcher.find()) {
                    logger.warning("Update check: unexpected JSON format — version field not found.");
                    return null;
                }
                resolvedLatest = matcher.group(1);
            }
            return new UpdateCandidate(
                resolvedLatest,
                "Modrinth",
                "https://modrinth.com/project/" + projectId + "/versions"
            );
        } catch (Exception exception) {
            logger.warning("Update check failed: " + exception.getMessage());
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private UpdateCandidate newerCandidate(UpdateCandidate first, UpdateCandidate second) {
        if (first == null) {
            return second;
        }
        if (second == null) {
            return first;
        }
        return isNewerVersion(first.version(), second.version()) ? second : first;
    }

    static DemonzUpdate parseDemonZUpdate(String json, String platform) {
        if (json == null || platform == null || platform.isBlank()) {
            return null;
        }
        String desired = platform.toLowerCase(Locale.ROOT);
        Matcher matcher = DEMONZ_PLATFORM_PATTERN.matcher(json);
        while (matcher.find()) {
            if (!desired.equals(matcher.group(1).toLowerCase(Locale.ROOT))) {
                continue;
            }
            int end = json.indexOf('}', matcher.start());
            String segment = end >= 0 ? json.substring(matcher.start(), end + 1) : json.substring(matcher.start());
            String downloadUrl = extractJsonString(segment, "direct_url");
            if (downloadUrl == null) {
                downloadUrl = extractJsonString(segment, "download_url");
            }
            String checksum = extractJsonString(segment, "checksum");
            if (checksum == null) {
                checksum = extractJsonString(segment, "sha256");
            }
            return new DemonzUpdate(
                matcher.group(2),
                downloadUrl,
                extractJsonString(segment, "file_name"),
                checksum
            );
        }
        return null;
    }

    private static String extractJsonString(String json, String field) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    public synchronized void startPeriodicChecks(dev.demonz.redstonereboot.common.scheduler.PlatformTaskScheduler scheduler) {
        stopPeriodicChecks();
        int hours = updateIntervalSupplier == null ? 6 : Math.max(1, updateIntervalSupplier.getAsInt());
        long intervalTicks = hours * 3600L * 20L;
        periodicCheckTask = scheduler.runRepeating(() -> checkForUpdates(true), intervalTicks, intervalTicks);
    }

    public synchronized void stopPeriodicChecks() {
        if (periodicCheckTask != null) {
            periodicCheckTask.cancel();
            periodicCheckTask = null;
        }
    }

    public boolean hasUpdate() {
        return updateAvailable;
    }

    public String getLatestVersion() {
        return latestVersion;
    }

    public String getLatestDownloadUrl() {
        return latestDownloadUrl;
    }

    public String getLatestSource() {
        return latestSource;
    }

    private static String baseVersion(String version) {
        if (version == null) return "";
        int idx = version.indexOf('-');
        return idx >= 0 ? version.substring(0, idx) : version;
    }

    static boolean isNewerVersion(String currentVersion, String candidateVersion) {
        int[] current = parseVersion(baseVersion(currentVersion));
        int[] candidate = parseVersion(baseVersion(candidateVersion));
        if (current == null || candidate == null) {
            return false;
        }

        int length = Math.max(current.length, candidate.length);
        for (int index = 0; index < length; index++) {
            int currentPart = index < current.length ? current[index] : 0;
            int candidatePart = index < candidate.length ? candidate[index] : 0;
            if (candidatePart != currentPart) {
                return candidatePart > currentPart;
            }
        }
        return false;
    }

    private static int[] parseVersion(String version) {
        if (version == null || version.isBlank()) {
            return null;
        }

        String normalized = version.trim();
        if (normalized.startsWith("v") || normalized.startsWith("V")) {
            normalized = normalized.substring(1);
        }
        if (!normalized.matches("\\d+(?:\\.\\d+)*")) {
            return null;
        }

        String[] parts = normalized.split("\\.");
        int[] parsed = new int[parts.length];
        try {
            for (int index = 0; index < parts.length; index++) {
                parsed[index] = Integer.parseInt(parts[index]);
            }
            return parsed;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String findLatestForLoader(String json, String desiredLoader) {
        if (json == null || desiredLoader == null) return null;
        String desired = desiredLoader.toLowerCase(Locale.ROOT);
        Matcher matcher = LOADER_VERSION_PATTERN.matcher(json);
        String firstVersion = null;
        while (matcher.find()) {
            String loadersRaw = matcher.group(1).toLowerCase(Locale.ROOT);
            String version = matcher.group(2);
            if (firstVersion == null) {
                firstVersion = version;
            }

            if (loadersRaw.contains("\"" + desired + "\"")) {
                return version;
            }
        }

        if (isBukkitFamily(desired)) {
            matcher.reset();
            while (matcher.find()) {
                String loadersRaw = matcher.group(1).toLowerCase(Locale.ROOT);
                String version = matcher.group(2);
                if (loadersRaw.contains("\"bukkit\"") || loadersRaw.contains("\"paper\"")
                    || loadersRaw.contains("\"purpur\"") || loadersRaw.contains("\"spigot\"")) {
                    return version;
                }
            }
        }
        return firstVersion;
    }

    private static boolean isBukkitFamily(String loader) {
        return loader.equals("bukkit") || loader.equals("paper") || loader.equals("purpur")
            || loader.equals("spigot") || loader.equals("craftbukkit");
    }
}
