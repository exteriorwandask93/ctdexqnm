package furrynix.grenadehelper.auth;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Server-announced release state. {@code downloadUrl} is a short-lived signed Storage URL that the server only
 * sends to allowlisted devices; it is opened in the system browser, never downloaded by the mod.
 */
public record UpdateInfo(
        String currentVersion,
        String latestVersion,
        String minSupportedVersion,
        boolean updateAvailable,
        boolean updateRequired,
        String downloadUrl,
        String changelog,
        long receivedAtNanos
) {
    /** Signed URLs live 10 minutes on the server; leave a margin before asking for a new one. */
    static final long DOWNLOAD_FRESH_NANOS = 8L * 60L * 1_000_000_000L;
    private static final Pattern VERSION = Pattern.compile("^v?(\\d{1,9}\\.\\d{1,9}\\.\\d{1,9})$");
    private static final int MAX_CHANGELOG = 500;
    private static final int MAX_URL = 4096;

    /** Returns null when the response announces no update. */
    static UpdateInfo from(String currentVersion, AccessProtocol.VerifyResponse response, long nowNanos) {
        if (response == null) {
            return null;
        }
        boolean required = response.updateRequired();
        boolean available = required || Boolean.TRUE.equals(response.update_available);
        if (!available) {
            return null;
        }
        return new UpdateInfo(currentVersion, version(response.latest_version), version(response.min_supported_version),
                true, required, safeDownloadUrl(response.download_url), changelog(response.changelog), nowNanos);
    }

    public boolean hasDownload() {
        return downloadUrl != null;
    }

    public boolean downloadFresh(long nowNanos) {
        return hasDownload() && nowNanos - receivedAtNanos < DOWNLOAD_FRESH_NANOS;
    }

    /** Version to advertise: the latest release, else the minimum supported one. */
    public String targetVersion() {
        return latestVersion != null ? latestVersion : minSupportedVersion;
    }

    static String version(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher matcher = VERSION.matcher(raw.trim());
        return matcher.matches() ? matcher.group(1) : null;
    }

    /** Only absolute https URLs are ever handed to the OS opener. */
    static String safeDownloadUrl(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_URL) {
            return null;
        }
        try {
            URI uri = new URI(raw.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getHost().isBlank()
                    || uri.getRawUserInfo() != null) {
                return null;
            }
            return uri.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    static String changelog(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.replaceAll("§.?", "").replaceAll("\\p{Cntrl}+", " ").replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > MAX_CHANGELOG ? cleaned.substring(0, MAX_CHANGELOG) : cleaned;
    }
}
