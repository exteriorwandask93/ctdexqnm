package furrynix.grenadehelper.ui.core;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;

/**
 * Optional menu blur strength. Minecraft reads its blur radius option when a frame starts, so while a Furrynix Client
 * screen is open the option is temporarily set to the player's chosen strength and restored when the screen closes
 * (or the game stops). Strength 0 leaves Minecraft's own setting untouched.
 */
public final class MenuBlur {
    private static Integer saved;

    private MenuBlur() {
    }

    public static void apply(MinecraftClient client, int strength) {
        if (client == null || client.options == null) {
            return;
        }
        if (strength <= 0) {
            restore(client);
            return;
        }
        SimpleOption<Integer> option = client.options.getMenuBackgroundBlurriness();
        if (saved == null) {
            saved = option.getValue();
        }
        if (option.getValue() != strength) {
            option.setValue(strength);
        }
    }

    public static void restore(MinecraftClient client) {
        if (saved == null || client == null || client.options == null) {
            return;
        }
        client.options.getMenuBackgroundBlurriness().setValue(saved);
        saved = null;
    }
}
