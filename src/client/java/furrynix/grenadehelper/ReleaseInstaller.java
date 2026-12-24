package furrynix.grenadehelper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Standalone installer: only JDK dependencies, so it can run after Fabric exits. */
public final class ReleaseInstaller {
    private static final Pattern RELEASE = Pattern.compile(
            "(?:grenadehelper-0\\.1\\.\\d+|furrynix-client-\\d+\\.\\d+\\.\\d+)-release-obf\\.jar");

    private ReleaseInstaller() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 6 && "--after-exit".equals(args[0])) {
            var game = ProcessHandle.of(Long.parseLong(args[1]));
            if (game.isPresent()) game.get().onExit().get(3, TimeUnit.MINUTES);
            Path source = Path.of(args[2]);
            if (!digest(source).equals(args[5])) throw new IOException("Staged release changed");
            install(source, Path.of(args[3]), args[4]);
            return;
        }
        if (args.length != 1) {
            throw new IllegalArgumentException("Close Minecraft, then run: java -jar <Furrynix Client release.jar> <mods directory>");
        }
        Path source = Path.of(ReleaseInstaller.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String version = ReleaseInstaller.class.getPackage().getImplementationVersion();
        install(source, Path.of(args[0]), version);
        System.out.println("Installed Furrynix Client v" + version);
    }

    public static String digest(Path file) throws Exception {
        var hash = MessageDigest.getInstance("SHA-256");
        try (var in = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) != -1;) hash.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    static void install(Path source, Path mods, String version) throws IOException {
        String name = "furrynix-client-" + version + "-release-obf.jar";
        if (!RELEASE.matcher(name).matches() || !source.getFileName().toString().equals(name)
                || !Files.isDirectory(mods) || !"mods".equals(mods.toRealPath().getFileName().toString())) {
            throw new IOException("Expected " + name + " and an existing Minecraft mods directory");
        }
        Path target = mods.resolve(name);
        boolean installed = Files.exists(target);
        if (installed && Files.mismatch(source, target) != -1) {
            throw new IOException("A different file already exists at " + target);
        }

        List<Path> previous;
        try (var files = Files.list(mods)) {
            previous = files.filter(file -> !file.equals(target))
                    .filter(file -> RELEASE.matcher(file.getFileName().toString()).matches())
                    .filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    .toList();
        }
        List<Path> disabled = new ArrayList<>();
        Path staged = installed ? null : Files.createTempFile(mods, ".furrynix-", ".tmp");
        try {
            if (!installed) {
                Files.copy(source, staged, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            for (Path old : previous) {
                Files.move(old, backup(old));
                disabled.add(old);
            }
            if (!installed) {
                Files.move(staged, target);
            }
        } catch (IOException failure) {
            for (Path old : disabled) {
                Files.move(backup(old), old);
            }
            throw failure;
        } finally {
            if (staged != null) {
                Files.deleteIfExists(staged);
            }
        }
    }

    private static Path backup(Path jar) {
        return jar.resolveSibling(jar.getFileName() + ".disabled");
    }
}
