package furrynix.grenadehelper.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmbeddedSessionKeyTest {
    @Test
    void generatedKeyMaterialHasExpectedShape() {
        EmbeddedSessionKey key = EmbeddedSessionKey.load();

        assertNotNull(key.generatedClassName());
        if (key.configured()) {
            assertTrue(key.spki().length > 0);
            assertEquals(64, key.fingerprint().length());
        } else {
            assertEquals(0, key.spki().length);
            assertEquals("", key.fingerprint());
        }
    }
}
