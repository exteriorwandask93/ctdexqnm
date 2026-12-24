package furrynix.grenadehelper.ui;

import com.google.gson.JsonParser;
import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.ReleaseInstaller;
import furrynix.grenadehelper.auth.SupabaseAccessController;
import furrynix.grenadehelper.auth.UpdateInfo;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import java.time.Duration;
import java.util.function.IntConsumer;
import java.util.jar.JarFile;

/** Direct installation is restricted to the standard private release bucket and an official installed JAR. */
record ReleaseDownload(Path file, Path mods, String version, String digest) {
    private static final int LIMIT = 64 * 1024 * 1024;

    private static String filename(String version) {
        return "furrynix-client-" + version + "-release-obf.jar";
    }

    static boolean official(UpdateInfo info) {
        String version = info.targetVersion();
        if (version == null || !info.hasDownload()) return false;
        String expected = SupabaseAccessController.RELEASE_ORIGIN
                + "/storage/v1/object/sign/mod-releases/releases/v" + version + "/" + filename(version);
        return info.downloadUrl().startsWith(expected + "?") && URI.create(info.downloadUrl()).getFragment() == null;
    }

    static Path installedMods(UpdateInfo info) {
        if (!official(info)) return null;
        var loader = FabricLoader.getInstance();
        Path mods = loader.getGameDir().resolve("mods").toAbsolutePath().normalize();
        Path running = mods.resolve(filename(info.currentVersion()));
        if (loader.isDevelopmentEnvironment() || !Files.isRegularFile(running, LinkOption.NOFOLLOW_LINKS)) return null;
        return loader.getModContainer(FurrynixClient.MOD_ID).orElseThrow().getOrigin().getPaths().stream()
                .anyMatch(path -> path.toAbsolutePath().normalize().equals(running)) ? mods : null;
    }

    static ReleaseDownload fetch(UpdateInfo info, Path mods, IntConsumer progress) throws Exception {
        if (!official(info)) throw new IOException("Not an official release");
        String version = info.targetVersion();
        Path dir = Files.createTempDirectory("furrynix-update-");
        Path file = dir.resolve(filename(version));
        try {
            var request = HttpRequest.newBuilder(URI.create(info.downloadUrl())).timeout(Duration.ofSeconds(90)).build();
            try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER).build()) {
                var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (var input = response.body(); var output = Files.newOutputStream(file)) {
                    long length = response.headers().firstValueAsLong("content-length").orElse(-1);
                    if (response.statusCode() != 200 || length > LIMIT) throw new IOException("Release unavailable");
                    byte[] buffer = new byte[65536];
                    int total = 0;
                    for (int n; (n = input.read(buffer)) >= 0;) {
                        total += n;
                        if (total > LIMIT) throw new IOException("Oversized release");
                        output.write(buffer, 0, n);
                        if (length > 0) progress.accept((int) Math.min(99, total * 100L / length));
                    }
                    if (length >= 0 && total != length) throw new IOException("Truncated release");
                }
            }
            verify(file, version);
            return new ReleaseDownload(file, mods, version, ReleaseInstaller.digest(file));
        } catch (Exception failure) {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
            throw failure;
        }
    }

    static void verify(Path file, String version) throws Exception {
        try (var jar = new JarFile(file.toFile())) {
            var metadata = jar.getJarEntry("fabric.mod.json");
            var index = jar.getJarEntry("META-INF/fc-integrity.properties");
            if (metadata == null || metadata.getSize() > 65536 || index == null || index.getSize() > 1_048_576
                    || jar.getManifest() == null || !version.equals(jar.getManifest().getMainAttributes().getValue("Implementation-Version"))) {
                throw new IOException("Invalid release metadata");
            }
            Properties hashes = new Properties();
            try (var input = jar.getInputStream(index)) {
                hashes.load(input);
            }
            if (!hashes.containsKey(FurrynixClient.class.getName()) || !hashes.containsKey(ReleaseInstaller.class.getName())) {
                throw new IOException("Incomplete release index");
            }
            var sha = MessageDigest.getInstance("SHA-256");
            var entries = jar.entries();
            long remaining = LIMIT;
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) continue;
                remaining -= entry.getSize();
                if (remaining < 0) throw new IOException("Oversized release classes");
                String key = name.substring(0, name.length() - 6).replace('/', '.');
                try (var input = jar.getInputStream(entry)) {
                    String actual = HexFormat.of().formatHex(sha.digest(input.readAllBytes()));
                    if (!actual.equals(hashes.remove(key))) throw new IOException("Release class mismatch");
                }
            }
            if (!hashes.isEmpty()) throw new IOException("Missing release classes");
            try (var stream = jar.getInputStream(metadata)) {
                var mod = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                if (!FurrynixClient.MOD_ID.equals(mod.get("id").getAsString()) || !version.equals(mod.get("version").getAsString())) {
                    throw new IOException("Unexpected mod or version");
                }
            }
        }
    }

    void installAfterExit() throws IOException {
        // Load the current installer from a private copy so Windows can move the old JAR after the game exits.
        String name = ReleaseInstaller.class.getName();
        String resource = name.replace('.', '/') + ".class";
        Path root = file.getParent();
        Path helper = root.resolve(resource);
        Files.createDirectories(helper.getParent());
        try (var input = ReleaseInstaller.class.getResourceAsStream("/" + resource)) {
            if (input == null) throw new IOException("Installer not available");
            Files.copy(input, helper, StandardCopyOption.REPLACE_EXISTING);
        }
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path java = Files.isExecutable(bin.resolve("javaw.exe")) ? bin.resolve("javaw.exe") : bin.resolve("java");
        new ProcessBuilder(java.toString(), "-cp", root.toString(), name, "--after-exit", Long.toString(ProcessHandle.current().pid()),
                file.toString(), mods.toString(), version, digest)
                .redirectErrorStream(true).redirectOutput(root.resolve("install.log").toFile()).start();
    }
}
