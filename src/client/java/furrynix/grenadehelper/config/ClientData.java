package furrynix.grenadehelper.config;

import furrynix.grenadehelper.FurrynixClient;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;

public final class ClientData {
    private ClientData() {
    }

    public static Path directory() {
        return Location.PATH;
    }

    private static final class Location {
        static final Path PATH = migrate(FabricLoader.getInstance().getConfigDir());
    }

    static Path migrate(Path config) {
        Path target = config.resolve(FurrynixClient.MOD_ID);
        Path legacy = config.resolve("grenadehelper");
        if (Files.exists(target) || !Files.isDirectory(legacy)) {
            return target;
        }
        try {
            // Publish the directory only once both UI and access data are ready.
            Path staged = Files.createTempDirectory(config, ".furrynixclient-");
            for (String name : List.of("ui.json", "profiles.json", "access.json", "access-cache.json")) {
                Path source = legacy.resolve(name);
                if (Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
                    Files.copy(source, staged.resolve(name));
                }
            }
            Path profiles = legacy.resolve("profiles");
            if (Files.isDirectory(profiles, LinkOption.NOFOLLOW_LINKS)) {
                try (var files = Files.newDirectoryStream(profiles, "*.json")) {
                    Path dest = Files.createDirectory(staged.resolve("profiles"));
                    for (Path file : files) {
                        if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                            Files.copy(file, dest.resolve(file.getFileName()));
                        }
                    }
                }
            }
            return Files.move(staged, target);
        } catch (IOException failure) {
            LoggerFactory.getLogger("Furrynix Client").warn("Could not migrate client settings", failure);
            return Files.exists(target) ? target : legacy;
        }
    }
}
