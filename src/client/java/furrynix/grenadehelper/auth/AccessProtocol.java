package furrynix.grenadehelper.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

import java.util.regex.Pattern;

/**
 * Gson wire types for {@code verify-access}. Every field carries {@link SerializedName}, which the release
 * ProGuard rules keep, so JSON names survive obfuscation.
 */
final class AccessProtocol {
    static final Gson GSON = new GsonBuilder().create();
    /** {@code action} value that submits an in-mod access request instead of a normal check (0.1.5+ servers). */
    static final String ACTION_REQUEST_ACCESS = "request_access";
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");

    private AccessProtocol() {
    }

    static String toJson(VerifyRequest request) {
        return GSON.toJson(request);
    }

    /** Printable single-line nickname of at most 32 characters, or null when the server sent none. */
    static String cleanNickname(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) {
            return null;
        }
        int end = clean.offsetByCodePoints(0, Math.min(32, clean.codePointCount(0, clean.length())));
        return clean.substring(0, end);
    }

    /** Same rule the server enforces; anything else falls back to sending the IDs by hand. */
    static boolean isValidUsername(String value) {
        return value != null && USERNAME.matcher(value).matches();
    }

    /** What a denied access check says about this device; older servers send no status and read as plain denied. */
    static AccessState deniedState(VerifyResponse response) {
        String status = response == null ? null : response.access_status;
        if ("pending".equals(status)) {
            return AccessState.PENDING;
        }
        if ("revoked".equals(status) || "expired".equals(status)) {
            return AccessState.REVOKED;
        }
        return AccessState.DENIED;
    }

    /** Result of submitting an access request, as far as the client has to tell the cases apart. */
    enum RequestOutcome { PENDING, ACTIVE, REVOKED, RATE_LIMITED, UNAVAILABLE, UPDATE_REQUIRED, NETWORK_ERROR }

    /**
     * Maps a {@code request_access} reply. A reply without {@code request_status} comes from a server that predates
     * access requests; it is reported as unavailable so the player falls back to Copy ID.
     */
    static RequestOutcome requestOutcome(int httpStatus, VerifyResponse response) {
        if (response != null && response.updateRequired()) {
            return RequestOutcome.UPDATE_REQUIRED;
        }
        String status = response == null ? null : response.request_status;
        if (status == null) {
            if (httpStatus == 429) {
                return RequestOutcome.RATE_LIMITED;
            }
            if (response != null && Boolean.TRUE.equals(response.allowed)) {
                return RequestOutcome.ACTIVE;
            }
            boolean answered = response != null && httpStatus >= 200 && httpStatus < 500 && httpStatus != 408;
            return answered ? RequestOutcome.UNAVAILABLE : RequestOutcome.NETWORK_ERROR;
        }
        return switch (status) {
            case "pending" -> RequestOutcome.PENDING;
            case "active" -> RequestOutcome.ACTIVE;
            case "revoked", "expired" -> RequestOutcome.REVOKED;
            case "rate_limited" -> RequestOutcome.RATE_LIMITED;
            case "error" -> RequestOutcome.NETWORK_ERROR;
            default -> RequestOutcome.UNAVAILABLE;
        };
    }

    static VerifyResponse parse(String body) {
        try {
            return body == null || body.isBlank() ? null : GSON.fromJson(body, VerifyResponse.class);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    static final class VerifyRequest {
        @SerializedName("uuid")
        String uuid;
        @SerializedName("nonce")
        String nonce;
        @SerializedName("device_hash")
        String device_hash;
        @SerializedName("device_code")
        String device_code;
        @SerializedName("mod_version")
        String mod_version;
        @SerializedName("client_version")
        String client_version;
        @SerializedName("platform")
        String platform;
        /** Null for a normal access check, so older servers see an unchanged body. */
        @SerializedName("action")
        String action;
        /** Minecraft username shown to the operator next to an access request; sent only with that action. */
        @SerializedName("username")
        String username;
    }

    static final class VerifyResponse {
        @SerializedName("allowed")
        Boolean allowed;
        @SerializedName("message")
        String message;
        @SerializedName("token")
        String token;
        @SerializedName("error")
        String error;
        @SerializedName("latest_version")
        String latest_version;
        @SerializedName("min_supported_version")
        String min_supported_version;
        @SerializedName("update_available")
        Boolean update_available;
        @SerializedName("update_required")
        Boolean update_required;
        @SerializedName("download_url")
        String download_url;
        @SerializedName("changelog")
        String changelog;
        /** Admin-assigned nickname for this allowlist entry (0.1.4+ servers); absent on older deployments. */
        @SerializedName("nickname")
        String nickname;
        /** State of this device on a denied check (0.1.5+ servers): pending, revoked, expired or none. */
        @SerializedName("access_status")
        String access_status;
        /** Outcome of a {@code request_access} call (0.1.5+ servers). */
        @SerializedName("request_status")
        String request_status;
        @SerializedName("retry_after_secs")
        Integer retry_after_secs;

        boolean updateRequired() {
            return Boolean.TRUE.equals(update_required);
        }
    }
}
