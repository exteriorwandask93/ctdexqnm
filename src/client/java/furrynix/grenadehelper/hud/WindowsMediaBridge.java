package furrynix.grenadehelper.hud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** One opt-in SMTC session. PowerShell stays open between samples; the client only reads published snapshots. */
final class WindowsMediaBridge implements AutoCloseable {
    static final int COVER_SIZE = 48;
    private static final int POLL_MS = 850;

    record Track(String title, String artist, boolean playing, long position, long duration, double rate,
                 long sampledAt, int[] cover, boolean canSeek) {
        double progress(long now) {
            if (duration <= 0) {
                return 0;
            }
            double elapsed = playing ? Math.max(0, now - sampledAt) * rate : 0;
            return Math.clamp((position + elapsed) / duration, 0, 1);
        }

        boolean sameSong(Track other) {
            return other != null && title.equals(other.title) && artist.equals(other.artist);
        }
    }

    enum Command {
        PREVIOUS("previous"), TOGGLE_PLAY_PAUSE("toggle"), NEXT("next"), SEEK("SEEK");

        final String token;

        Command(String token) {
            this.token = token;
        }
    }

    static String request(Command command, boolean cover) {
        return (command == null ? "" : command.token + " ") + (cover ? "cover\n" : "track\n");
    }

    static String seekRequest(long positionMs, long durationMs) {
        return "SEEK " + Math.clamp(positionMs, 0, Math.max(0, durationMs)) + "\n";
    }

    static final class Commands {
        private final ArrayBlockingQueue<Command> queue = new ArrayBlockingQueue<>(2);
        private Seek target;
        private record Seek(Track song, long position) {}
        private long last;
        private boolean sent;

        synchronized void seek(Track song, long position) {
            if (target == null) queue.add(Command.SEEK);
            target = new Seek(song, position);
        }

        synchronized String takeSeek(Track latest, boolean cover) {
            Seek seek = target;
            target = null;
            if (latest == null || !latest.canSeek || !latest.sameSong(seek.song)) return request(null, cover);
            return seekRequest(seek.position, latest.duration);
        }

        boolean offer(Command command, long time) {
            if (command == Command.SEEK || (sent && time - last < 150) || !queue.isEmpty() || !queue.offer(command)) {
                return false;
            }
            last = time;
            sent = true;
            return true;
        }

        Command poll(long timeout) throws InterruptedException {
            return queue.poll(timeout, TimeUnit.MILLISECONDS);
        }
    }

    private final Commands commands = new Commands();
    private final Thread worker;
    private volatile Process process;
    private volatile Track latest;
    private volatile boolean wantCover;
    private volatile boolean closed;

    WindowsMediaBridge(boolean wantCover) {
        this.wantCover = wantCover;
        worker = Thread.ofPlatform().name("Furrynix Client-SMTC").daemon().start(this::poll);
    }

    static boolean supported() {
        return System.getProperty("os.name", "").startsWith("Windows");
    }

    Track sample(boolean showCover) {
        wantCover = showCover;
        Track track = latest;
        return track != null && now() - track.sampledAt() < 6000 ? track : null;
    }

    boolean send(Command command) {
        long time = now();
        Track track = latest;
        return !closed && track != null && time - track.sampledAt() < 6000 && commands.offer(command, time);
    }

    void seekTo(long positionMs) {
        Track track = latest;
        if (!closed && supported() && track != null && track.canSeek && now() - track.sampledAt < 6000) {
            commands.seek(track, positionMs);
        }
    }

    static long now() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    private void poll() {
        try (InputStream script = WindowsMediaBridge.class.getResourceAsStream("/furrynixclient/windows-media.ps1")) {
            if (closed || script == null || !supported()) {
                return;
            }
            Path shell = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            String command = new String(script.readAllBytes(), StandardCharsets.UTF_8);
            process = new ProcessBuilder(shell.toString(), "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-Command", command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try (var input = process.inputReader(StandardCharsets.UTF_8);
                 var output = process.outputWriter(StandardCharsets.UTF_8)) {
                Command pending = null;
                while (!closed) {
                    boolean cover = wantCover;
                    if (pending == Command.SEEK) {
                        Thread.sleep(35);
                        output.write(commands.takeSeek(latest, cover));
                    } else {
                        output.write(request(pending, cover));
                    }
                    output.flush();
                    String line = input.readLine();
                    if (line == null) {
                        break;
                    }
                    latest = parse(line, cover ? latest : null, now());
                    // A click wakes the poll immediately. Recheck shortly after a player changes tracks.
                    pending = commands.poll(pending == null ? POLL_MS : 180);
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException ignored) {
            // Windows versions without SMTC and systems with PowerShell disabled have no HUD.
        } finally {
            latest = null;
            stopProcess();
            process = null;
        }
    }

    @Override
    public void close() {
        closed = true;
        worker.interrupt();
        stopProcess();
    }

    private void stopProcess() {
        Process running = process;
        if (running != null) {
            running.toHandle().destroyForcibly();
        }
    }

    static Track parse(String line, Track previous, long now) {
        if ("null".equals(line)) {
            return null;
        }
        try {
            JsonObject json = JsonParser.parseString(line).getAsJsonObject();
            String title = clean(json.get("title").getAsString());
            if (title.isBlank()) {
                return null;
            }
            String artist = clean(json.get("artist").getAsString());
            int[] cover = null;
            if (json.has("cover") && !json.get("cover").isJsonNull()) {
                cover = decodeCover(json.get("cover").getAsString());
            } else if (previous != null && previous.title.equals(title) && previous.artist.equals(artist)) {
                cover = previous.cover;
            }
            long duration = Math.max(0, json.get("duration").getAsLong());
            return new Track(title, artist, json.get("playing").getAsBoolean(),
                    Math.clamp(json.get("position").getAsLong(), 0, duration), duration,
                    json.get("rate").getAsDouble(), now, cover, duration > 0
                            && (!json.has("canSeek") || json.get("canSeek").isJsonNull() || json.get("canSeek").getAsBoolean()));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String clean(String value) {
        int end = value.offsetByCodePoints(0, Math.min(256, value.codePointCount(0, value.length())));
        return value.substring(0, end).replaceAll("[\\p{Cntrl}§]", " ").strip();
    }

    private static int[] decodeCover(String encoded) {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width > 4096 || height > 4096) {
                    return null;
                }
                var params = reader.getDefaultReadParam();
                int stride = Math.max(1, Math.min(width, height) / COVER_SIZE);
                params.setSourceSubsampling(stride, stride, 0, 0);
                BufferedImage image = reader.read(0, params);
                int side = Math.min(image.getWidth(), image.getHeight());
                int[] pixels = new int[COVER_SIZE * COVER_SIZE];
                for (int y = 0; y < COVER_SIZE; y++) {
                    for (int x = 0; x < COVER_SIZE; x++) {
                        double dx = x + 0.5 - COVER_SIZE / 2.0;
                        double dy = y + 0.5 - COVER_SIZE / 2.0;
                        if (dx * dx + dy * dy <= COVER_SIZE * COVER_SIZE / 4.0) {
                            pixels[y * COVER_SIZE + x] = image.getRGB((image.getWidth() - side) / 2 + x * side / COVER_SIZE,
                                    (image.getHeight() - side) / 2 + y * side / COVER_SIZE);
                        }
                    }
                }
                return pixels;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }
}
