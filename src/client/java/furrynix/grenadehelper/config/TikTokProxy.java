package furrynix.grenadehelper.config;

import com.google.common.net.InetAddresses;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class TikTokProxy {
    public static final int MAX_LENGTH = 268; // socks5:// + 253-character host + :65535
    private static final Pattern ENDPOINT = Pattern.compile(
            "(?:(socks[45]|https?)://)?(\\[[a-f0-9:.]+]|[a-z0-9.-]+):([0-9]{1,5})", Pattern.CASE_INSENSITIVE);
    private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");
    private static final Pattern NUMERIC = Pattern.compile("[0-9.]+");

    private TikTokProxy() {}

    /** Empty string selects direct access; an empty Optional rejects the edit. Never resolve a host via DNS. */
    public static Optional<String> normalize(String value) {
        if (value == null || value.isEmpty() || value.chars().allMatch(c -> c == ' ')) return Optional.of("");
        if (value.length() > MAX_LENGTH) return Optional.empty();
        var match = ENDPOINT.matcher(value);
        if (!match.matches()) return Optional.empty();
        String host = match.group(2).toLowerCase(Locale.ROOT);
        int port = Integer.parseInt(match.group(3));
        if (port < 1 || port > 65535 || !validHost(host)) return Optional.empty();
        String scheme = match.group(1);
        return Optional.of((scheme == null ? "" : scheme.toLowerCase(Locale.ROOT) + "://") + host + ":" + port);
    }

    private static boolean validHost(String host) {
        if (host.startsWith("[")) {
            return host.contains(":") && InetAddresses.isInetAddress(host.substring(1, host.length() - 1));
        }
        if (host.length() > 253) return false;
        if (NUMERIC.matcher(host).matches()) return InetAddresses.isInetAddress(host);
        for (String label : host.split("\\.", -1)) {
            if (!LABEL.matcher(label).matches()) return false;
        }
        return true;
    }
}
