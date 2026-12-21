package furrynix.grenadehelper.ui.core;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.config.UiSettingsStore;

/** Global access point to the UI settings store, installed by the client entrypoint. */
public final class UiRuntime {
    private static UiSettingsStore store;

    private UiRuntime() {
    }

    public static void install(UiSettingsStore settingsStore) {
        store = settingsStore;
        AnimClock.setReduceMotion(Boolean.TRUE.equals(settingsStore.settings().theme.reduceMotion));
        settingsStore.addListener(() -> AnimClock.setReduceMotion(Boolean.TRUE.equals(settingsStore.settings().theme.reduceMotion)));
    }

    public static UiSettingsStore store() {
        return store;
    }

    public static UiSettings settings() {
        return store == null ? FALLBACK : store.settings();
    }

    public static int revision() {
        return store == null ? 0 : store.revision();
    }

    private static final UiSettings FALLBACK = new UiSettings().normalize();
}
