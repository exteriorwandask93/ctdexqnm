package furrynix.grenadehelper.hud;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import static org.junit.jupiter.api.Assertions.*;

class TikTokBridgeTest {
    @Test
    void edgeLaunchReceivesOnlyOneValidatedProxyArgument() {
        assertEquals("--no-proxy-server", TikTokBridge.proxyArgument(""));
        assertEquals("--no-proxy-server", TikTokBridge.proxyArgument("   "));
        assertEquals("--proxy-server=socks5://127.0.0.1:1080", TikTokBridge.proxyArgument("SOCKS5://127.0.0.1:1080"));
        assertEquals("--proxy-server=[::1]:8080", TikTokBridge.proxyArgument("[::1]:8080"));
        assertThrows(IllegalArgumentException.class, () -> TikTokBridge.proxyArgument("localhost:80 --extra"));
    }

    @Test
    void restartRepairsCollapsedBoundsButPreservesTheAccount(@TempDir Path profile) throws IOException {
        Path dir = Files.createDirectories(profile.resolve("Default"));
        Path prefs = Files.writeString(dir.resolve("Preferences"), """
                {"browser":{"window_placement":{"minimized":true,"left":1,"top":2,"right":21,"bottom":32,"other":7}},
                 "unrelated":{"flag":true,"nullable":null}}
                """);
        Path cookies = Files.writeString(dir.resolve("Cookies"), "keep");
        Path session = Files.writeString(Files.createDirectory(dir.resolve("Session Storage")).resolve("data"), "keep");
        var bounds = new TikTokLayout.Bounds(-1920, 40, 360, 640);
        TikTokPlacement.repair(profile, bounds);
        String repaired = Files.readString(prefs);
        var root = JsonParser.parseString(repaired).getAsJsonObject();
        var placement = root.getAsJsonObject("browser").getAsJsonObject("window_placement");
        assertFalse(placement.get("minimized").getAsBoolean());
        assertEquals(-1560, placement.get("right").getAsInt());
        assertEquals(680, placement.get("bottom").getAsInt());
        assertEquals(7, placement.get("other").getAsInt());
        assertTrue(root.getAsJsonObject("unrelated").get("nullable").isJsonNull());
        assertEquals("keep", Files.readString(cookies));
        assertEquals("keep", Files.readString(session));
        TikTokPlacement.repair(profile, new TikTokLayout.Bounds(20, 20, 540, 960));
        assertEquals(repaired, Files.readString(prefs));
    }

    @Test
    void packagedHelperFitsWindowsCommandLineAndUsesDpiScaledCrop() throws IOException {
        try (var input = getClass().getResourceAsStream("/furrynixclient/windows-tiktok.ps1")) {
            assertNotNull(input);
            String script = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(TikTokBridge.encodeScript(script).length() < 32000);
            assertTrue(script.contains("Math.Round(36 * (dpi == 0 ? 96 : dpi) / 96.0"));
            assertTrue(script.contains("x, y - crop, w, height + crop"));
            assertTrue(script.contains("CreateRoundRectRgn(0, crop, w, height + crop"));
        }
    }

    @Test
    void dpiCropUsesTheActualPackagedWindowHelper() throws Exception {
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        String shell = windows ? "powershell.exe" : "pwsh";
        String command = """
                $ErrorActionPreference = 'Stop'
                $source = [Console]::In.ReadToEnd()
                $tokens = $errors = $null
                $null = [Management.Automation.Language.Parser]::ParseInput($source, [ref]$tokens, [ref]$errors)
                if ($errors) { throw $errors }
                $code = $tokens | Where-Object Kind -eq HereStringLiteral
                Add-Type -TypeDefinition $code.Value
                foreach ($dpi in 0,96,120,144,192) { [AppWindow]::Crop($dpi) }
                """;
        Process process;
        try {
            process = new ProcessBuilder(shell, "-NoProfile", "-NonInteractive", "-Command", command)
                    .redirectErrorStream(true).start();
        } catch (IOException unavailable) {
            if (windows) throw unavailable;
            assumeTrue(false, "PowerShell is required to compile the Windows helper");
            return;
        }
        try (var script = getClass().getResourceAsStream("/furrynixclient/windows-tiktok.ps1");
             var stdin = process.getOutputStream()) {
            assertNotNull(script);
            script.transferTo(stdin);
        }
        try {
            assertTrue(process.waitFor(30, TimeUnit.SECONDS));
            String result = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            assertEquals(0, process.exitValue(), result);
            assertEquals("36 36 45 54 72", result.replaceAll("\\s+", " "));
        } finally {
            process.destroy();
        }
    }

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
