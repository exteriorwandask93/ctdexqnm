package furrynix.grenadehelper.hud;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class TikTokPlacement {
    private TikTokPlacement() {}

    static void repair(Path profile, TikTokLayout.Bounds bounds) {
        Path parent = profile.resolve("Default");
        Path file = parent.resolve("Preferences");
        if (!Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (!(root.get("browser") instanceof JsonObject browser)
                    || !(browser.get("window_placement") instanceof JsonObject placement)) return;
            boolean changed = false;
            for (String flag : new String[]{"minimized", "maximized"}) {
                if (placement.has(flag) && placement.get(flag).getAsBoolean()) {
                    placement.addProperty(flag, false);
                    changed = true;
                }
            }
            if (placement.has("left") && placement.has("right") && placement.has("top") && placement.has("bottom")
                    && (placement.get("right").getAsLong() - placement.get("left").getAsLong() < TikTokLayout.MIN_WIDTH
                    || placement.get("bottom").getAsLong() - placement.get("top").getAsLong() < TikTokLayout.MIN_HEIGHT)) {
                placement.addProperty("left", bounds.x());
                placement.addProperty("top", bounds.y());
                placement.addProperty("right", bounds.right());
                placement.addProperty("bottom", bounds.bottom());
                changed = true;
            }
            if (!changed) return;
            Path temp = Files.createTempFile(parent, "placement-", ".tmp");
            try {
                Files.writeString(temp, new GsonBuilder().serializeNulls().disableHtmlEscaping().create().toJson(root));
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | RuntimeException ignored) {
            // Keep unreadable or locked preferences intact. The window helper also repairs live bounds.
        }
    }
}
