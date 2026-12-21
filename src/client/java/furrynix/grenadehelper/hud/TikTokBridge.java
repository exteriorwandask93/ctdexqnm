package furrynix.grenadehelper.hud;

import furrynix.grenadehelper.config.ClientData;
import furrynix.grenadehelper.config.TikTokProxy;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Base64;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

final class TikTokBridge {
    private final ArrayBlockingQueue<String> commands = new ArrayBlockingQueue<>(1);
    private final Thread worker;
    private final String proxy;
    private volatile boolean closing;
    private volatile boolean cleanExit;
    private volatile long window;
    private volatile boolean interactive;
    private volatile String error;
    private String last;

    TikTokBridge(long game, String proxy, TikTokLayout.Bounds initial) {
        this.proxy = proxy;
        worker = Thread.ofPlatform().daemon().name("Furrynix TikTok").start(() -> run(game, initial));
    }

    boolean usesProxy(String value) {
        return proxy.equals(value);
    }

    static String proxyArgument(String value) {
        String normalized = TikTokProxy.normalize(value).orElseThrow(() -> new IllegalArgumentException("Invalid proxy"));
        return normalized.isEmpty() ? "--no-proxy-server" : "--proxy-server=" + normalized;
    }

    private static Path profile() {
        return ClientData.directory().resolve("tiktok-profile");
    }

    private static boolean safeDirectory(Path path) throws IOException {
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) return true;
        var attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        return attrs.isDirectory() && !attrs.isOther() && !attrs.isSymbolicLink();
    }

    synchronized void send(String command) {
        if (closing || command.equals(last)) return;
        last = command;
        commands.clear();
        commands.offer(command);
    }

    long window() {
        return window;
    }

    boolean interactive() {
        return interactive;
    }

    String error() {
        return error;
    }

    synchronized void close() {
        if (closing) return;
        closing = true;
        commands.clear();
        commands.offer("STOP");
    }

    boolean stopped() {
        return !worker.isAlive();
    }

    boolean awaitClose() {
        close();
        try {
            worker.join(6500);
            return stopped() && cleanExit;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    static String encodeScript(String source) {
        // Keep PowerShell's UTF-16 command below the Windows CreateProcess limit, including on CRLF checkouts.
        String compact = source.lines().map(String::strip).collect(Collectors.joining("\n"));
        return Base64.getEncoder().encodeToString(compact.getBytes(StandardCharsets.UTF_16LE));
    }

    private void run(long game, TikTokLayout.Bounds initial) {
        try (var script = TikTokBridge.class.getResourceAsStream("/furrynixclient/windows-tiktok.ps1")) {
            if (script == null || !safeDirectory(profile())) throw new IOException();
            Path shell = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            String source = new String(script.readAllBytes(), StandardCharsets.UTF_8);
            String encoded = encodeScript(source);
            var builder = new ProcessBuilder(shell.toString(), "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-EncodedCommand", encoded).redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.environment().put("FC_TIKTOK_PROFILE", profile().toAbsolutePath().toString());
            builder.environment().put("FC_GAME_WINDOW", Long.toString(game));
            builder.environment().put("FC_TIKTOK_PROXY_ARG", proxyArgument(proxy));
            builder.environment().put("FC_TIKTOK_BOUNDS", initial.geometry());
            if (closing) return;
            TikTokPlacement.repair(profile(), initial);
            if (closing) return;
            Process process = builder.start();
            try (var input = process.inputReader(StandardCharsets.UTF_8);
                 var output = process.outputWriter(StandardCharsets.UTF_8)) {
                Thread reader = Thread.ofVirtual().name("TikTok events").start(() -> {
                    try {
                        String line;
                        while ((line = input.readLine()) != null) response(line);
                    } catch (IOException ignored) {
                        // The helper pipe closes on shutdown.
                    }
                });
                while (process.isAlive()) {
                    String command = commands.poll(1, TimeUnit.SECONDS);
                    if (command == null) continue;
                    output.write(command + "\n");
                    output.flush();
                    if (command.equals("STOP")) break;
                }
                if (process.waitFor(5, TimeUnit.SECONDS)) reader.join(500);
            } finally {
                if (process.isAlive()) process.destroy();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException ignored) {
            // Windows PowerShell or the Edge app may be unavailable by policy.
        } finally {
            window = 0;
            if (!closing && error == null) error = "failed";
        }
    }

    static boolean isExitEvent(String line) {
        return "EXIT_INTERACT".equals(line);
    }

    private void response(String line) {
        if (line.startsWith("READY ")) window = Long.parseLong(line.substring(6));
        else if ("INTERACTIVE".equals(line)) interactive = true;
        else if ("PASSIVE".equals(line)) interactive = false;
        else if (isExitEvent(line)) {
            interactive = false;
            var client = MinecraftClient.getInstance();
            client.execute(() -> TikTokOverlay.exitEvent(client, this));
        } else if ("NO_EDGE".equals(line)) error = "missing";
        else if ("STOPPED".equals(line)) cleanExit = true;
    }

    static boolean resetProfile(TikTokBridge bridge) {
        if (bridge != null && !bridge.awaitClose()) return false;
        return clearProfile(ClientData.directory());
    }

    static boolean clearProfile(Path directory) {
        Path root = directory.resolve("tiktok-profile");
        for (int attempt = 0; attempt < 8; attempt++) {
            try {
                Thread.sleep(250);
                if (!safeDirectory(root)) return false;
                if (Files.notExists(root)) return true;
                // No FOLLOW_LINKS: a profile link must never take deletion outside this directory.
                Files.walkFileTree(root, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                        if (attrs.isOther()) throw new IOException("Unexpected profile junction");
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        Files.delete(file);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                        if (failure != null) throw failure;
                        Files.delete(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
                return true;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            } catch (IOException ignored) {
                // Edge can hold its profile files briefly after its window closes.
            }
        }
        return false;
    }
}
