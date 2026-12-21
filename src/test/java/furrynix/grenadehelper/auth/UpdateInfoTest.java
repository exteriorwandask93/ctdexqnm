package furrynix.grenadehelper.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateInfoTest {
    private static final String SIGNED = "https://ref.supabase.co/storage/v1/object/sign/mod-releases/releases/v1.0.0/"
            + "furrynix-client-1.0.0-release-obf.jar?token=abc&download=furrynix-client-1.0.0-release-obf.jar";

    private static AccessProtocol.VerifyResponse response(String json) {
        return AccessProtocol.parse(json);
    }

    @Test
    void noUpdateYieldsNothing() {
        assertNull(UpdateInfo.from("0.1.1", null, 0L));
        assertNull(UpdateInfo.from("0.1.1", response("{\"allowed\":true,\"token\":\"a.b\"}"), 0L));
        assertNull(UpdateInfo.from("0.1.1", response(
                "{\"allowed\":true,\"update_available\":false,\"update_required\":false,\"latest_version\":\"0.1.1\"}"), 0L));
    }

    @Test
    void softUpdateCarriesVersionsLinkAndChangelog() {
        UpdateInfo info = UpdateInfo.from("0.1.1", response("{\"update_available\":true,\"latest_version\":\"v1.0.0\","
                + "\"min_supported_version\":\"0.1.1\",\"changelog\":\"Faster\\nsync\",\"download_url\":\"" + SIGNED + "\"}"), 100L);

        assertNotNull(info);
        assertTrue(info.updateAvailable());
        assertFalse(info.updateRequired());
        assertEquals("0.1.1", info.currentVersion());
        assertEquals("1.0.0", info.latestVersion());
        assertEquals("1.0.0", info.targetVersion());
        assertEquals("Faster sync", info.changelog());
        assertEquals(SIGNED, info.downloadUrl());
    }

    @Test
    void requiredUpdateImpliesAvailableAndFallsBackToMinimum() {
        UpdateInfo info = UpdateInfo.from("0.1.0", response(
                "{\"update_required\":true,\"min_supported_version\":\"0.1.1\"}"), 0L);

        assertNotNull(info);
        assertTrue(info.updateRequired());
        assertTrue(info.updateAvailable());
        assertFalse(info.hasDownload());
        assertEquals("0.1.1", info.targetVersion());
    }

    @Test
    void onlyHttpsLinksAreAccepted() {
        assertEquals(SIGNED, UpdateInfo.safeDownloadUrl(SIGNED));
        assertNull(UpdateInfo.safeDownloadUrl("http://ref.supabase.co/x.jar"));
        assertNull(UpdateInfo.safeDownloadUrl("file:///etc/passwd"));
        assertNull(UpdateInfo.safeDownloadUrl("javascript:alert(1)"));
        assertNull(UpdateInfo.safeDownloadUrl("https://user:pw@evil.example/x.jar"));
        assertNull(UpdateInfo.safeDownloadUrl("https:///no-host"));
        assertNull(UpdateInfo.safeDownloadUrl("not a url"));
        assertNull(UpdateInfo.safeDownloadUrl(""));
    }

    @Test
    void malformedVersionsAreDropped() {
        assertEquals("1.2.3", UpdateInfo.version(" v1.2.3 "));
        assertNull(UpdateInfo.version("1.2"));
        assertNull(UpdateInfo.version("1.2.3-beta"));
        assertNull(UpdateInfo.version(null));
    }

    @Test
    void changelogIsSanitized() {
        assertNull(UpdateInfo.changelog("  \n "));
        assertEquals("Bold text", UpdateInfo.changelog("§lBold\ttext"));
        assertEquals(500, UpdateInfo.changelog("x".repeat(900)).length());
    }

    @Test
    void signedLinkGoesStaleBeforeServerExpiry() {
        UpdateInfo info = UpdateInfo.from("0.1.1", response(
                "{\"update_available\":true,\"latest_version\":\"1.0.0\",\"download_url\":\"" + SIGNED + "\"}"), 0L);

        assertNotNull(info);
        assertTrue(info.downloadFresh(UpdateInfo.DOWNLOAD_FRESH_NANOS - 1));
        assertFalse(info.downloadFresh(UpdateInfo.DOWNLOAD_FRESH_NANOS));
        assertTrue(UpdateInfo.DOWNLOAD_FRESH_NANOS < 10L * 60L * 1_000_000_000L);
    }
}
