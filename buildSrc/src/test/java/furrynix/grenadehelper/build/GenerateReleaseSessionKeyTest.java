package furrynix.grenadehelper.build;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.ToolProvider;
import java.lang.reflect.Method;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class GenerateReleaseSessionKeyTest {
    @Test
    void generatedClassReconstructsOnlyTheConfiguredPublicMaterial(@TempDir Path root) throws Exception {
        byte[] spki = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
                .getPublic().getEncoded();
        byte[] fingerprint = MessageDigest.getInstance("SHA-256").digest(spki);
        Path source = root.resolve(
                "furrynix/grenadehelper/auth/ReleaseSessionKey.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, GenerateReleaseSessionKey.sourceText(spki, fingerprint));
        Path classes = root.resolve("classes");
        Files.createDirectories(classes);

        int result = ToolProvider.getSystemJavaCompiler().run(
                null, null, null, "--release", "21", "-d",
                classes.toString(), source.toString());
        assertEquals(0, result);

        try (URLClassLoader loader = new URLClassLoader(
                new java.net.URL[]{classes.toUri().toURL()},
                ClassLoader.getPlatformClassLoader())) {
            Class<?> keyClass = Class.forName(
                    "furrynix.grenadehelper.auth.ReleaseSessionKey", true, loader);
            assertArrayEquals(spki, invoke(keyClass, "spki"));
            assertArrayEquals(fingerprint, invoke(keyClass, "fingerprint"));
        }
    }

    private static byte[] invoke(Class<?> type, String name) throws Exception {
        Method method = type.getDeclaredMethod(name);
        method.setAccessible(true);
        return (byte[]) method.invoke(null);
    }
}
