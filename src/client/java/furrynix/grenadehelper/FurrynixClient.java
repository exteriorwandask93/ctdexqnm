package furrynix.grenadehelper;

import furrynix.grenadehelper.afk.AntiAfkController;
import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.config.UiSettingsStore;
import furrynix.grenadehelper.display.WindowsDisplay;
import furrynix.grenadehelper.hud.TikTokOverlay;
import furrynix.grenadehelper.hud.InfoOverlay;
import furrynix.grenadehelper.hud.Keystrokes;
import furrynix.grenadehelper.hud.MusicOverlay;
import furrynix.grenadehelper.ui.AccessGateScreen;
import furrynix.grenadehelper.ui.ClientConfigScreen;
import furrynix.grenadehelper.ui.core.AnimClock;
import furrynix.grenadehelper.ui.core.MenuBlur;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import furrynix.grenadehelper.visuals.WorldEffects;
import furrynix.grenadehelper.visuals.WorldVisuals;
import furrynix.grenadehelper.visuals.SkyImages;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class FurrynixClient implements ClientModInitializer {
    public static final String MOD_ID = "furrynixclient";
    private static final KeyBinding.Category KEY_CATEGORY = KeyBinding.Category.create(Identifier.of(MOD_ID, "general"));

    private static UiSettingsStore uiSettings;
    private static SupabaseAccessController access;
    private static KeyBinding openMenuKey;

    @Override
    public void onInitializeClient() {
        access = SupabaseAccessController.create();
        uiSettings = UiSettingsStore.loadDefault();
        UiRuntime.install(uiSettings);
        SkyImages.refresh();
        MusicOverlay.registerInput();
        if (WindowsDisplay.supported()) {
            Runtime.getRuntime().addShutdownHook(new Thread(FurrynixClient::stopWindowsFeatures, "Furrynix desktop restore"));
        }
        access.initialize(playerIdentity(MinecraftClient.getInstance()));
        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.furrynixclient.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                KEY_CATEGORY
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            access.tick(playerIdentity(client));
            boolean ready = access.proof().isPresent();
            uiSettings.tick();
            SkyImages.tick();
            WorldVisuals.tick(client);
            if (client.world == null) {
                WorldEffects.reset();
            }
            TikTokOverlay.tick(client, ready);
            MusicOverlay.tick(access);
            AntiAfkController.tick(client, Boolean.TRUE.equals(uiSettings.settings().afk.enabled));
            handleKeys(client);
            if (ready) {
                ClientModules.tick(client);
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            stopWindowsFeatures();
            MusicOverlay.shutdown();
            SkyImages.close();
            MenuBlur.restore(client);
            uiSettings.flush();
        });
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(WorldEffects::render);
        HudElementRegistry.addLast(Identifier.of(MOD_ID, "info_overlay"),
                (context, tickCounter) -> {
                    // Keeps the animation timeline moving in-game, where no menu frame advances it.
                    AnimClock.frame();
                    InfoOverlay.renderHud(context, access);
                    Keystrokes.renderHud(context, access);
                    if (!(MinecraftClient.getInstance().currentScreen instanceof ClientConfigScreen)) {
                        MusicOverlay.renderHud(context, access);
                    }
                });
    }

    private static void stopWindowsFeatures() {
        if (!WindowsDisplay.supported()) return;
        try {
            WindowsDisplay.shutdown();
        } finally {
            TikTokOverlay.shutdown();
        }
    }

    public static SupabaseAccessController access() {
        return access;
    }

    public static KeyBinding openMenuKey() {
        return openMenuKey;
    }

    public static UUID playerIdentity(MinecraftClient client) {
        if (client == null || client.getSession() == null) {
            return null;
        }
        var session = client.getSession();
        UUID id = session.getUuidOrNull();
        if (id != null && (id.getMostSignificantBits() != 0 || id.getLeastSignificantBits() != 0)) {
            return id;
        }
        String name = session.getUsername();
        return name == null || name.isBlank() ? null
                : UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static void handleKeys(MinecraftClient client) {
        while (openMenuKey.wasPressed()) {
            client.setScreen(access.proof().isPresent() ? new ClientConfigScreen() : new AccessGateScreen(access));
        }
    }
}
