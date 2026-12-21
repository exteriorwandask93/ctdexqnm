package furrynix.grenadehelper.ui.module;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.Icons;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * One client module: a card in the Visuals, HUD or Interface section with an optional master switch. A module with
 * a switch can be starred, toggled from its header and bound to a key.
 */
public final class ClientModule {
    public final String id;
    public final UiSettings.Section section;
    public final Icons icon;
    public final String titleKey;
    private final BooleanSupplier enabled;
    private final Consumer<Boolean> setter;

    ClientModule(String id, UiSettings.Section section, Icons icon, BooleanSupplier enabled, Consumer<Boolean> setter) {
        this.id = id;
        this.section = section;
        this.icon = icon;
        this.titleKey = "fc.ui.module." + id;
        this.enabled = enabled;
        this.setter = setter;
    }

    /** Whether the module has a master switch. */
    public boolean toggleable() {
        return enabled != null;
    }

    /** Modules without a switch are always on: their cards only hold settings. */
    public boolean enabled() {
        return enabled == null || enabled.getAsBoolean();
    }

    public void setEnabled(boolean value) {
        if (setter != null && enabled() != value) {
            setter.accept(value);
        }
    }

    /** Whether a toggle key can be assigned in the menu. */
    public boolean bindable() {
        return toggleable() && !id.equals("music") && !id.equals("tiktok");
    }
}
