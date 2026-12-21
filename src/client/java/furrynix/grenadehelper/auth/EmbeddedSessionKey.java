package furrynix.grenadehelper.auth;

import java.util.HexFormat;

/** Loads build-generated public material while keeping development builds keyless. */
final class EmbeddedSessionKey {
    private final byte[] spki;
    private final String fingerprint;
    private final String generatedClassName;

    private EmbeddedSessionKey(byte[] spki, String fingerprint, String generatedClassName) {
        this.spki = spki.clone();
        this.fingerprint = fingerprint;
        this.generatedClassName = generatedClassName;
    }

    static EmbeddedSessionKey load() {
        try {
            byte[] key = ReleaseSessionKey.spki();
            byte[] fingerprint = ReleaseSessionKey.fingerprint();
            String generatedClassName = ReleaseSessionKey.class.getName();
            if (key.length == 0 || fingerprint.length != 32) {
                return new EmbeddedSessionKey(new byte[0], "", generatedClassName);
            }
            return new EmbeddedSessionKey(key, HexFormat.of().formatHex(fingerprint), generatedClassName);
        } catch (Exception | LinkageError ignored) {
            return new EmbeddedSessionKey(new byte[0], "", null);
        }
    }

    byte[] spki() {
        return spki.clone();
    }

    String fingerprint() {
        return fingerprint;
    }

    String generatedClassName() {
        return generatedClassName;
    }

    boolean configured() {
        return spki.length > 0 && !fingerprint.isBlank();
    }
}
