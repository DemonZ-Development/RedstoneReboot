package dev.demonz.redstonereboot.common.utils;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class UpdateChecker {

    private static final int MAX_REDIRECTS = 4;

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
        try {
            String encodedPlatform = java.net.URLEncoder.encode(demonzPlatform, StandardCharsets.UTF_8);
            String encodedVersion = java.net.URLEncoder.encode(currentVersion, StandardCharsets.UTF_8);
            StringBuilder requestUrl = new StringBuilder("https://demonz.org/api/projects/redstonereboot/updates?platform=")
                .append(encodedPlatform)
                .append("&current_version=")
                .append(encodedVersion)
                .append("&channel=stable");
            if (minecraftVersion != null && !minecraftVersion.isBlank()) {
                requestUrl.append("&mc=").append(java.net.URLEncoder.encode(minecraftVersion.trim(), StandardCharsets.UTF_8));
            }
            String response = fetchHttpsText(requestUrl.toString(), "DemonZ");
            if (response == null) {
                return null;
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
        }
    }

    private UpdateCandidate fetchModrinthUpdate() {
        try {
            StringBuilder requestUrl = new StringBuilder("https://api.modrinth.com/v2/project/")
                .append(projectId)
                .append("/version");
            String encodedLoaders = encodeModrinthLoaders(platformLoader);
            if (encodedLoaders != null) {
                requestUrl.append("?loaders=").append(encodedLoaders);
            }
            String response = fetchHttpsText(requestUrl.toString(), "Modrinth");
            if (response == null) {
                return null;
            }
            String resolvedLatest = findLatestForLoader(response, platformLoader);
            if (resolvedLatest == null) {
                if (platformLoader == null || platformLoader.isBlank()) {
                    logger.warning("Update check: unexpected Modrinth response format.");
                }
                return null;
            }
            return new UpdateCandidate(
                resolvedLatest,
                "Modrinth",
                "https://modrinth.com/project/" + projectId + "/versions"
            );
        } catch (Exception exception) {
            logger.warning("Update check failed: " + exception.getMessage());
            return null;
        }
    }

    private String fetchHttpsText(String initialUrl, String sourceLabel) throws Exception {
        String currentUrl = initialUrl;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            URI currentUri = URI.create(currentUrl);
            if (!"https".equalsIgnoreCase(currentUri.getScheme())) {
                logger.warning("Update check aborted for " + sourceLabel + ": non-HTTPS URL rejected.");
                return null;
            }
            HttpURLConnection conn = (HttpURLConnection) currentUri.toURL().openConnection();
            try {
                conn.setInstanceFollowRedirects(false);
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", "DemonZDevelopment/RedstoneReboot/" + currentVersion);

                int status = conn.getResponseCode();
                if (status == 200) {
                    try (Scanner scanner = new Scanner(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        return scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "";
                    }
                }
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    String location = conn.getHeaderField("Location");
                    String resolved = resolveRedirectUrl(currentUrl, location);
                    if (resolved == null) {
                        logger.warning("Update check aborted for " + sourceLabel + ": invalid redirect target.");
                        return null;
                    }
                    currentUrl = resolved;
                    continue;
                }
                logger.warning("Update check failed. " + sourceLabel + " returned HTTP " + status);
                return null;
            } finally {
                conn.disconnect();
            }
        }
        logger.warning("Update check failed. " + sourceLabel + " exceeded " + MAX_REDIRECTS + " redirects.");
        return null;
    }

    static String resolveRedirectUrl(String baseUrl, String location) {
        if (baseUrl == null || location == null || location.isBlank()) {
            return null;
        }
        try {
            URI resolved = URI.create(baseUrl.trim()).resolve(location.trim());
            if (!"https".equalsIgnoreCase(resolved.getScheme()) || resolved.getHost() == null || resolved.getHost().isBlank()) {
                return null;
            }
            return resolved.toString();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    static String encodeModrinthLoaders(String loader) {
        if (loader == null || loader.isBlank()) {
            return null;
        }
        String normalized = loader.trim().toLowerCase(Locale.ROOT);
        String jsonArray = isBukkitFamily(normalized)
            ? "[\"paper\",\"bukkit\",\"spigot\",\"purpur\"]"
            : "[\"" + normalized + "\"]";
        return java.net.URLEncoder.encode(jsonArray, StandardCharsets.UTF_8);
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
        String desired = platform.trim().toLowerCase(Locale.ROOT);
        String allPlatformsArray = extractNamedJsonBracketBlock(json, "all_platforms", '[', ']');
        if (allPlatformsArray != null) {
            for (String entry : splitTopLevelJsonObjects(allPlatformsArray)) {
                String entryPlatform = extractJsonString(entry, "platform");
                if (entryPlatform == null || !desired.equals(entryPlatform.trim().toLowerCase(Locale.ROOT))) {
                    continue;
                }
                String version = extractJsonString(entry, "version");
                if (version == null || version.isBlank()) {
                    version = extractJsonString(entry, "latest_version");
                }
                if (version == null || version.isBlank()) {
                    continue;
                }
                return new DemonzUpdate(
                    version,
                    firstNonBlank(extractJsonString(entry, "direct_url"),
                        extractJsonString(entry, "download_url"),
                        extractJsonString(entry, "url")),
                    extractJsonString(entry, "file_name"),
                    firstNonBlank(extractJsonString(entry, "checksum"), extractJsonString(entry, "sha256"))
                );
            }
            return null;
        }

        String resolvedPlatform = firstNonBlank(
            extractTopLevelJsonString(json, "resolved_platform"),
            extractTopLevelJsonString(json, "platform")
        );
        if (resolvedPlatform != null && !desired.equals(resolvedPlatform.trim().toLowerCase(Locale.ROOT))) {
            return null;
        }
        String version = firstNonBlank(
            extractTopLevelJsonString(json, "latest_version"),
            extractTopLevelJsonString(json, "version")
        );
        if (version == null || version.isBlank()) {
            return null;
        }
        String downloadBlock = extractNamedJsonBracketBlock(json, "download", '{', '}');
        String downloadSource = downloadBlock != null ? downloadBlock : json;
        return new DemonzUpdate(
            version,
            firstNonBlank(extractJsonString(downloadSource, "direct_url"),
                extractJsonString(downloadSource, "download_url"),
                extractJsonString(downloadSource, "url")),
            extractJsonString(downloadSource, "file_name"),
            firstNonBlank(extractJsonString(downloadSource, "checksum"), extractJsonString(downloadSource, "sha256"))
        );
    }

    private static String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate;
            }
        }
        return null;
    }

    private static String extractTopLevelJsonString(String json, String field) {
        int braceDepth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                if (braceDepth == 1) {
                    String parsedKey = readJsonStringAt(json, i);
                    if (parsedKey != null) {
                        int keyEnd = skipJsonStringEnd(json, i);
                        if (field.equals(parsedKey)) {
                            int colon = skipWhitespace(json, keyEnd);
                            if (colon < json.length() && json.charAt(colon) == ':') {
                                int valStart = skipWhitespace(json, colon + 1);
                                if (valStart < json.length() && json.charAt(valStart) == '"') {
                                    return readJsonStringAt(json, valStart);
                                }
                            }
                        }
                        i = keyEnd - 1;
                        continue;
                    }
                }
                inString = true;
            } else if (c == '{' || c == '[') {
                braceDepth++;
            } else if (c == '}' || c == ']') {
                braceDepth--;
            }
        }
        return null;
    }

    private static String extractNamedJsonBracketBlock(String json, String field, char openChar, char closeChar) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\\" + openChar).matcher(json);
        if (!matcher.find()) {
            return null;
        }
        int start = matcher.end() - 1;
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == openChar) {
                depth++;
            } else if (c == closeChar) {
                depth--;
                if (depth == 0) {
                    return json.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    private static List<String> splitTopLevelJsonObjects(String jsonArray) {
        List<String> objects = new ArrayList<>();
        if (jsonArray == null) {
            return objects;
        }
        int braceDepth = 0;
        int objectStart = -1;
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < jsonArray.length(); i++) {
            char c = jsonArray.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{') {
                if (braceDepth == 0) {
                    objectStart = i;
                }
                braceDepth++;
            } else if (c == '}') {
                braceDepth--;
                if (braceDepth == 0 && objectStart >= 0) {
                    objects.add(jsonArray.substring(objectStart, i + 1));
                    objectStart = -1;
                }
            }
        }
        return objects;
    }

    private static int skipWhitespace(String text, int index) {
        while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
            index++;
        }
        return index;
    }

    private static int skipJsonStringEnd(String text, int openQuoteIndex) {
        boolean escaped = false;
        for (int i = openQuoteIndex + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                return i + 1;
            }
        }
        return text.length();
    }

    private static String readJsonStringAt(String text, int openQuoteIndex) {
        if (openQuoteIndex < 0 || openQuoteIndex >= text.length() || text.charAt(openQuoteIndex) != '"') {
            return null;
        }
        int end = skipJsonStringEnd(text, openQuoteIndex);
        if (end <= openQuoteIndex + 1) {
            return null;
        }
        return text.substring(openQuoteIndex + 1, end - 1);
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

    private record ParsedSemVer(int[] numbers, String prerelease) {
    }

    private static ParsedSemVer parseSemVer(String version) {
        if (version == null || version.isBlank()) {
            return null;
        }
        String normalized = version.trim();
        if (normalized.startsWith("v") || normalized.startsWith("V")) {
            normalized = normalized.substring(1);
        }
        int buildIndex = normalized.indexOf('+');
        if (buildIndex >= 0) {
            normalized = normalized.substring(0, buildIndex);
        }
        String base = normalized;
        String prerelease = null;
        int dashIndex = normalized.indexOf('-');
        if (dashIndex >= 0) {
            base = normalized.substring(0, dashIndex);
            String tag = normalized.substring(dashIndex + 1).trim().toLowerCase(Locale.ROOT);
            if (isPrereleaseTag(tag)) {
                prerelease = tag;
            }
        }
        int[] numbers = parseVersion(base);
        return numbers == null ? null : new ParsedSemVer(numbers, prerelease);
    }

    private static boolean isPrereleaseTag(String tag) {
        if (tag == null || tag.isEmpty()) {
            return false;
        }
        return tag.startsWith("alpha")
            || tag.startsWith("beta")
            || tag.startsWith("rc")
            || tag.startsWith("dev")
            || tag.startsWith("snapshot")
            || tag.startsWith("pre");
    }

    private static int comparePrerelease(String currentTag, String candidateTag) {
        if (currentTag == null && candidateTag == null) {
            return 0;
        }
        if (currentTag != null && candidateTag == null) {
            return 1;
        }
        if (currentTag == null) {
            return -1;
        }
        String[] currParts = currentTag.split("[.-]");
        String[] candParts = candidateTag.split("[.-]");
        int len = Math.max(currParts.length, candParts.length);
        for (int i = 0; i < len; i++) {
            if (i >= currParts.length) {
                return 1;
            }
            if (i >= candParts.length) {
                return -1;
            }
            String a = currParts[i];
            String b = candParts[i];
            boolean aNum = a.matches("\\d+");
            boolean bNum = b.matches("\\d+");
            if (aNum && bNum) {
                int cmp = Integer.compare(Integer.parseInt(b), Integer.parseInt(a));
                if (cmp != 0) {
                    return cmp;
                }
            } else {
                int cmp = b.compareTo(a);
                if (cmp != 0) {
                    return cmp;
                }
            }
        }
        return 0;
    }

    static boolean isNewerVersion(String currentVersion, String candidateVersion) {
        ParsedSemVer current = parseSemVer(currentVersion);
        ParsedSemVer candidate = parseSemVer(candidateVersion);
        if (current == null || candidate == null) {
            return false;
        }

        int length = Math.max(current.numbers().length, candidate.numbers().length);
        for (int index = 0; index < length; index++) {
            int currentPart = index < current.numbers().length ? current.numbers()[index] : 0;
            int candidatePart = index < candidate.numbers().length ? candidate.numbers()[index] : 0;
            if (candidatePart != currentPart) {
                return candidatePart > currentPart;
            }
        }
        return comparePrerelease(current.prerelease(), candidate.prerelease()) > 0;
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

    static String findLatestForLoader(String json, String desiredLoader) {
        if (json == null || json.isBlank()) {
            return null;
        }
        String desired = desiredLoader == null || desiredLoader.isBlank()
            ? null
            : desiredLoader.trim().toLowerCase(Locale.ROOT);
        String best = null;
        for (String entry : splitTopLevelJsonObjects(json)) {
            String versionType = extractJsonString(entry, "version_type");
            if (versionType != null && !versionType.equalsIgnoreCase("release")) {
                continue;
            }
            String version = extractJsonString(entry, "version_number");
            if (version == null || version.isBlank()) {
                continue;
            }
            ParsedSemVer parsed = parseSemVer(version);
            if (parsed == null || parsed.prerelease() != null) {
                continue;
            }
            if (desired != null) {
                String loadersBlock = extractNamedJsonBracketBlock(entry, "loaders", '[', ']');
                if (!matchesLoaderBlock(loadersBlock, desired)) {
                    continue;
                }
            }
            if (best == null || isNewerVersion(best, version)) {
                best = version;
            }
        }
        return best;
    }

    private static boolean matchesLoaderBlock(String loadersBlock, String desired) {
        if (loadersBlock == null) {
            return false;
        }
        String lower = loadersBlock.toLowerCase(Locale.ROOT);
        if (lower.contains("\"" + desired + "\"")) {
            return true;
        }
        if (isBukkitFamily(desired)) {
            return lower.contains("\"bukkit\"")
                || lower.contains("\"paper\"")
                || lower.contains("\"purpur\"")
                || lower.contains("\"spigot\"");
        }
        return false;
    }

    private static boolean isBukkitFamily(String loader) {
        return loader.equals("bukkit") || loader.equals("paper") || loader.equals("purpur")
            || loader.equals("spigot") || loader.equals("craftbukkit");
    }
}
