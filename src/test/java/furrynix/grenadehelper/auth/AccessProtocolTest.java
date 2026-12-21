package furrynix.grenadehelper.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccessProtocolTest {
    @Test
    void requestSerializesClientVersionNextToLegacyModVersion() {
        AccessProtocol.VerifyRequest request = new AccessProtocol.VerifyRequest();
        request.uuid = java.util.UUID.nameUUIDFromBytes(new byte[]{1}).toString();
        request.nonce = "ab".repeat(16);
        request.device_hash = "0f".repeat(32);
        request.mod_version = "0.1.1";
        request.client_version = "0.1.1";

        JsonObject json = JsonParser.parseString(AccessProtocol.toJson(request)).getAsJsonObject();

        assertEquals("0.1.1", json.get("client_version").getAsString());
        assertEquals("0.1.1", json.get("mod_version").getAsString());
        assertEquals(request.uuid, json.get("uuid").getAsString());
        assertEquals(request.device_hash, json.get("device_hash").getAsString());
    }

    @Test
    void normalCheckOmitsRequestFieldsAndRequestCarriesThem() {
        AccessProtocol.VerifyRequest check = new AccessProtocol.VerifyRequest();
        check.uuid = java.util.UUID.nameUUIDFromBytes(new byte[]{1}).toString();
        check.nonce = "ab".repeat(16);
        check.device_hash = "0f".repeat(32);
        JsonObject plain = JsonParser.parseString(AccessProtocol.toJson(check)).getAsJsonObject();
        assertFalse(plain.has("action"), "older servers must see an unchanged body");
        assertFalse(plain.has("username"));

        check.action = AccessProtocol.ACTION_REQUEST_ACCESS;
        check.username = "Steve_1";
        JsonObject request = JsonParser.parseString(AccessProtocol.toJson(check)).getAsJsonObject();
        assertEquals("request_access", request.get("action").getAsString());
        assertEquals("Steve_1", request.get("username").getAsString());
        assertEquals(check.device_hash, request.get("device_hash").getAsString());
    }

    @Test
    void usernamesMatchTheServerRule() {
        assertTrue(AccessProtocol.isValidUsername("Steve_1"));
        assertTrue(AccessProtocol.isValidUsername("a"));
        assertTrue(AccessProtocol.isValidUsername("A".repeat(16)));
        assertFalse(AccessProtocol.isValidUsername("A".repeat(17)));
        assertFalse(AccessProtocol.isValidUsername(""));
        assertFalse(AccessProtocol.isValidUsername("bad name"));
        assertFalse(AccessProtocol.isValidUsername("Стив"));
        assertFalse(AccessProtocol.isValidUsername(null));
    }

    @Test
    void deniedChecksReportPendingAndRevokedDevices() {
        assertEquals(AccessState.PENDING, AccessProtocol.deniedState(AccessProtocol.parse(
                "{\"allowed\":false,\"access_status\":\"pending\",\"message\":\"Your access request is pending approval.\"}")));
        assertEquals(AccessState.REVOKED, AccessProtocol.deniedState(AccessProtocol.parse(
                "{\"allowed\":false,\"access_status\":\"revoked\"}")));
        assertEquals(AccessState.REVOKED, AccessProtocol.deniedState(AccessProtocol.parse(
                "{\"allowed\":false,\"access_status\":\"expired\"}")));
        assertEquals(AccessState.DENIED, AccessProtocol.deniedState(AccessProtocol.parse(
                "{\"allowed\":false,\"access_status\":\"none\"}")));
        // Servers before 0.1.5 send no status at all.
        assertEquals(AccessState.DENIED, AccessProtocol.deniedState(AccessProtocol.parse(
                "{\"allowed\":false,\"message\":\"This device is not on the Furrynix Client allowlist.\"}")));
        assertEquals(AccessState.DENIED, AccessProtocol.deniedState(null));
    }

    @Test
    void requestRepliesMapToDistinctOutcomes() {
        assertEquals(AccessProtocol.RequestOutcome.PENDING, outcome(200, "{\"allowed\":false,\"request_status\":\"pending\"}"));
        assertEquals(AccessProtocol.RequestOutcome.ACTIVE, outcome(200, "{\"allowed\":false,\"request_status\":\"active\"}"));
        assertEquals(AccessProtocol.RequestOutcome.REVOKED, outcome(403, "{\"allowed\":false,\"request_status\":\"revoked\"}"));
        assertEquals(AccessProtocol.RequestOutcome.REVOKED, outcome(403, "{\"allowed\":false,\"request_status\":\"expired\"}"));
        assertEquals(AccessProtocol.RequestOutcome.RATE_LIMITED,
                outcome(429, "{\"allowed\":false,\"request_status\":\"rate_limited\",\"retry_after_secs\":3600}"));
        assertEquals(AccessProtocol.RequestOutcome.UNAVAILABLE, outcome(403, "{\"allowed\":false,\"request_status\":\"unavailable\"}"));
        assertEquals(AccessProtocol.RequestOutcome.UNAVAILABLE,
                outcome(400, "{\"allowed\":false,\"request_status\":\"invalid_username\"}"));
        assertEquals(AccessProtocol.RequestOutcome.NETWORK_ERROR, outcome(503, "{\"allowed\":false,\"request_status\":\"error\"}"));
        assertEquals(AccessProtocol.RequestOutcome.UPDATE_REQUIRED,
                outcome(403, "{\"allowed\":false,\"error\":\"update_required\",\"update_required\":true}"));
        assertEquals(3600, AccessProtocol.parse("{\"request_status\":\"rate_limited\",\"retry_after_secs\":3600}").retry_after_secs);
    }

    @Test
    void requestsToOlderOrBrokenServersNeverLookSuccessful() {
        // A pre-0.1.5 server ignores the action and answers like a normal denied check.
        assertEquals(AccessProtocol.RequestOutcome.UNAVAILABLE,
                outcome(403, "{\"allowed\":false,\"message\":\"This device is not on the Furrynix Client allowlist.\"}"));
        assertEquals(AccessProtocol.RequestOutcome.RATE_LIMITED, outcome(429, null));
        assertEquals(AccessProtocol.RequestOutcome.NETWORK_ERROR, outcome(500, "{\"allowed\":false,\"message\":\"Access lookup failed.\"}"));
        assertEquals(AccessProtocol.RequestOutcome.NETWORK_ERROR, outcome(502, "<html>Bad gateway</html>"));
        assertEquals(AccessProtocol.RequestOutcome.NETWORK_ERROR, outcome(200, ""));
        assertEquals(AccessProtocol.RequestOutcome.NETWORK_ERROR, outcome(408, "{\"allowed\":false}"));
        assertEquals(AccessProtocol.RequestOutcome.UNAVAILABLE, outcome(200, "{\"allowed\":false}"));
    }

    private static AccessProtocol.RequestOutcome outcome(int status, String body) {
        return AccessProtocol.requestOutcome(status, AccessProtocol.parse(body));
    }

    @Test
    void grantedResponseWithSoftUpdateParses() {
        AccessProtocol.VerifyResponse response = AccessProtocol.parse("""
                {"allowed":true,"token":"a.b","message":"Access granted.","checked_at":"2026-12-09T00:00:00Z",
                 "refresh_after_secs":900,"latest_version":"0.1.2","min_supported_version":"0.1.1",
                 "update_available":true,"update_required":false,"changelog":"Faster sync.",
                 "download_url":"https://ref.supabase.co/storage/v1/object/sign/mod-releases/x.jar?token=t"}
                """);

        assertNotNull(response);
        assertTrue(response.allowed);
        assertEquals("a.b", response.token);
        assertFalse(response.updateRequired());
        assertEquals("0.1.2", response.latest_version);
        assertEquals("0.1.1", response.min_supported_version);
        assertTrue(response.update_available);
        assertEquals("Faster sync.", response.changelog);
        assertTrue(response.download_url.startsWith("https://"));
    }

    @Test
    void nicknameIsOptionalAndCleaned() {
        AccessProtocol.VerifyResponse named = AccessProtocol.parse(
                "{\"allowed\":true,\"token\":\"a.b\",\"nickname\":\"furrynix\"}");
        assertEquals("furrynix", AccessProtocol.cleanNickname(named.nickname));

        AccessProtocol.VerifyResponse legacy = AccessProtocol.parse("{\"allowed\":true,\"token\":\"a.b\"}");
        assertNull(legacy.nickname);
        assertNull(AccessProtocol.cleanNickname(legacy.nickname));

        assertNull(AccessProtocol.cleanNickname("  \n "));
        assertEquals("fur ry", AccessProtocol.cleanNickname("  fur\n\try  "));
        assertEquals(32, AccessProtocol.cleanNickname("x".repeat(80)).length());
    }

    @Test
    void responseWithoutUpdateFieldsStaysCompatible() {
        AccessProtocol.VerifyResponse response = AccessProtocol.parse(
                "{\"allowed\":true,\"token\":\"a.b\",\"message\":\"Access granted.\"}");

        assertNotNull(response);
        assertFalse(response.updateRequired());
        assertNull(response.update_available);
        assertNull(response.download_url);
    }

    @Test
    void updateRequiredRejectionParses() {
        AccessProtocol.VerifyResponse response = AccessProtocol.parse("""
                {"allowed":false,"error":"update_required","message":"This Furrynix Client version is no longer supported.",
                 "latest_version":"0.1.1","min_supported_version":"0.1.1","update_available":true,"update_required":true}
                """);

        assertNotNull(response);
        assertFalse(response.allowed);
        assertTrue(response.updateRequired());
        assertEquals("update_required", response.error);
    }

    @Test
    void malformedBodiesAreIgnored() {
        assertNull(AccessProtocol.parse(null));
        assertNull(AccessProtocol.parse(" "));
        assertNull(AccessProtocol.parse("{not json"));
    }

    /** Release obfuscation keeps @SerializedName fields; an unannotated field would be renamed on the wire. */
    @Test
    void everyWireFieldIsAnnotated() {
        for (Class<?> type : new Class<?>[]{AccessProtocol.VerifyRequest.class, AccessProtocol.VerifyResponse.class}) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                    continue;
                }
                assertNotNull(field.getAnnotation(SerializedName.class), type.getSimpleName() + "." + field.getName());
            }
        }
    }
}
