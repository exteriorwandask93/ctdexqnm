package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.auth.UpdateInfo;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.widget.GhToastHost;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Shares short-lived link refresh between browser downloads and the title-screen installer.
 */
final class UpdateDownload {
    private static final long PENDING_MS = 10_000L;

    private final SupabaseAccessController access;
    private Consumer<UpdateInfo> pending;
    private long pendingUntil = -1L;

    UpdateDownload(SupabaseAccessController access) {
        this.access = access;
    }

    void open(GhToastHost toasts) {
        request(info -> {
            browser(info);
            toasts.show(Tr.t("fc.ui.update.opening"), GhToastHost.Kind.INFO);
        });
        if (pending != null) toasts.show(Tr.t("fc.ui.update.preparing"), GhToastHost.Kind.INFO);
    }

    void request(Consumer<UpdateInfo> action) {
        Optional<UpdateInfo> fresh = freshUpdate();
        if (fresh.isPresent()) {
            pending = null;
            action.accept(fresh.get());
            return;
        }
        pending = action;
        access.requestRefresh(true);
        pendingUntil = AnimClock.now() + PENDING_MS;
    }

    void tick(GhToastHost toasts) {
        if (pollExpired()) toasts.show(Tr.t("fc.ui.update.unavailable"), GhToastHost.Kind.WARNING);
    }

    boolean pollExpired() {
        if (pending == null) return false;
        Optional<UpdateInfo> fresh = freshUpdate();
        if (fresh.isPresent()) {
            var action = pending;
            pending = null;
            action.accept(fresh.get());
        } else if (AnimClock.now() >= pendingUntil && !access.snapshot().requestInFlight()) {
            pending = null;
            return true;
        }
        return false;
    }

    private Optional<UpdateInfo> freshUpdate() {
        long now = System.nanoTime();
        return access.update().filter(info -> info.downloadFresh(now));
    }

    static void browser(UpdateInfo info) {
        Util.getOperatingSystem().open(URI.create(info.downloadUrl()));
    }
}
