package prte.io;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import prte.core.ImageBuffer;
import prte.core.Vec3;

/**
 * Exporta un {@link ImageBuffer} lineal a PNG de 8 bits por canal, con recorte a [0, 1] y
 * corrección gamma 2.2. Se ejecuta fuera del tiempo de render medido.
 */
public final class PngWriter {

    private static final double INV_GAMMA = 1 / 2.2;

    private PngWriter() {
    }

    public static void write(ImageBuffer buffer, Path path) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        if (!ImageIO.write(toImage(buffer), "png", path.toFile())) {
            throw new IOException("No hay escritor PNG disponible en ImageIO");
        }
    }

    static BufferedImage toImage(ImageBuffer buffer) {
        BufferedImage img = new BufferedImage(buffer.width(), buffer.height(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < buffer.height(); y++) {
            for (int x = 0; x < buffer.width(); x++) {
                Vec3 c = buffer.get(x, y);
                int rgb = (to8bit(c.x()) << 16) | (to8bit(c.y()) << 8) | to8bit(c.z());
                img.setRGB(x, y, rgb);
            }
        }
        return img;
    }

    /** Color lineal → entero 0..255 con gamma 2.2. NaN se trata como 0. */
    static int to8bit(double linear) {
        double c = linear > 0 ? Math.min(linear, 1.0) : 0.0;
        return (int) Math.round(StrictMath.pow(c, INV_GAMMA) * 255);
    }
}
