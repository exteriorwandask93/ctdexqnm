package furrynix.grenadehelper.hud;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class MusicSeekTest {
    @Test
    void clampsRequestsAndConvertsToWinRtTicksInPackagedScript() throws IOException {
        assertEquals("SEEK 0\n", WindowsMediaBridge.seekRequest(-55, 5000));
        assertEquals("SEEK 1234\n", WindowsMediaBridge.seekRequest(1234, 5000));
        assertEquals("SEEK 5000\n", WindowsMediaBridge.seekRequest(Long.MAX_VALUE, 5000));
        assertEquals("SEEK 0\n", WindowsMediaBridge.seekRequest(10, -1));
        try (var in = getClass().getResourceAsStream("/furrynixclient/windows-media.ps1")) {
            assertNotNull(in);
            String script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            var conversion = Pattern.compile("[$]ticks = [$]positionMs [*] ([0-9]+)L").matcher(script);
            assertTrue(conversion.find());
            assertEquals(12_340_000L, 1234L * Long.parseLong(conversion.group(1)));
            assertTrue(script.contains("TryChangePlaybackPositionAsync($ticks)"));
        }
    }

    @Test
    void durationAndExplicitPlaybackCapabilityGateSeeking() {
        String json = """
                {"title":"Track","artist":"Artist","position":0,"duration":9000,"playing":false,"rate":1}
                """;
        assertTrue(WindowsMediaBridge.parse(json, null, 0).canSeek());
        assertFalse(WindowsMediaBridge.parse(json.replace("}", ",\"canSeek\":false}"), null, 0).canSeek());
        assertFalse(WindowsMediaBridge.parse(json.replace("9000", "0"), null, 0).canSeek());
    }

    @Test
    void coalescesScrubsAndDoesNotSeekTheNextTrack() throws InterruptedException {
        var queue = new WindowsMediaBridge.Commands();
        var song = new WindowsMediaBridge.Track("First", "Artist", true, 0, 5000, 1, 0, null, true);
        var next = new WindowsMediaBridge.Track("Second", "Artist", true, 0, 5000, 1, 0, null, true);
        queue.seek(song, 2400);
        queue.seek(song, 1000);
        assertEquals(WindowsMediaBridge.Command.SEEK, queue.poll(0));
        queue.seek(song, 0);
        assertEquals("SEEK 0\n", queue.takeSeek(song, false));
        assertNull(queue.poll(0));
        queue.seek(song, 3400);
        assertEquals(WindowsMediaBridge.Command.SEEK, queue.poll(0));
        assertEquals("track\n", queue.takeSeek(next, false));
    }

    @Test
    void ratioIncludesBothEdgesAndPreviewDoesNotWrapMinutes() {
        assertEquals(0, MusicOverlay.seekPosition(9, 10, 110, 12345));
        assertEquals(0, MusicOverlay.seekPosition(10, 10, 110, 12345));
        assertEquals(0, MusicOverlay.seekPosition(10.5, 10, 110, 12345));
        assertEquals(6173, MusicOverlay.seekPosition(60, 10, 110, 12345));
        assertEquals(12345, MusicOverlay.seekPosition(111, 10, 110, 12345));
        assertEquals(0, MusicOverlay.seekPosition(25, 20, 20, 12345));
        assertEquals("0:00", MusicOverlay.time(0));
        assertEquals("1:09", MusicOverlay.time(69999));
        assertEquals("62:11", MusicOverlay.time(3731000));
    }
}
