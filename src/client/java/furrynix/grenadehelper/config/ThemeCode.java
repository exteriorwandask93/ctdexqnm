package furrynix.grenadehelper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Shareable menu theme codes: {@code FCT1.<base64url(deflate(json))>.<CRC32>}. Only the appearance subset travels
 * (accent, {@link UiSettings.Style}, {@link UiSettings.Glass}); density, font, motion, and HUD settings stay
 * personal. Decoding is strict on framing and checksum, lenient on content: unknown keys are ignored and every value
 * is clamped by {@link UiSettings#normalize()}.
 */
public final class ThemeCode {
    public static final String PREFIX = "FCT1";
    public static final int MAX_CODE_LENGTH = 4096;
    private static final int MAX_JSON_BYTES = 16 * 1024;
    private static final int VERSION = 1;
    private static final Pattern FORMAT = Pattern.compile("^" + PREFIX + "\\.([A-Za-z0-9_-]{8,})\\.([0-9A-Fa-f]{8})$");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private ThemeCode() {
    }

    /** Failure reasons map to {@code fc.ui.theme_code.error.<name lowercase>} translations. */
    public enum Error { EMPTY, FORMAT, CHECKSUM, PAYLOAD, VERSION }

    public static final class InvalidCodeException extends Exception {
        private final Error error;

        InvalidCodeException(Error error) {
            super(error.name());
            this.error = error;
        }

        public Error error() {
            return error;
        }
    }

    /** Serialised payload; lives in the config package so release ProGuard keeps the Gson field names. */
    static final class Payload {
        int v = VERSION;
        String accent;
        UiSettings.Style style;
        UiSettings.Glass glass;
    }

    public static String encode(UiSettings settings) {
        UiSettings source = ThemePresets.appearanceCopy(settings);
        Payload payload = new Payload();
        payload.accent = source.theme.accent;
        payload.style = source.style;
        payload.glass = source.glass;
        byte[] json = GSON.toJson(payload).getBytes(StandardCharsets.UTF_8);
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        deflater.setInput(json);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[512];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        String body = Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
        return PREFIX + "." + body + "." + checksum(body);
    }

    /** Parses and validates a code into a normalised settings object carrying only the shared appearance fields. */
    public static UiSettings decode(String code) throws InvalidCodeException {
        if (code == null || code.isBlank()) {
            throw new InvalidCodeException(Error.EMPTY);
        }
        String trimmed = code.replaceAll("\\s+", "");
        if (trimmed.length() > MAX_CODE_LENGTH) {
            throw new InvalidCodeException(Error.FORMAT);
        }
        if (trimmed.startsWith("GHT")) {
            trimmed = "FCT" + trimmed.substring(3);
        }
        Matcher matcher = FORMAT.matcher(trimmed);
        if (!matcher.matches()) {
            throw new InvalidCodeException(trimmed.startsWith(PREFIX) || !trimmed.startsWith("FCT") ? Error.FORMAT : Error.VERSION);
        }
        String body = matcher.group(1);
        if (!checksum(body).equals(matcher.group(2).toUpperCase(Locale.ROOT))) {
            throw new InvalidCodeException(Error.CHECKSUM);
        }
        JsonObject root;
        try {
            byte[] compressed = Base64.getUrlDecoder().decode(body);
            JsonElement element = JsonParser.parseString(new String(inflate(compressed), StandardCharsets.UTF_8));
            if (!element.isJsonObject()) {
                throw new InvalidCodeException(Error.PAYLOAD);
            }
            root = element.getAsJsonObject();
        } catch (InvalidCodeException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InvalidCodeException(Error.PAYLOAD);
        }
        if (!root.has("v") || !root.get("v").isJsonPrimitive() || root.get("v").getAsInt() != VERSION) {
            throw new InvalidCodeException(Error.VERSION);
        }
        Payload payload;
        try {
            payload = GSON.fromJson(root, Payload.class);
        } catch (Exception exception) {
            throw new InvalidCodeException(Error.PAYLOAD);
        }
        if (payload == null || !UiSettings.isValidHex(payload.accent)) {
            throw new InvalidCodeException(Error.PAYLOAD);
        }
        JsonElement style = root.get("style");
        if (payload.style != null && !(style != null && style.isJsonObject() && style.getAsJsonObject().has("monochrome"))) {
            // Codes made before 0.1.7 always carry their own accent.
            payload.style.monochrome = false;
        }
        UiSettings decoded = new UiSettings();
        decoded.theme.accent = payload.accent;
        decoded.style = payload.style;
        decoded.glass = payload.glass;
        return decoded.normalize();
    }

    /** Copies a decoded theme onto the player's settings, leaving personal preferences untouched. */
    public static void apply(UiSettings decoded, UiSettings target) {
        ThemePresets.copyAppearance(decoded, target);
    }

    private static byte[] inflate(byte[] compressed) throws DataFormatException, InvalidCodeException {
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(compressed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            while (!inflater.finished()) {
                int read = inflater.inflate(buffer);
                if (read == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    throw new InvalidCodeException(Error.PAYLOAD);
                }
                out.write(buffer, 0, read);
                if (out.size() > MAX_JSON_BYTES) {
                    throw new InvalidCodeException(Error.PAYLOAD);
                }
            }
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }

    private static String checksum(String body) {
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.US_ASCII));
        return String.format(Locale.ROOT, "%08X", crc.getValue());
    }
}
