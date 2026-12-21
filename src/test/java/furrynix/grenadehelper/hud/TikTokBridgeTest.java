package furrynix.grenadehelper.hud;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TikTokBridgeTest {
    @Test
    void resetOnlyRemovesTheDedicatedProfile(@TempDir Path directory) throws IOException {
        Path profile = directory.resolve("tiktok-profile");
        Path nested = Files.createDirectories(profile.resolve("Default/Cache"));
        Files.writeString(nested.resolve("data"), "test");
        Path settings = Files.writeString(directory.resolve("ui.json"), "{}");
        assertTrue(TikTokBridge.clearProfile(directory));
        assertFalse(Files.exists(profile));
        assertEquals("{}", Files.readString(settings));
    }
}
