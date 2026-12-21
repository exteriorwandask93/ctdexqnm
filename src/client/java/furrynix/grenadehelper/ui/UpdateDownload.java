package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.auth.UpdateInfo;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.widget.GhToastHost;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.Optional;

/**
 * Opens the server-signed update link in the system browser. Signed URLs are short-lived, so a stale link is
 * refreshed through a forced access check first and opened once the new one arrives.
 */
final class UpdateDownload {
    private static final long PENDING_MS = 10_000L;

    private final SupabaseAccessController access;
    private long pendingUntil = -1L;

    UpdateDownload(SupabaseAccessController access) {
        this.access = access;
    }

    void open(GhToastHost toasts) {
        Optional<UpdateInfo> fresh = freshUpdate();
        if (fresh.isPresent()) {
            launch(fresh.get(), toasts);
            return;
        }
        access.requestRefresh(true);
        pendingUntil = AnimClock.now() + PENDING_MS;
        toasts.show(Tr.t("fc.ui.update.preparing"), GhToastHost.Kind.INFO);
    }

    void tick(GhToastHost toasts) {
        if (pendingUntil < 0L) {
            return;
        }
        Optional<UpdateInfo> fresh = freshUpdate();
        if (fresh.isPresent()) {
            launch(fresh.get(), toasts);
        } else if (AnimClock.now() >= pendingUntil && !access.snapshot().requestInFlight()) {
            pendingUntil = -1L;
            toasts.show(Tr.t("fc.ui.update.unavailable"), GhToastHost.Kind.WARNING);
        }
    }

    private Optional<UpdateInfo> freshUpdate() {
        long now = System.nanoTime();
        return access.update().filter(info -> info.downloadFresh(now));
    }

    private void launch(UpdateInfo info, GhToastHost toasts) {
        pendingUntil = -1L;
        Util.getOperatingSystem().open(URI.create(info.downloadUrl()));
        toasts.show(Tr.t("fc.ui.update.opening"), GhToastHost.Kind.INFO);
    }
}
