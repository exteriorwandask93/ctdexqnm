package furrynix.grenadehelper.build;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.objectweb.asm.ClassReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class HardenReleaseJar extends DefaultTask {
    private static final Pattern MAPPING =
            Pattern.compile("^([^\\s]+) -> ([^\\s:]+):$");
    private static final Set<String> CRITICAL_CLASSES = Set.of(
            "furrynix.grenadehelper.hud.InfoOverlay",
            "furrynix.grenadehelper.hud.MusicOverlay",
            "furrynix.grenadehelper.ui.ClientConfigScreen"
    );

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getInputJar();

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getMappingFile();

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getCompileClasspath();

    @OutputFile
    public abstract RegularFileProperty getOutputJar();

    @TaskAction
    public void harden() throws Exception {
        Map<String, byte[]> entries = readJar(getInputJar().get().getAsFile().toPath());
        Map<String, byte[]> classes = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (isModClass(entry.getKey())) {
                classes.put(entry.getKey().substring(0, entry.getKey().length() - 6), entry.getValue());
            }
        }

        Set<String> authClasses = new LinkedHashSet<>();
        Set<String> criticalClasses = new LinkedHashSet<>();
        readTargets(getMappingFile().get().getAsFile().toPath(), classes.keySet(),
                authClasses, criticalClasses);

        List<Path> classpath = getCompileClasspath().getFiles().stream()
                .map(java.io.File::toPath)
                .toList();
        try (ClasspathHierarchy hierarchy = new ClasspathHierarchy(classes, classpath)) {
            BytecodeHardener hardener = new BytecodeHardener();
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                byte[] transformed = hardener.transform(
                        entry.getValue(), authClasses, criticalClasses, hierarchy);
                entries.put(entry.getKey() + ".class", transformed);
            }

            Map<String, byte[]> finalClasses = new LinkedHashMap<>();
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                if (!isModClass(entry.getKey())) continue;
                String internalName = entry.getKey().substring(0, entry.getKey().length() - 6);
                finalClasses.put(internalName, entry.getValue());
            }

            ClasspathHierarchy verificationHierarchy =
                    new ClasspathHierarchy(finalClasses, classpath);
            try {
                ClassLoader loader = verificationHierarchy.verifierClassLoader();
                for (Map.Entry<String, byte[]> entry : finalClasses.entrySet()) {
                    BytecodeVerifier.verifyWithClasspath(
                            entry.getValue(), entry.getKey(), loader);
                }
            } finally {
                verificationHierarchy.close();
            }
        }

        writeJar(getOutputJar().get().getAsFile().toPath(), entries);
        getLogger().lifecycle("Hardened and verified {} mod class files.", classes.size());
    }

    private static void readTargets(
            Path mappingFile,
            Collection<String> classNames,
            Set<String> authClasses,
            Set<String> criticalClasses) throws IOException {
        Map<String, String> outputNames = new LinkedHashMap<>();
        for (String line : Files.readAllLines(mappingFile)) {
            Matcher matcher = MAPPING.matcher(line);
            if (matcher.matches()) {
                outputNames.put(matcher.group(1), matcher.group(2));
            }
        }

        for (String originalName : outputNames.keySet()) {
            String obfuscatedName = outputNames.get(originalName).replace('.', '/');
            if (originalName.startsWith("furrynix.grenadehelper.auth.")) {
                authClasses.add(obfuscatedName);
                criticalClasses.add(obfuscatedName);
            }
            if (isCritical(originalName)) criticalClasses.add(obfuscatedName);
        }
        for (String originalName : CRITICAL_CLASSES) {
            if (classNames.contains(originalName.replace('.', '/'))) {
                criticalClasses.add(originalName.replace('.', '/'));
            }
        }
        for (String originalName : outputNames.keySet()) {
            if (originalName.startsWith("furrynix.grenadehelper.auth.")
                    && classNames.contains(originalName.replace('.', '/'))) {
                authClasses.add(originalName.replace('.', '/'));
                criticalClasses.add(originalName.replace('.', '/'));
            }
        }
    }

    private static boolean isCritical(String name) {
        return name.startsWith("furrynix.grenadehelper.auth.")
                || CRITICAL_CLASSES.contains(name);
    }

    private static boolean isModClass(String name) {
        return name.endsWith(".class")
                && !name.startsWith("META-INF/")
                && !name.startsWith("META-INF\\");
    }

    private static Map<String, byte[]> readJar(Path jarPath) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            var iterator = jar.entries();
            while (iterator.hasMoreElements()) {
                JarEntry entry = iterator.nextElement();
                if (entry.isDirectory() || isSignature(entry.getName())) continue;
                try (InputStream input = jar.getInputStream(entry)) {
                    entries.put(entry.getName(), input.readAllBytes());
                }
            }
        }
        return entries;
    }

    static void writeJar(Path output, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(output.getParent());
        try (OutputStream outputStream = Files.newOutputStream(output);
             JarOutputStream jar = new JarOutputStream(outputStream)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                if (isSignature(entry.getKey())) continue;
                JarEntry jarEntry = new JarEntry(entry.getKey());
                jar.putNextEntry(jarEntry);
                jar.write(entry.getValue());
                jar.closeEntry();
            }
        }
    }

    private static boolean isSignature(String name) {
        String upper = name.toUpperCase(java.util.Locale.ROOT);
        return upper.startsWith("META-INF/")
                && (upper.endsWith(".SF") || upper.endsWith(".RSA")
                || upper.endsWith(".DSA") || upper.endsWith(".EC"));
    }
}
