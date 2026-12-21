package furrynix.grenadehelper.auth;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;

record SessionCache(String token, long lastSeenEpochSeconds) {
    private static final Set<String> FIELDS = Set.of("token", "lastSeenEpochSeconds");

    SessionCache {
        if (token == null || token.isBlank() || lastSeenEpochSeconds < 0) {
            throw new IllegalArgumentException("Invalid signed session cache");
        }
    }

    static SessionCache read(Path path) {
        try {
            if (!Files.isRegularFile(path)) {
                return null;
            }
            JsonElement element = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!element.isJsonObject()) {
                return null;
            }
            JsonObject object = element.getAsJsonObject();
            if (!object.keySet().equals(FIELDS) || object.get("token").isJsonNull()
                    || !object.get("token").isJsonPrimitive()
                    || !object.get("token").getAsJsonPrimitive().isString()
                    || !object.get("lastSeenEpochSeconds").isJsonPrimitive()
                    || !object.get("lastSeenEpochSeconds").getAsJsonPrimitive().isNumber()) {
                return null;
            }
            String time = object.get("lastSeenEpochSeconds").getAsString();
            if (!time.matches("0|[1-9][0-9]*")) {
                return null;
            }
            return new SessionCache(object.get("token").getAsString(), Long.parseLong(time));
        } catch (Exception ignored) {
            return null;
        }
    }

    void writeAtomically(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        String json = "{\"token\":" + quote(token) + ",\"lastSeenEpochSeconds\":" + lastSeenEpochSeconds + "}";
        try {
            Files.writeString(temporary, json, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (UnsupportedOperationException | java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String quote(String value) {
        return new com.google.gson.Gson().toJson(value);
    }
}
