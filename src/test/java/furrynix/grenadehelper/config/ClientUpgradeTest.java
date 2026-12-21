package furrynix.grenadehelper.config;

import com.google.gson.JsonParser;
import furrynix.grenadehelper.ui.core.GhMouse;
import furrynix.grenadehelper.ui.core.UiRuntime;
import furrynix.grenadehelper.ui.module.ClientModules;
import furrynix.grenadehelper.ui.widget.GhBindChip;
import net.minecraft.client.input.KeyInput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ClientUpgradeTest {
    @TempDir Path config;

    private UiSettingsStore launch() {
        var store = new UiSettingsStore(ClientData.migrate(config).resolve("ui.json"), () -> 1000L);
        store.load();
        return store;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void clearingLastBindingPersistsWithoutWaitingForATick(boolean legacy) throws IOException {
        if (legacy) {
            Files.writeString(Files.createDirectory(config.resolve("grenadehelper")).resolve("ui.json"), """
                    {"schemaVersion":7,"theme":{"moduleBinds":{"sky":65},"future":true}}
                    """);
        }
        var store = launch();
        UiRuntime.install(store);
        var chip = new GhBindChip(() -> "", key -> ClientModules.setBind("sky", key));
        var left = new GhMouse(0, 0, 0, 0, false);
        for (int clear : new int[]{GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE, 0}) {
            chip.mouseClicked(left);
            chip.keyPressed(new KeyInput(GLFW.GLFW_KEY_A, 0, 0));
            assertEquals(65, launch().settings().theme.moduleBinds.get("sky"));
            chip.mouseClicked(left);
            chip.keyPressed(new KeyInput(GLFW.GLFW_KEY_ESCAPE, 0, 0));
            assertEquals(65, ClientModules.bind("sky"), "Esc only cancels listening");
            if (clear == 0) {
                chip.mouseClicked(new GhMouse(0, 0, 1, 0, false));
            } else {
                chip.mouseClicked(left);
                chip.keyPressed(new KeyInput(clear, 0, 0));
            }
            assertFalse(store.isDirty());
            var saved = JsonParser.parseString(Files.readString(store.path())).getAsJsonObject().getAsJsonObject("theme");
            assertTrue(saved.getAsJsonObject("moduleBinds").isEmpty());
            if (legacy) assertTrue(saved.get("future").getAsBoolean());
            assertTrue(launch().settings().theme.moduleBinds.isEmpty());
        }
    }

    @Test
    void reassigningABindRemovesOldOwnerButKeepsOtherKeys() {
        var store = launch();
        UiRuntime.install(store);
        ClientModules.setBind("sky", 65);
        ClientModules.setBind("afk", 66);
        ClientModules.setBind("music", 65);
        assertEquals(java.util.Map.of("afk", 66, "music", 65), launch().settings().theme.moduleBinds);
        ClientModules.setBind("music", -1);
        assertEquals(java.util.Map.of("afk", 66), launch().settings().theme.moduleBinds);
    }

    @Test
    void freshInstallLeavesKeystrokesOff() {
        assertFalse(launch().settings().hud.keystrokes.enabled);
    }

    @Test
    void legacyClickCounterFieldIsIgnoredWithoutResettingOtherPreferences() throws IOException {
        Path path = Files.createDirectory(config.resolve("furrynixclient")).resolve("ui.json");
        Files.writeString(path, """
                {"schemaVersion":7,"hud":{"keystrokes":{"enabled":true,"showCps":false,
                  "showMouse":false,"showSpace":true,"scale":125}}}
                """);
        var store = launch();
        assertNull(store.lastBackup());
        var keys = store.settings().hud.keystrokes;
        assertTrue(keys.enabled);
        assertTrue(keys.showWasd);
        assertFalse(keys.showMouse);
        assertTrue(keys.showSpace);
        assertEquals(125, keys.scale);
    }

    @Test
    void v100DefaultsAreOptInAndNewSettingsRoundTrip() throws IOException {
        Path path = Files.createDirectory(config.resolve("furrynixclient")).resolve("ui.json");
        Files.writeString(path, """
                {"schemaVersion":7,"hud":{"music":{"enabled":true}},"visuals":{"sky":"SILVER_STORM","skySpeed":65}}
                """);
        var store = launch();
        var k = store.settings().hud.keystrokes;
        assertFalse(k.enabled);
        assertTrue(k.showMouse && k.showWasd && k.showSpace);
        assertEquals(100, k.scale);
        assertEquals(UiSettings.SkyPreset.SILVER_STORM, store.settings().visuals.sky);
        k.enabled = true;
        k.showMouse = k.showWasd = k.showSpace = false;
        k.scale = 140;
        k.opacity = 75;
        k.offsetX = 39;
        var v = store.settings().visuals;
        v.sky = UiSettings.SkyPreset.IMAGE;
        v.skyImage = "небо.jpg";
        v.skyColor = "#4477AA";
        v.skyRotation = 135;
        v.skyBrightness = 120;
        v.panoramic = true;
        store.markDirty();
        store.flush();
        var copy = launch().settings();
        assertTrue(copy.hud.music.enabled);
        assertEquals(65, copy.visuals.skySpeed);
        assertEquals(v.sky, copy.visuals.sky);
        assertEquals(v.skyImage, copy.visuals.skyImage);
        assertEquals(v.skyColor, copy.visuals.skyColor);
        assertEquals(135, copy.visuals.skyRotation);
        assertEquals(120, copy.visuals.skyBrightness);
        assertTrue(copy.visuals.panoramic);
        var saved = copy.hud.keystrokes;
        assertTrue(saved.enabled);
        assertFalse(saved.showMouse || saved.showWasd || saved.showSpace);
        assertEquals(140, saved.scale);
        assertEquals(75, saved.opacity);
        assertEquals(39, saved.offsetX);
    }
}
