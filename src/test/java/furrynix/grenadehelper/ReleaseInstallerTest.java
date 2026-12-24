package furrynix.grenadehelper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ReleaseInstallerTest {
    @Test
    void postExitInstallerRejectsAChangedDownloadBeforeMovingAnyMod(@TempDir Path dir) throws Exception {
        Path mods = Files.createDirectory(dir.resolve("mods"));
        Path current = Files.writeString(mods.resolve("furrynix-client-1.2.1-release-obf.jar"), "installed");
        Path staged = Files.writeString(dir.resolve("furrynix-client-1.3.0-release-obf.jar"), "downloaded");
        String[] args = {"--after-exit", "2147483647", staged.toString(), mods.toString(), "1.3.0", ReleaseInstaller.digest(staged)};
        Files.writeString(staged, "changed");
        assertThrows(IOException.class, () -> ReleaseInstaller.main(args));
        assertEquals("installed", Files.readString(current));
        Files.writeString(staged, "downloaded");
        ReleaseInstaller.main(args);
        assertEquals("downloaded", Files.readString(mods.resolve(staged.getFileName())));
        assertFalse(Files.exists(current));
    }

    @Test
    void upgradesOnlyReleaseArtifactsAndIsIdempotent(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectory(dir.resolve("mods"));
        Path source = Files.writeString(dir.resolve("furrynix-client-1.0.0-release-obf.jar"), "new");
        String old = "grenadehelper-0.1.10-release-obf.jar";
        Files.writeString(mods.resolve(old), "old");
        Files.writeString(mods.resolve("furrynix-client-0.9.0-release-obf.jar"), "previous");
        Path unrelated = Files.writeString(mods.resolve("other-0.1.10-release-obf.jar"), "other");
        Path dev = Files.writeString(mods.resolve("furrynix-client-1.0.0-sources.jar"), "dev");

        ReleaseInstaller.install(source, mods, "1.0.0");
        ReleaseInstaller.install(source, mods, "1.0.0");
        assertFalse(Files.exists(mods.resolve(old)));
        assertEquals("old", Files.readString(mods.resolve(old + ".disabled")));
        assertFalse(Files.exists(mods.resolve("furrynix-client-0.9.0-release-obf.jar")));
        assertEquals("new", Files.readString(mods.resolve(source.getFileName())));
        assertEquals("other", Files.readString(unrelated));
        assertEquals("dev", Files.readString(dev));
        assertThrows(IOException.class, () -> ReleaseInstaller.install(source, mods, "1.0.1"));
    }
}
