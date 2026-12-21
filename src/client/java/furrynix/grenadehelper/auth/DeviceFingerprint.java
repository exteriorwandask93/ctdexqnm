package furrynix.grenadehelper.auth;

import net.fabricmc.loader.api.FabricLoader;

import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;

public record DeviceFingerprint(String hash, String code, String platformTag) {
    public static DeviceFingerprint create(String salt) {
        String material = String.join("|", collectParts());
        String hash = sha256Hex(salt + "|" + material);
        return new DeviceFingerprint(hash, formatCode(hash), buildPlatformTag());
    }

    private static List<String> collectParts() {
        List<String> parts = new ArrayList<>();
        parts.add(system("os.name"));
        parts.add(system("os.arch"));
        parts.add(system("os.version"));
        parts.add(system("user.name"));
        parts.add(system("user.home"));
        parts.add(system("java.vendor"));
        parts.add(FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().toString());
        parts.add(env("COMPUTERNAME"));
        parts.add(env("PROCESSOR_IDENTIFIER"));
        parts.addAll(macAddresses());
        parts.sort(String::compareTo);
        return parts;
    }

    private static List<String> macAddresses() {
        List<String> addresses = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (network == null || network.isLoopback() || network.isVirtual()) {
                    continue;
                }
                byte[] hardwareAddress = network.getHardwareAddress();
                if (hardwareAddress == null || hardwareAddress.length == 0) {
                    continue;
                }
                addresses.add(HexFormat.of().formatHex(hardwareAddress));
            }
        } catch (Exception ignored) {
        }
        addresses.sort(Comparator.naturalOrder());
        return addresses;
    }

    private static String buildPlatformTag() {
        return system("os.name") + " / " + system("os.arch");
    }

    private static String system(String key) {
        return System.getProperty(key, "").trim();
    }

    private static String env(String key) {
        return System.getenv().getOrDefault(key, "").trim();
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to generate device fingerprint.", exception);
        }
    }

    private static String formatCode(String hash) {
        String shortHash = hash.length() >= 20 ? hash.substring(0, 20).toUpperCase() : hash.toUpperCase();
        return shortHash.replaceAll("(.{4})(?!$)", "$1-");
    }
}
