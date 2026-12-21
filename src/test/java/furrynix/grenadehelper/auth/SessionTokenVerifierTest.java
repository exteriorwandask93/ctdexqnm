package furrynix.grenadehelper.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionTokenVerifierTest {
    private static final UUID SUBJECT = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
    private static final String DEVICE = "0123456789abcdef".repeat(4);
    private static final String NONCE = "abcdef0123456789".repeat(2);
    private static final long NOW = 1_800_000_000L;

    private KeyPair keyPair;
    private String fingerprint;

    @BeforeEach
    void createSigningKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
        keyPair = generator.generateKeyPair();
        fingerprint = SessionTokenVerifier.fingerprint(keyPair.getPublic().getEncoded());
    }

    @Test
    void acceptsValidTokenAndPreservesCompactToken() throws Exception {
        String token = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1);
        SessionProof proof = verify(token, SUBJECT, DEVICE, NONCE, NOW).orElseThrow();

        assertEquals(token, proof.token());
        assertEquals(proof.parameter("hud.music"), proof.parameter("hud.music"));
        assertNotEquals(proof.parameter("hud.music"), proof.parameter("hud.overlay"));
        assertTrue(SessionTokenVerifier.matches(proof, SUBJECT, DEVICE, NOW));
        assertFalse(SessionTokenVerifier.matches(proof, SUBJECT, DEVICE, NOW + 3600));
        assertFalse(SessionTokenVerifier.matches(proof, SUBJECT, "0".repeat(64), NOW));
    }

    @Test
    void rejectsChangedPayloadWithOriginalSignature() throws Exception {
        String[] parts = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1).split("\\.");
        JsonObject claims = JsonParser.parseString(new String(Base64.getUrlDecoder().decode(parts[0]),
                StandardCharsets.UTF_8)).getAsJsonObject();
        claims.addProperty("flags", 0);
        String changed = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(claims.toString().getBytes(StandardCharsets.UTF_8)) + "." + parts[1];
        assertRejected(changed, SUBJECT, DEVICE, NONCE, NOW);
    }

    @Test
    void rejectsChangedSignature() throws Exception {
        String[] parts = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1).split("\\.");
        char replacement = parts[1].charAt(parts[1].length() - 1) == 'A' ? 'B' : 'A';
        String changed = parts[0] + "." + parts[1].substring(0, parts[1].length() - 1) + replacement;
        assertRejected(changed, SUBJECT, DEVICE, NONCE, NOW);
    }

    @Test
    void rejectsWrongNonceSubjectAndDeviceBinding() throws Exception {
        String token = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1);
        assertRejected(token, SUBJECT, DEVICE, "0000000000000000".repeat(2), NOW);
        assertRejected(token, UUID.randomUUID(), DEVICE, NONCE, NOW);
        assertRejected(token, SUBJECT, "f".repeat(64), NONCE, NOW);
    }

    @Test
    void rejectsExpiredAndOverlongSessions() throws Exception {
        assertRejected(token(SUBJECT, DEVICE, NONCE, NOW - 100, NOW, 1), SUBJECT, DEVICE, NONCE, NOW);
        assertRejected(token(SUBJECT, DEVICE, NONCE, NOW - 100, NOW + 86_401, 1), SUBJECT, DEVICE, NONCE, NOW);
    }

    @Test
    void rejectsWrongVersionFlagsAndFingerprint() throws Exception {
        assertRejected(token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 2), SUBJECT, DEVICE, NONCE, NOW);
        String valid = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1);
        assertTrue(SessionTokenVerifier.verify(valid, keyPair.getPublic().getEncoded(), "0".repeat(64),
                SUBJECT, DEVICE, NONCE, NOW).isEmpty());
    }

    @Test
    void rejectsIssuanceTooFarInTheFuture() throws Exception {
        String token = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1);
        assertTrue(SessionTokenVerifier.verify(token, keyPair.getPublic().getEncoded(), fingerprint,
                SUBJECT, DEVICE, NONCE, NOW - 131).isEmpty());
    }

    @Test
    void cacheRoundTripRetainsExactSignedToken() throws Exception {
        String token = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1);
        Path path = Files.createTempDirectory("fc-session-cache").resolve("access-cache.json");
        new SessionCache(token, NOW).writeAtomically(path);

        SessionCache cached = SessionCache.read(path);
        assertEquals(token, cached.token());
        assertTrue(verify(cached.token(), SUBJECT, DEVICE, null, NOW).isPresent());
    }

    @Test
    void cacheExpiryEditInvalidatesSignature() throws Exception {
        assertTamperedCacheClaim("exp", NOW + 3601);
    }

    @Test
    void cacheFlagsEditInvalidatesSignature() throws Exception {
        assertTamperedCacheClaim("flags", 0);
    }

    private void assertTamperedCacheClaim(String name, long value) throws Exception {
        String original = token(SUBJECT, DEVICE, NONCE, NOW - 10, NOW + 3600, 1);
        Path path = Files.createTempDirectory("fc-session-cache-tamper").resolve("access-cache.json");
        new SessionCache(original, NOW).writeAtomically(path);
        String[] parts = original.split("\\.");
        JsonObject claims = JsonParser.parseString(new String(Base64.getUrlDecoder().decode(parts[0]),
                StandardCharsets.UTF_8)).getAsJsonObject();
        claims.addProperty(name, value);
        String editedToken = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(claims.toString().getBytes(StandardCharsets.UTF_8)) + "." + parts[1];
        new SessionCache(editedToken, NOW).writeAtomically(path);

        SessionCache edited = SessionCache.read(path);
        assertFalse(verify(edited.token(), SUBJECT, DEVICE, null, NOW).isPresent());
    }

    private Optional<SessionProof> verify(String token, UUID subject, String device, String nonce, long now) {
        return SessionTokenVerifier.verify(token, keyPair.getPublic().getEncoded(), fingerprint,
                subject, device, nonce, now);
    }

    private void assertRejected(String token, UUID subject, String device, String nonce, long now) {
        assertFalse(verify(token, subject, device, nonce, now).isPresent());
    }

    private String token(UUID subject, String device, String nonce, long issuedAt, long expiresAt, int flags)
            throws Exception {
        JsonObject claims = new JsonObject();
        claims.addProperty("v", 1);
        claims.addProperty("sub", subject.toString());
        claims.addProperty("dev", device);
        claims.addProperty("nonce", nonce);
        claims.addProperty("iat", issuedAt);
        claims.addProperty("exp", expiresAt);
        claims.addProperty("flags", flags);
        claims.addProperty("k", "89abcdef01234567".repeat(2));
        byte[] payload = claims.toString().getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(payload);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload) + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());
    }
}
