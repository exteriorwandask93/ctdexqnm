package furrynix.grenadehelper.auth;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

/** Silently rejects release sessions under a debugger or with changed packaged classes. */
final class RuntimeClassGuard {
    private static final String MANIFEST = "META-INF/fc-integrity.properties";
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern BINARY_NAME = Pattern.compile("[A-Za-z0-9_$]+(?:\\.[A-Za-z0-9_$]+)*");
    private static final long RECHECK_NANOS = 10_000_000_000L;
    private final boolean releaseKeyPresent;
    private final String generatedKeyClassName;
    private long checkedAtNanos;
    private boolean checked;
    private volatile boolean intact;

    RuntimeClassGuard(EmbeddedSessionKey sessionKey) {
        this.releaseKeyPresent = sessionKey.configured();
        this.generatedKeyClassName = sessionKey.generatedClassName();
    }

    boolean isIntact() {
        return intact;
    }

    synchronized void refresh() {
        if (!releaseKeyPresent) {
            return;
        }
        long now = System.nanoTime();
        if (checked && (!intact || now - checkedAtNanos < RECHECK_NANOS)) {
            return;
        }
        intact = inspect();
        checked = true;
        checkedAtNanos = now;
    }

    private boolean inspect() {
        try {
            Properties hashes = new Properties();
            ClassLoader loader = RuntimeClassGuard.class.getClassLoader();
            try (InputStream stream = loader.getResourceAsStream(MANIFEST)) {
                if (stream == null) {
                    return FabricLoader.getInstance().isDevelopmentEnvironment();
                }
                hashes.load(stream);
            }
            if (hashes.isEmpty()) {
                return false;
            }

            boolean launcherAgent = false;
            for (String argument : java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                String lower = argument.toLowerCase(Locale.ROOT);
                if (lower.startsWith("-agentlib:jdwp") || lower.startsWith("-agentlib=jdwp")
                        || lower.startsWith("-xrunjdwp") || lower.equals("-xdebug")) {
                    return false;
                }
                launcherAgent |= lower.startsWith("-javaagent:");
            }
            // Offline launchers may legitimately use Java agents.
            if (launcherAgent) {
                Class<?>[] permitted = SessionProof.class.getPermittedSubclasses();
                if (permitted == null || permitted.length != 1
                        || permitted[0] != SessionTokenVerifier.VerifiedSessionProof.class) {
                    return false;
                }
            }

            Set<String> required = new LinkedHashSet<>(Set.of(
                    SupabaseAccessController.class.getName(),
                    SessionTokenVerifier.class.getName(),
                    SessionTokenVerifier.VerifiedSessionProof.class.getName(),
                    SessionProof.class.getName(),
                    SessionClock.class.getName(),
                    SessionCache.class.getName(),
                    DeviceFingerprint.class.getName(),
                    EmbeddedSessionKey.class.getName(),
                    RuntimeClassGuard.class.getName()));
            if (generatedKeyClassName == null) {
                return false;
            }
            required.add(generatedKeyClassName);
            for (String name : required) {
                if (!hashes.containsKey(name)) {
                    return false;
                }
            }
            for (String name : hashes.stringPropertyNames()) {
                String expected = hashes.getProperty(name, "");
                if (!BINARY_NAME.matcher(name).matches() || !HASH.matcher(expected).matches()) {
                    return false;
                }
                String resource = name.replace('.', '/') + ".class";
                try (InputStream classBytes = loader.getResourceAsStream(resource)) {
                    if (classBytes == null) {
                        return false;
                    }
                    byte[] actual = MessageDigest.getInstance("SHA-256").digest(classBytes.readAllBytes());
                    if (!MessageDigest.isEqual(actual, HexFormat.of().parseHex(expected))) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Exception | LinkageError ignored) {
            return false;
        }
    }
}
