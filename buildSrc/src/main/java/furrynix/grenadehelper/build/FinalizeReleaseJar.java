package furrynix.grenadehelper.build;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

public abstract class FinalizeReleaseJar extends DefaultTask {
    private static final String INTEGRITY_PATH = "META-INF/fc-integrity.properties";

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getInputJar();

    @Classpath
    public abstract ConfigurableFileCollection getReleaseClasspath();

    @OutputFile
    public abstract RegularFileProperty getOutputJar();

    @TaskAction
    public void finalizeJar() throws Exception {
        Path inputPath = getInputJar().get().getAsFile().toPath();
        Path outputPath = getOutputJar().get().getAsFile().toPath();
        Map<String, String> hashes = new TreeMap<>();
        Map<String, byte[]> classes = new LinkedHashMap<>();

        try (JarFile input = new JarFile(inputPath.toFile())) {
            var entries = input.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || entry.getName().equals(INTEGRITY_PATH)
                        || isSignature(entry.getName())) continue;
                try (InputStream stream = input.getInputStream(entry)) {
                    byte[] bytes = stream.readAllBytes();
                    if (entry.getName().endsWith(".class")
                            && !entry.getName().startsWith("META-INF/")) {
                        String className = entry.getName().substring(0, entry.getName().length() - 6);
                        var writer = new ClassWriter(0);
                        new ClassReader(bytes).accept(writer, ClassReader.SKIP_DEBUG);
                        bytes = writer.toByteArray();
                        classes.put(className, bytes);
                        hashes.put(className.replace('/', '.'), HexFormat.of().formatHex(
                                MessageDigest.getInstance("SHA-256").digest(bytes)));
                    }
                }
            }
        }

        if (hashes.isEmpty()) throw new GradleException("Release jar has no mod class files.");
        try (var hierarchy = new ClasspathHierarchy(classes,
                getReleaseClasspath().getFiles().stream().map(java.io.File::toPath).toList())) {
            ClassLoader loader = hierarchy.verifierClassLoader();
            for (var entry : classes.entrySet()) {
                BytecodeVerifier.verifyWithClasspath(entry.getValue(), entry.getKey(), loader);
            }
        }

        byte[] integrity = integrityFile(hashes);
        Files.createDirectories(outputPath.getParent());
        try (JarFile input = new JarFile(inputPath.toFile());
             OutputStream outputStream = Files.newOutputStream(outputPath);
             JarOutputStream output = new JarOutputStream(outputStream)) {
            var entries = input.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || entry.getName().equals(INTEGRITY_PATH)
                        || isSignature(entry.getName())) continue;
                output.putNextEntry(new JarEntry(entry.getName()));
                String name = entry.getName();
                byte[] classBytes = name.endsWith(".class") ? classes.get(name.substring(0, name.length() - 6)) : null;
                if (classBytes != null) {
                    output.write(classBytes);
                } else {
                    try (InputStream stream = input.getInputStream(entry)) {
                        stream.transferTo(output);
                    }
                }
                output.closeEntry();
            }
            output.putNextEntry(new JarEntry(INTEGRITY_PATH));
            output.write(integrity);
            output.closeEntry();
        }

        getLogger().lifecycle(
                "Verified and indexed {} release class files in {}.", hashes.size(), INTEGRITY_PATH);
    }

    private static byte[] integrityFile(Map<String, String> hashes) {
        StringBuilder content = new StringBuilder();
        hashes.forEach((name, hash) -> content.append(name).append('=').append(hash).append('\n'));
        return content.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static boolean isSignature(String name) {
        String upper = name.toUpperCase(java.util.Locale.ROOT);
        return upper.startsWith("META-INF/")
                && (upper.endsWith(".SF") || upper.endsWith(".RSA")
                || upper.endsWith(".DSA") || upper.endsWith(".EC"));
    }
}
