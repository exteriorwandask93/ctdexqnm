package furrynix.grenadehelper.ui;

import furrynix.grenadehelper.FurrynixClient;
import furrynix.grenadehelper.ReleaseInstaller;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.*;

class ReleaseDownloadTest {
    @Test
    void checksIdentityVersionAndClassIntegrityBeforeOfferingInstall(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("release.jar");
        release(file, "furrynixclient", false);
        assertDoesNotThrow(() -> ReleaseDownload.verify(file, "1.4.0"));
        assertThrows(IOException.class, () -> ReleaseDownload.verify(file, "1.5.0"));
        release(file, "other", false);
        assertThrows(IOException.class, () -> ReleaseDownload.verify(file, "1.4.0"));
        release(file, "furrynixclient", true);
        assertThrows(IOException.class, () -> ReleaseDownload.verify(file, "1.4.0"));
    }

    private static void release(Path file, String id, boolean corrupt) throws Exception {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.IMPLEMENTATION_VERSION, "1.4.0");
        try (var jar = new JarOutputStream(Files.newOutputStream(file), manifest)) {
            var index = new StringBuilder();
            for (var type : new Class<?>[]{FurrynixClient.class, ReleaseInstaller.class}) {
                String name = type.getName().replace('.', '/') + ".class";
                try (var input = type.getResourceAsStream("/" + name)) {
                    assertNotNull(input);
                    byte[] bytes = input.readAllBytes();
                    String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                    index.append(type.getName()).append('=').append(hash).append('\n');
                    jar.putNextEntry(new JarEntry(name));
                    if (corrupt) bytes[0] ^= 1;
                    jar.write(bytes);
                }
            }
            jar.putNextEntry(new JarEntry("META-INF/fc-integrity.properties"));
            jar.write(index.toString().getBytes(StandardCharsets.UTF_8));
            jar.putNextEntry(new JarEntry("fabric.mod.json"));
            jar.write(("{\"id\":\"" + id + "\",\"version\":\"1.4.0\"}").getBytes(StandardCharsets.UTF_8));
        }
    }
}
