package furrynix.grenadehelper.hud;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

final class WindowsMediaBridgeTest {
    private static final String SONG = """
            {"title":"Звёзды 🌌","artist":"A\\nB","playing":true,"position":500,"duration":2000,"rate":1.5}""";

    @Test
    void playingTimelineInterpolatesAndStopsAtTrackEnd() {
        var track = WindowsMediaBridge.parse(SONG, null, 100);
        assertNotNull(track);
        assertEquals("Звёзды 🌌", track.title());
        assertEquals("A B", track.artist());
        assertEquals(0.25, track.progress(100));
        assertEquals(0.625, track.progress(600));
        assertEquals(1, track.progress(9999));
    }

    @Test
    void pausedAndUnknownDurationDoNotAdvance() {
        var paused = WindowsMediaBridge.parse(SONG.replace("true", "false"), null, 100);
        assertFalse(paused.playing());
        assertEquals(0.25, paused.progress(9999));
        var live = WindowsMediaBridge.parse(SONG.replace("2000", "0"), null, 100);
        assertEquals(0, live.progress(9999));
    }

    @Test
    void badOrEmptySessionsDoNotProduceAPlaceholderHud() {
        for (String line : new String[]{"null", "{}", "invalid", SONG.replace("Звёзды 🌌", " ")}) {
            assertNull(WindowsMediaBridge.parse(line, null, 0));
        }
    }

    @Test
    void coverIsCroppedAndOnlyReusedForTheSameTrack() throws IOException {
        var image = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(2, 1, 0xFF1256AB);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        String encoded = Base64.getEncoder().encodeToString(bytes.toByteArray());
        String sample = SONG.replace("}", ",\"cover\":\"" + encoded + "\"}");
        var first = WindowsMediaBridge.parse(sample, null, 0);
        int side = WindowsMediaBridge.COVER_SIZE;
        assertEquals(side * side, first.cover().length);
        assertEquals(0, first.cover()[0]);
        assertEquals(0xFF1256AB, first.cover()[side / 2 * side + side / 2]);
        assertSame(first.cover(), WindowsMediaBridge.parse(SONG, first, 850).cover());
        assertNull(WindowsMediaBridge.parse(SONG.replace("Звёзды", "Луна"), first, 850).cover());
        assertNull(WindowsMediaBridge.parse(sample.replace(encoded, "%"), null, 0).cover());
    }

    @Test
    void commandsUseFixedTokensAndRequestFreshMetadata() {
        assertEquals("track\n", WindowsMediaBridge.request(null, false));
        assertEquals("cover\n", WindowsMediaBridge.request(null, true));
        assertEquals("previous track\n", WindowsMediaBridge.request(WindowsMediaBridge.Command.PREVIOUS, false));
        assertEquals("toggle cover\n", WindowsMediaBridge.request(WindowsMediaBridge.Command.TOGGLE_PLAY_PAUSE, true));
        assertEquals("next track\n", WindowsMediaBridge.request(WindowsMediaBridge.Command.NEXT, false));
    }

    @Test
    void debounceAndBusyWorkerCannotBuildUpPlaybackCommands() throws InterruptedException {
        var commands = new WindowsMediaBridge.Commands();
        var next = WindowsMediaBridge.Command.NEXT;
        var toggle = WindowsMediaBridge.Command.TOGGLE_PLAY_PAUSE;
        assertTrue(commands.offer(next, 0));
        assertEquals(next, commands.poll(0));
        assertFalse(commands.offer(toggle, 149));
        assertTrue(commands.offer(toggle, 150));
        assertFalse(commands.offer(next, 400));
        assertEquals(toggle, commands.poll(0));
        assertTrue(commands.offer(next, 401));
        assertEquals(next, commands.poll(0));
        assertNull(commands.poll(0));
    }
}
