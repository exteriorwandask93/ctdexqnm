package furrynix.grenadehelper.auth;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Verifies compact Ed25519 session tokens without retaining mutable claim data. */
public final class SessionTokenVerifier {
    private static final Pattern HEX_32 = Pattern.compile("[0-9a-f]{32}");
    private static final Pattern HEX_64 = Pattern.compile("[0-9a-f]{64}");
    private static final Set<String> CLAIMS = Set.of("v", "sub", "dev", "nonce", "iat", "exp", "flags", "k");
    private static final long MAX_TTL_SECONDS = 86_400L;
    private static final long CLOCK_SKEW_SECONDS = 120L;

    private SessionTokenVerifier() {
    }

    static Optional<SessionProof> verify(
            String compactToken,
            byte[] publicKeySpki,
            String expectedFingerprint,
            UUID expectedSubject,
            String expectedDeviceHash,
            String expectedNonce,
            long nowEpochSeconds
    ) {
        try {
            if (compactToken == null || publicKeySpki == null || publicKeySpki.length == 0
                    || expectedFingerprint == null || expectedSubject == null
                    || !isHex64(expectedDeviceHash)
                    || (expectedNonce != null && !HEX_32.matcher(expectedNonce).matches())) {
                return Optional.empty();
            }

            String[] segments = compactToken.split("\\.", -1);
            if (segments.length != 2 || segments[0].isEmpty() || segments[1].isEmpty()) {
                return Optional.empty();
            }
            byte[] payload = decodeCanonicalBase64Url(segments[0]);
            byte[] signatureBytes = decodeCanonicalBase64Url(segments[1]);
            if (signatureBytes.length != 64 || !fingerprintMatches(publicKeySpki, expectedFingerprint)) {
                return Optional.empty();
            }

            var publicKey = KeyFactory.getInstance("Ed25519")
                    .generatePublic(new X509EncodedKeySpec(publicKeySpki));
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(publicKey);
            verifier.update(payload);
            if (!verifier.verify(signatureBytes)) {
                return Optional.empty();
            }

            JsonElement element = JsonParser.parseString(new String(payload, StandardCharsets.UTF_8));
            if (!element.isJsonObject()) {
                return Optional.empty();
            }
            JsonObject claims = element.getAsJsonObject();
            if (claims.size() != CLAIMS.size() || !claims.keySet().equals(CLAIMS)) {
                return Optional.empty();
            }

            long version = integer(claims, "v");
            long issuedAt = integer(claims, "iat");
            long expiresAt = integer(claims, "exp");
            long flags = integer(claims, "flags");
            String subject = string(claims, "sub");
            String deviceHash = string(claims, "dev");
            String nonce = string(claims, "nonce");
            String runtimeSeed = string(claims, "k");

            if (version != 1 || flags != 1 || !expectedSubject.toString().equals(subject)
                    || !expectedDeviceHash.equals(deviceHash)
                    || (expectedNonce != null && !expectedNonce.equals(nonce))
                    || !HEX_32.matcher(nonce).matches() || !HEX_32.matcher(runtimeSeed).matches()
                    || expiresAt <= issuedAt || expiresAt - issuedAt > MAX_TTL_SECONDS
                    || issuedAt > nowEpochSeconds + CLOCK_SKEW_SECONDS || nowEpochSeconds >= expiresAt) {
                return Optional.empty();
            }

            return Optional.of(new VerifiedSessionProof(compactToken, expectedSubject, deviceHash, expiresAt, HexFormat.of().parseHex(runtimeSeed)));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    static String fingerprint(byte[] spki) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(spki));
        } catch (Exception ignored) {
            return "";
        }
    }

    private static boolean fingerprintMatches(byte[] spki, String expected) {
        if (!HEX_64.matcher(expected).matches()) {
            return false;
        }
        return MessageDigest.isEqual(
                fingerprint(spki).getBytes(StandardCharsets.US_ASCII),
                expected.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] decodeCanonicalBase64Url(String value) {
        if (value.indexOf('=') >= 0) {
            throw new IllegalArgumentException("Non-canonical base64url");
        }
        byte[] decoded = Base64.getUrlDecoder().decode(value);
        if (!Base64.getUrlEncoder().withoutPadding().encodeToString(decoded).equals(value)) {
            throw new IllegalArgumentException("Non-canonical base64url");
        }
        return decoded;
    }

    private static long integer(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Invalid integer claim");
        }
        String text = value.getAsString();
        if (!text.matches("0|[1-9][0-9]*")) {
            throw new IllegalArgumentException("Invalid integer claim");
        }
        return Long.parseLong(text);
    }

    private static String string(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Invalid string claim");
        }
        return value.getAsString();
    }

    private static boolean isHex64(String value) {
        return value != null && HEX_64.matcher(value).matches();
    }

    static boolean matches(SessionProof proof, UUID subject, String device, long nowEpochSeconds) {
        return proof instanceof VerifiedSessionProof verified && verified.subject.equals(subject)
                && verified.device.equals(device) && nowEpochSeconds < verified.expiresAt;
    }

    public static final class VerifiedSessionProof implements SessionProof {
        private final String token;
        private final UUID subject;
        private final String device;
        private final long expiresAt;
        private final byte[] runtimeSeed;
        private final ConcurrentHashMap<String, Integer> parameters = new ConcurrentHashMap<>();

        private VerifiedSessionProof(String token, UUID subject, String device, long expiresAt, byte[] runtimeSeed) {
            this.token = token;
            this.subject = subject;
            this.device = device;
            this.expiresAt = expiresAt;
            this.runtimeSeed = runtimeSeed.clone();
        }

        @Override
        public String token() {
            return token;
        }

        @Override
        public int parameter(String domain) {
            if (domain == null || domain.isBlank() || domain.length() > 128) {
                throw new IllegalArgumentException("Invalid operation domain");
            }
            return parameters.computeIfAbsent(domain, this::deriveParameter);
        }

        private int deriveParameter(String domain) {
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                digest.update(runtimeSeed);
                digest.update((byte) 0);
                byte[] result = digest.digest(domain.getBytes(StandardCharsets.UTF_8));
                return ByteBuffer.wrap(result).getInt();
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        }
    }
}
