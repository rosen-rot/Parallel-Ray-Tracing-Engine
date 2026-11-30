package prte.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import prte.core.ImageBuffer;
import prte.core.Vec3;

class PngWriterTest {

    @Test
    void conversionClampsAndAppliesGamma() {
        assertEquals(0, PngWriter.to8bit(-1));
        assertEquals(0, PngWriter.to8bit(Double.NaN));
        assertEquals(255, PngWriter.to8bit(1));
        assertEquals(255, PngWriter.to8bit(7.5));
        assertEquals((int) Math.round(Math.pow(0.5, 1 / 2.2) * 255), PngWriter.to8bit(0.5));
    }

    @Test
    void writesReadablePng(@TempDir Path dir) throws IOException {
        ImageBuffer buf = new ImageBuffer(3, 2);
        buf.set(0, 0, new Vec3(1, 0, 0));
        buf.set(2, 1, new Vec3(0, 0, 1));
        Path file = dir.resolve("sub/out.png");

        PngWriter.write(buf, file);

        BufferedImage img = ImageIO.read(file.toFile());
        assertNotNull(img);
        assertEquals(3, img.getWidth());
        assertEquals(2, img.getHeight());
        assertEquals(0xFF0000, img.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(0x0000FF, img.getRGB(2, 1) & 0xFFFFFF);
        assertEquals(0x000000, img.getRGB(1, 0) & 0xFFFFFF);
    }
}
