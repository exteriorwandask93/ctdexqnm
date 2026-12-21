package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.ClientData;
import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.UiRuntime;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class SkyImages {
    private static final int LIMIT = 4096;
    private static List<String> names = List.of();
    private static String requested = "";
    private static CompletableFuture<BufferedImage> loading;
    private static NativeImageBackedTexture texture;
    private static boolean failed;

    private SkyImages() {}

    public static Path folder() {
        return ClientData.directory().resolve("skyboxes");
    }

    public static List<String> names() {
        return names;
    }

    public static boolean failed() {
        return failed;
    }

    public static void refresh() {
        names = discover(folder());
        requested = null;
        failed = false;
        close();
    }

    static List<String> discover(Path folder) {
        try {
            Files.createDirectories(folder);
            try (var paths = Files.list(folder)) {
                return paths.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .map(p -> p.getFileName().toString()).filter(SkyImages::supported)
                        .sorted(String.CASE_INSENSITIVE_ORDER).toList();
            }
        } catch (IOException | SecurityException ignored) {
            return List.of();
        }
    }

    private static boolean supported(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }

    static BufferedImage decode(Path folder, String name) {
        try {
            Path path = folder.resolve(name);
            if (Path.of(name).isAbsolute() || !folder.equals(path.getParent()) || !supported(name)
                    || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return null;
            try (var input = new FileImageInputStream(path.toFile())) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) return null;
                ImageReader reader = readers.next();
                try {
                    String format = reader.getFormatName();
                    if (!format.equalsIgnoreCase("PNG") && !format.equalsIgnoreCase("JPEG")) return null;
                    reader.setInput(input, true, true);
                    int w = reader.getWidth(0), h = reader.getHeight(0);
                    if (w <= 0 || h <= 0 || Math.max(w, h) > 65535 || (long) w * h > 160_000_000L) return null;
                    // Subsample during decode, before allocating a full-size raster.
                    int step = Math.ceilDiv(Math.max(w, h), LIMIT);
                    var params = reader.getDefaultReadParam();
                    params.setSourceSubsampling(step, step, 0, 0);
                    return reader.read(0, params);
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    public static void tick() {
        var v = UiRuntime.settings().visuals;
        String name = v.sky == UiSettings.SkyPreset.IMAGE && v.atmosphere ? v.skyImage : "";
        if (!name.equals(requested)) {
            close();
            failed = false;
            // Never queue a second large decode; discard a stale result after switching files.
            if (loading != null && !loading.isDone()) return;
            loading = null;
            requested = name;
            if (name.isEmpty()) return;
            if (!names.contains(name)) {
                failed = true;
                return;
            }
            loading = CompletableFuture.supplyAsync(() -> decode(folder(), name));
        }
        if (loading == null || !loading.isDone()) return;
        BufferedImage image = loading.join();
        loading = null;
        if (image == null) {
            failed = true;
            return;
        }
        int width = image.getWidth(), height = image.getHeight();
        NativeImage pixels = new NativeImage(width, height, false);
        try {
            int[] row = new int[width];
            for (int y = 0; y < height; y++) {
                image.getRGB(0, y, width, 1, row, 0, width);
                for (int x = 0; x < width; x++) pixels.setColorArgb(x, y, row[x]);
            }
            texture = new NativeImageBackedTexture(() -> "Furrynix sky", pixels);
        } catch (RuntimeException error) {
            pixels.close();
            failed = true;
        }
    }

    static NativeImageBackedTexture texture() {
        return texture;
    }

    public static void close() {
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }
}
