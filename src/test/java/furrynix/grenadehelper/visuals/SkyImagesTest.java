package furrynix.grenadehelper.visuals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkyImagesTest {
    @TempDir Path dir;

    @Test
    void createsFolderAndDiscoversOnlySupportedRegularFiles() throws IOException {
        Path folder = dir.resolve("skyboxes");
        assertTrue(SkyImages.discover(folder).isEmpty());
        Files.createDirectory(folder.resolve("folder.png"));
        for (String name : List.of("z.PNG", "a.jpg", "b.JpEg", "noise.png.txt", "gif.gif")) {
            Files.createFile(folder.resolve(name));
        }
        assertEquals(List.of("a.jpg", "b.JpEg", "z.PNG"), SkyImages.discover(folder));
        assertNull(SkyImages.decode(folder, "a.jpg"));
        assertNull(SkyImages.decode(folder, "missing.png"));
        assertTrue(SkyImages.discover(folder.resolve("a.jpg")).isEmpty());
    }

    @Test
    void decodesPhotosAndBoundsDimensionsWithoutReadingOutsideTheFolder() throws IOException {
        var original = new BufferedImage(5000, 12, BufferedImage.TYPE_INT_RGB);
        original.setRGB(0, 0, 0xFF3377AA);
        for (String type : List.of("png", "jpg", "jpeg")) {
            String name = "sky." + type;
            assertTrue(ImageIO.write(original, type, dir.resolve(name).toFile()));
            var image = SkyImages.decode(dir, name);
            assertNotNull(image);
            assertTrue(image.getWidth() <= 4096);
            assertEquals(6, image.getHeight());
            if (type.equals("png")) assertEquals(0xFF3377AA, image.getRGB(0, 0));
        }
        Path folder = Files.createDirectory(dir.resolve("skyboxes"));
        assertNull(SkyImages.decode(folder, "../sky.png"));
        assertNull(SkyImages.decode(folder, dir.resolve("sky.png").toString()));
    }
}
