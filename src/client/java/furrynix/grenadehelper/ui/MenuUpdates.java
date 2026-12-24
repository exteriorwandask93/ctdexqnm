package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.auth.AccessState;
import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.auth.UpdateInfo;
import furrynix.grenadehelper.ui.core.Tr;
import net.minecraft.client.MinecraftClient;

import java.nio.file.Path;
import java.util.Locale;

final class MenuUpdates {
    enum State {
        CHECKING, CURRENT, OFFLINE, LOCKED, AVAILABLE, REQUIRED, PREPARING, DOWNLOADING, READY, FAILED, BROWSER, INSTALLING;

        static State resolve(AccessState access, boolean checking, UpdateInfo update, State transfer) {
            if (transfer != null) return transfer;
            if (checking || access == AccessState.CHECKING) return CHECKING;
            if (access == AccessState.UPDATE_REQUIRED) return REQUIRED;
            if (update != null && update.updateAvailable()) return AVAILABLE;
            return switch (access) {
                case GRANTED -> CURRENT;
                case DENIED, PENDING, REVOKED -> LOCKED;
                default -> OFFLINE;
            };
        }

        boolean busy() {
            return this == CHECKING || this == DOWNLOADING || this == PREPARING || this == INSTALLING;
        }
    }

    private final SupabaseAccessController access = FurrynixClient.access();
    private final UpdateDownload download = new UpdateDownload(access);
    private volatile int percent;
    private State transfer;
    private AccessState accessState = AccessState.CHECKING;
    private boolean checking;
    private ReleaseDownload release;

    State state() {
        return State.resolve(accessState, checking, info(), transfer);
    }

    UpdateInfo info() {
        return access.update().orElse(null);
    }

    void tick() {
        var snapshot = access.snapshot();
        accessState = snapshot.state();
        checking = snapshot.requestInFlight();
        if (download.pollExpired()) transfer = State.FAILED;
    }

    private void check() {
        transfer = null;
        access.requestRefresh(true);
    }

    void act() {
        if (state().busy()) return;
        if (transfer == State.READY) {
            transfer = State.INSTALLING;
            Thread.startVirtualThread(() -> {
                try {
                    release.installAfterExit();
                    MinecraftClient.getInstance().execute(() -> MinecraftClient.getInstance().scheduleStop());
                } catch (Exception failure) {
                    MinecraftClient.getInstance().execute(() -> transfer = State.FAILED);
                }
            });
        } else if (info() != null && info().hasDownload()) {
            transfer = State.PREPARING;
            download.request(this::start);
        } else {
            check();
        }
    }

    private void start(UpdateInfo info) {
        Path mods = ReleaseDownload.installedMods(info);
        if (mods == null) {
            UpdateDownload.browser(info);
            transfer = State.BROWSER;
            return;
        }
        percent = 0;
        transfer = State.DOWNLOADING;
        Thread.startVirtualThread(() -> {
            try {
                var staged = ReleaseDownload.fetch(info, mods, value -> percent = value);
                MinecraftClient.getInstance().execute(() -> {
                    release = staged;
                    transfer = State.READY;
                });
            } catch (Exception failure) {
                MinecraftClient.getInstance().execute(() -> transfer = State.FAILED);
            }
        });
    }

    int progress() {
        return percent;
    }

    String headline() {
        State state = state();
        var info = info();
        String version = info == null ? null : info.targetVersion();
        if (state == State.DOWNLOADING && percent > 0) return Tr.t("fc.ui.title.progress", percent);
        if (state == State.AVAILABLE && version != null) return Tr.t("fc.ui.update.badge", version);
        if (state == State.REQUIRED && version != null) return Tr.t("fc.ui.title.required_version", version);
        return Tr.t("fc.ui.title." + state.name().toLowerCase(Locale.ROOT));
    }

    String detail() {
        State state = state();
        if (state == State.READY || state == State.INSTALLING) return Tr.t("fc.ui.title.restart");
        if (state == State.BROWSER) return Tr.t("fc.ui.title.browser_hint");
        if (state == State.LOCKED) return Tr.t("fc.ui.title.unlock");
        if (state == State.FAILED) return Tr.t("fc.ui.title.retry");
        var info = info();
        if (info != null && !info.hasDownload()) return Tr.t("fc.ui.update.unavailable");
        if (info != null && info.changelog() != null) return info.changelog();
        return Tr.t("fc.ui.title.installed", access.clientVersion());
    }

    String action() {
        if (transfer == State.READY) return Tr.t("fc.ui.title.install");
        if (state().busy()) return headline();
        return Tr.t(info() != null && info().hasDownload() ? "fc.ui.update.download" : "fc.ui.title.check");
    }
}
