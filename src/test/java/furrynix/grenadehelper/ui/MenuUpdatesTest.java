package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.auth.AccessState;
import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.auth.UpdateInfo;
import furrynix.grenadehelper.ui.MenuUpdates.State;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MenuUpdatesTest {
    private static final String PATH = "/storage/v1/object/sign/mod-releases/releases/v1.4.0/furrynix-client-1.4.0-release-obf.jar?token=test";

    private static UpdateInfo update(String url) {
        return new UpdateInfo("1.3.0", "1.4.0", null, true, false, url, "New looks", 0);
    }

    @Test
    void startupCheckDoesNotMistakeOfflineOrDeniedForCurrent() {
        assertEquals(State.CHECKING, State.resolve(AccessState.CHECKING, false, null, null));
        assertEquals(State.CHECKING, State.resolve(AccessState.GRANTED, true, null, null));
        assertEquals(State.CURRENT, State.resolve(AccessState.GRANTED, false, null, null));
        assertEquals(State.OFFLINE, State.resolve(AccessState.GRACE, false, null, null));
        assertEquals(State.OFFLINE, State.resolve(AccessState.ERROR, false, null, null));
        assertEquals(State.LOCKED, State.resolve(AccessState.DENIED, false, null, null));
    }

    @Test
    void downloadStateSurvivesBackgroundRefreshAndAllowsInstallOrRetry() {
        var update = update(null);
        assertEquals(State.AVAILABLE, State.resolve(AccessState.GRANTED, false, update, null));
        assertEquals(State.REQUIRED, State.resolve(AccessState.UPDATE_REQUIRED, false, update, null));
        for (var transfer : new State[]{State.PREPARING, State.DOWNLOADING, State.INSTALLING}) {
            assertEquals(transfer, State.resolve(AccessState.GRANTED, true, update, transfer));
            assertTrue(transfer.busy());
        }
        assertFalse(State.resolve(AccessState.GRANTED, false, update, State.READY).busy());
        assertFalse(State.resolve(AccessState.GRANTED, false, update, State.FAILED).busy());
    }

    @Test
    void onlyOfficialVersionedStorageLinksAreEligibleForInstallation() {
        String url = SupabaseAccessController.RELEASE_ORIGIN + PATH;
        assertTrue(ReleaseDownload.official(update(url)));
        assertFalse(ReleaseDownload.official(update(url.replace("https:", "http:"))));
        assertFalse(ReleaseDownload.official(update("https://example.org" + PATH)));
        assertFalse(ReleaseDownload.official(update(url.replace("1.4.0", "1.4.1"))));
        assertFalse(ReleaseDownload.official(update(url.replace("mod-releases", "alternate-bucket"))));
        assertFalse(ReleaseDownload.official(update(null)));
    }
}
