package dev.demonz.redstonereboot.common.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateCheckerTest {

    @Test
    void ignoresOlderLoaderSpecificVersion() {
        assertFalse(UpdateChecker.isNewerVersion("1.6.1", "1.5.0-fabric"));
    }

    @Test
    void treatsSameLoaderSpecificVersionAsCurrent() {
        assertFalse(UpdateChecker.isNewerVersion("1.6.1", "1.6.1-forge"));
    }

    @Test
    void detectsNewerPatchAndMinorVersions() {
        assertTrue(UpdateChecker.isNewerVersion("1.6.1", "1.6.2-fabric"));
        assertTrue(UpdateChecker.isNewerVersion("1.6.1", "1.7.0-neoforge"));
        assertTrue(UpdateChecker.isNewerVersion("1.9.9", "1.10.0"));
    }

    @Test
    void handlesLeadingVersionPrefixAndMissingSegments() {
        assertTrue(UpdateChecker.isNewerVersion("v1.6", "1.6.1"));
        assertFalse(UpdateChecker.isNewerVersion("1.6.0", "v1.6"));
    }

    @Test
    void selectsDemonZUpdateForRequestedPlatformOnly() {
        String json = """
            {"latest_version":"1.6.7","all_platforms":[
              {"platform":"paper","version":"1.6.6","direct_url":"https://example.invalid/paper.jar","sha256":"paperhash"},
              {"platform":"pumpkin","version":"1.6.7","direct_url":"https://example.invalid/redstonereboot_pumpkin.wasm","sha256":"pumpkinhash"}
            ]}
            """;

        UpdateChecker.DemonzUpdate paper = UpdateChecker.parseDemonZUpdate(json, "paper");
        UpdateChecker.DemonzUpdate pumpkin = UpdateChecker.parseDemonZUpdate(json, "pumpkin");

        assertEquals("1.6.6", paper.version());
        assertEquals("https://example.invalid/paper.jar", paper.downloadUrl());
        assertEquals("paperhash", paper.checksum());
        assertEquals("1.6.7", pumpkin.version());
        assertNull(UpdateChecker.parseDemonZUpdate(json, "folia"));
    }

    @Test
    void ignoresUnparseableRemoteVersions() {
        assertFalse(UpdateChecker.isNewerVersion("1.6.1", "release-latest"));
    }

    @Test
    void handlesPrereleasePrecedenceWithoutBreakingLoaderSuffixes() {
        assertFalse(UpdateChecker.isNewerVersion("1.6.8", "1.6.8-beta.1"));
        assertTrue(UpdateChecker.isNewerVersion("1.6.8-beta.1", "1.6.8"));
        assertTrue(UpdateChecker.isNewerVersion("1.6.8-alpha.1", "1.6.8-beta.1"));
        assertTrue(UpdateChecker.isNewerVersion("1.6.8-rc.2", "1.6.8-rc.10"));
        assertTrue(UpdateChecker.isNewerVersion("1.6.8", "1.6.9-beta.1"));
    }

    @Test
    void parsesSinglePlatformDemonzResponseFallback() {
        String json = """
            {
              "latest_version": "1.6.8",
              "platform": "paper",
              "resolved_platform": "paper",
              "download": {
                "url": "https://demonz.org/api/projects/download/redstonereboot?platform=paper",
                "direct_url": "https://example.invalid/paper-1.6.8.jar",
                "file_name": "RedstoneReboot-Bukkit-1.6.8.jar",
                "sha256": "deadbeef"
              }
            }
            """;

        UpdateChecker.DemonzUpdate paper = UpdateChecker.parseDemonZUpdate(json, "paper");
        assertEquals("1.6.8", paper.version());
        assertEquals("https://example.invalid/paper-1.6.8.jar", paper.downloadUrl());
        assertEquals("RedstoneReboot-Bukkit-1.6.8.jar", paper.fileName());
        assertEquals("deadbeef", paper.checksum());
        assertNull(UpdateChecker.parseDemonZUpdate(json, "folia"));
    }

    @Test
    void filtersModrinthVersionsStrictlyByLoaderAndStableRelease() {
        String json = """
            [
              {
                "version_number": "1.6.9",
                "version_type": "release",
                "loaders": ["paper", "spigot"]
              },
              {
                "version_number": "1.6.9-beta.1",
                "version_type": "beta",
                "loaders": ["folia"]
              },
              {
                "version_number": "1.6.8",
                "version_type": "release",
                "loaders": ["folia"]
              }
            ]
            """;

        assertEquals("1.6.8", UpdateChecker.findLatestForLoader(json, "folia"));
        assertEquals("1.6.9", UpdateChecker.findLatestForLoader(json, "purpur"));
        assertNull(UpdateChecker.findLatestForLoader(json, "pumpkin"));
    }

    @Test
    void resolvesOnlySafeHttpsRedirects() {
        assertEquals(
            "https://dzd-api.demonzdevelopment.workers.dev/api/projects/redstonereboot/updates",
            UpdateChecker.resolveRedirectUrl(
                "https://demonz.org/api/projects/redstonereboot/updates",
                "https://dzd-api.demonzdevelopment.workers.dev/api/projects/redstonereboot/updates"
            )
        );
        assertEquals(
            "https://demonz.org/v2/updates",
            UpdateChecker.resolveRedirectUrl(
                "https://demonz.org/api/projects/redstonereboot/updates",
                "/v2/updates"
            )
        );
        assertNull(
            UpdateChecker.resolveRedirectUrl(
                "https://demonz.org/api/projects/redstonereboot/updates",
                "http://insecure.example.invalid/updates"
            )
        );
    }

    @Test
    void encodesModrinthLoaderQueryParameter() {
        assertEquals("%5B%22folia%22%5D", UpdateChecker.encodeModrinthLoaders("folia"));
        assertEquals(
            "%5B%22paper%22%2C%22bukkit%22%2C%22spigot%22%2C%22purpur%22%5D",
            UpdateChecker.encodeModrinthLoaders("purpur")
        );
        assertNull(UpdateChecker.encodeModrinthLoaders("  "));
    }
}
