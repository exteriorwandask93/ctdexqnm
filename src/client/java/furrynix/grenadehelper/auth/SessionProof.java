package furrynix.grenadehelper.auth;

/** A proof can only be created by the signed-token verifier. */
public sealed interface SessionProof permits SessionTokenVerifier.VerifiedSessionProof {
    /** The exact compact payload.signature token received from the server. */
    String token();

    /** Stable per-session operation parameter derived from the signed {@code k} claim. */
    int parameter(String domain);
}
