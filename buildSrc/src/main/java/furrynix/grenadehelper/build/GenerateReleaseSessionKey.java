package furrynix.grenadehelper.build;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.TaskAction;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public abstract class GenerateReleaseSessionKey extends DefaultTask {
    @Input
    @Optional
    public abstract Property<String> getEncodedPublicKey();

    @OutputDirectory
    public abstract DirectoryProperty getOutputDirectory();

    @TaskAction
    public void generateSource() throws Exception {
        String encoded = getEncodedPublicKey().getOrElse("").trim();
        byte[] spki = encoded.isEmpty() ? new byte[0] : decodeAndValidate(encoded);
        byte[] fingerprint = spki.length == 0
                ? new byte[0]
                : MessageDigest.getInstance("SHA-256").digest(spki);

        File outputDirectory = getOutputDirectory().get().getAsFile();
        File source = new File(outputDirectory,
                "furrynix/grenadehelper/auth/ReleaseSessionKey.java");
        Files.createDirectories(source.toPath().getParent());
        Files.writeString(source.toPath(), sourceText(spki, fingerprint),
                StandardCharsets.UTF_8);
    }

    private static byte[] decodeAndValidate(String encoded) {
        final byte[] spki;
        try {
            spki = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException exception) {
            throw new GradleException(
                    "accessEd25519PublicKey / ACCESS_ED25519_PUBLIC_KEY must be standard Base64 SPKI DER.",
                    exception);
        }

        try {
            PublicKey key = KeyFactory.getInstance("Ed25519")
                    .generatePublic(new X509EncodedKeySpec(spki));
            if (!MessageDigest.isEqual(spki, key.getEncoded())) {
                throw new GradleException("The configured Ed25519 public key is not canonical SPKI DER.");
            }
            return spki;
        } catch (GradleException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new GradleException(
                    "The configured public key is not a valid Ed25519 SPKI DER key.", exception);
        }
    }

    static String sourceText(byte[] spki, byte[] fingerprint) {
        SecureRandom random = new SecureRandom();
        StringBuilder source = new StringBuilder("""
                package furrynix.grenadehelper.auth;

                final class ReleaseSessionKey {
                    private ReleaseSessionKey() {}
                """);
        appendValueMethod(source, "spki", spki, random);
        appendValueMethod(source, "fingerprint", fingerprint, random);
        source.append("""
                    private static byte[] decode(int[] values, int mask) {
                        byte[] result = new byte[values.length];
                        for (int i = 0; i < values.length; i++) {
                            result[i] = (byte) (values[i] ^ mask);
                        }
                        return result;
                    }

                    private static byte[] join(byte[][] parts) {
                        int length = 0;
                        for (byte[] part : parts) length += part.length;
                        byte[] result = new byte[length];
                        int offset = 0;
                        for (byte[] part : parts) {
                            System.arraycopy(part, 0, result, offset, part.length);
                            offset += part.length;
                        }
                        return result;
                    }
                }
                """);
        return source.toString();
    }

    private static void appendValueMethod(
            StringBuilder source, String methodName, byte[] bytes, SecureRandom random) {
        source.append("    static byte[] ").append(methodName).append("() {").append(System.lineSeparator());
        if (bytes.length == 0) {
            source.append("        return new byte[0];").append(System.lineSeparator());
        } else {
            List<String> chunks = new ArrayList<>();
            for (int offset = 0; offset < bytes.length; offset += 8) {
                int key = random.nextInt(1, 256);
                int end = Math.min(bytes.length, offset + 8);
                source.append("        byte[] p").append(chunks.size())
                        .append(" = decode(new int[]{");
                for (int i = offset; i < end; i++) {
                    if (i > offset) source.append(',');
                    source.append(Byte.toUnsignedInt(bytes[i]) ^ key);
                }
                source.append("}, ").append(key).append(");").append(System.lineSeparator());
                chunks.add("p" + (chunks.size()));
            }
            source.append("        return join(new byte[][]{")
                    .append(String.join(",", chunks)).append("});")
                    .append(System.lineSeparator());
        }
        source.append("    }").append(System.lineSeparator());
    }
}
