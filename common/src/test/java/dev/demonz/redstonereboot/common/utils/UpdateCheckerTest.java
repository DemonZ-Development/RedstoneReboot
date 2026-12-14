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
}
