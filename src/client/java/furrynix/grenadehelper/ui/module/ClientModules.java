package furrynix.grenadehelper.ui.module;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Tr;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The client modules of the menu, in card order, with their favourites and toggle binds. Everything listed here is a
 * feature the mod already has: the registry only gives each one an id, a switch and a place in the sidebar.
 */
public final class ClientModules {
    private static final UiSettings.Section VISUALS = UiSettings.Section.VISUALS;
    private static final UiSettings.Section HUD = UiSettings.Section.HUD;
    private static final UiSettings.Section INTERFACE = UiSettings.Section.INTERFACE;

    private static final List<ClientModule> ALL = List.of(
            new ClientModule("sky", VISUALS, Icons.CLOUD, () -> !Boolean.FALSE.equals(s().visuals.atmosphere),
                    value -> edit(() -> s().visuals.atmosphere = value)),
            new ClientModule("lighting", VISUALS, Icons.APPEARANCE, () -> Boolean.TRUE.equals(s().visuals.lighting.enabled),
                    value -> edit(() -> s().visuals.lighting.enabled = value)),
            new ClientModule("motion_blur", VISUALS, Icons.LAYERS, () -> s().visuals.motionBlurEnabled,
                    value -> edit(() -> s().visuals.motionBlurEnabled = value)),
            new ClientModule("jump", VISUALS, Icons.EXPAND, () -> s().visuals.jump.enabled,
                    value -> edit(() -> s().visuals.jump.enabled = value)),
            new ClientModule("world_particles", VISUALS, Icons.SPARKLE, () -> s().visuals.particles.enabled,
                    value -> edit(() -> s().visuals.particles.enabled = value)),
            new ClientModule("outline", VISUALS, Icons.LAYERS, () -> s().visuals.outline.enabled,
                    value -> edit(() -> s().visuals.outline.enabled = value)),
            new ClientModule("overlay", HUD, Icons.HUD, () -> Boolean.TRUE.equals(s().hud.overlay.enabled),
                    value -> edit(() -> s().hud.overlay.enabled = value)),
            new ClientModule("music", HUD, Icons.HUD, () -> s().hud.music.enabled,
                    value -> edit(() -> s().hud.music.enabled = value)),
            new ClientModule("keystrokes", HUD, Icons.KEYBOARD, () -> s().hud.keystrokes.enabled,
                    value -> edit(() -> s().hud.keystrokes.enabled = value)),
            new ClientModule("tiktok", HUD, Icons.PLAY, () -> s().hud.tiktokEnabled,
                    value -> edit(() -> s().hud.tiktokEnabled = value)),
            new ClientModule("afk", HUD, Icons.CLOCK, () -> Boolean.TRUE.equals(s().afk.enabled),
                    value -> edit(() -> s().afk.enabled = value)),
            new ClientModule("keys", HUD, Icons.KEYBOARD, null, null),
            new ClientModule("theme", INTERFACE, Icons.LAYERS, null, null),
            new ClientModule("display", INTERFACE, Icons.EXPAND, null, null),
            new ClientModule("accent", INTERFACE, Icons.DROP, () -> !Boolean.TRUE.equals(s().style.monochrome),
                    value -> edit(() -> s().style.monochrome = !value)),
            new ClientModule("particles", INTERFACE, Icons.SPARKLE, () -> s().theme.particles != UiSettings.ParticleStyle.OFF,
                    value -> edit(() -> s().theme.particles = value ? UiSettings.ParticleStyle.AUTO : UiSettings.ParticleStyle.OFF)),
            new ClientModule("motion", INTERFACE, Icons.EXPAND, () -> !Boolean.TRUE.equals(s().theme.reduceMotion),
                    value -> edit(() -> s().theme.reduceMotion = !value)),
            new ClientModule("glass", INTERFACE, Icons.GRID, null, null));

    private static final Set<String> HELD = new HashSet<>();

    private ClientModules() {
    }

    public static List<ClientModule> all() {
        return ALL;
    }

    public static ClientModule byId(String id) {
        for (ClientModule module : ALL) {
            if (module.id.equals(id)) {
                return module;
            }
        }
        return null;
    }

    public static int count(UiSettings.Section section) {
        if (section == UiSettings.Section.ALL) {
            return ALL.size();
        }
        int count = 0;
        for (ClientModule module : ALL) {
            if (section == UiSettings.Section.FAVORITES ? favorite(module.id) : module.section == section) {
                count++;
            }
        }
        return count;
    }

    /** Whether a module belongs to a sidebar view. */
    public static boolean shownIn(ClientModule module, UiSettings.Section section) {
        return switch (section) {
            case ALL -> true;
            case FAVORITES -> favorite(module.id);
            default -> module.section == section;
        };
    }

    // ---- favourites --------------------------------------------------------------------------------------

    public static boolean favorite(String id) {
        return s().theme.favorites.contains(id);
    }

    public static void toggleFavorite(String id) {
        edit(() -> {
            if (!s().theme.favorites.remove(id)) {
                s().theme.favorites.add(id);
            }
        });
    }

    // ---- toggle binds ------------------------------------------------------------------------------------

    /** GLFW key code bound to toggle a module, or 0. */
    public static int bind(String id) {
        Integer key = s().theme.moduleBinds.get(id);
        return key == null ? 0 : key;
    }

    /** Binds a key to a module; 0 clears it. A key moves away from any other module that had it. */
    public static void setBind(String id, int key) {
        edit(() -> {
            Map<String, Integer> binds = s().theme.moduleBinds;
            binds.remove(id);
            if (key > 0) {
                binds.values().removeIf(other -> other == key);
                binds.put(id, key);
            }
        });
        if (UiRuntime.store() != null) {
            UiRuntime.store().flush();
        }
    }

    public static String keyName(int key) {
        return key <= 0 ? "" : InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
    }

    /** Client tick: a fresh press of a bound key toggles its module while no screen is open. */
    public static void tick(MinecraftClient client) {
        Map<String, Integer> binds = s().theme.moduleBinds;
        if (binds.isEmpty()) {
            HELD.clear();
            return;
        }
        boolean inGame = client.currentScreen == null && client.player != null;
        for (Map.Entry<String, Integer> entry : binds.entrySet()) {
            ClientModule module = byId(entry.getKey());
            if (module == null || !module.bindable()) continue;
            boolean down = InputUtil.isKeyPressed(client.getWindow(), entry.getValue());
            if (!down) {
                HELD.remove(entry.getKey());
                continue;
            }
            if (!HELD.add(entry.getKey()) || !inGame) {
                continue;
            }
            boolean on = !module.enabled();
            module.setEnabled(on);
            client.inGameHud.setOverlayMessage(Text.literal(Tr.t(on ? "fc.ui.module.switched_on" : "fc.ui.module.switched_off",
                    Tr.t(module.titleKey))), false);
        }
    }

    private static UiSettings s() {
        return UiRuntime.settings();
    }

    private static void edit(Runnable change) {
        change.run();
        if (UiRuntime.store() != null) {
            UiRuntime.store().markDirty();
        }
    }
}
