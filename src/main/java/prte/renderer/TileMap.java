package prte.renderer;

import prte.core.ImageBuffer;
import prte.core.Vec3;

/**
 * Visualización de la distribución de trabajo: cada tile se tiñe con el color del worker que lo
 * renderizó (mezcla 50 % con la imagen) y se dibuja el borde de los tiles.
 */
public final class TileMap {

    private TileMap() {
    }

    /**
     * @param tileOwner worker de cada tile (-1 = sin asignar, se pinta de negro)
     * @param workers   número de workers, para repartir los colores
     */
    public static ImageBuffer render(ImageBuffer image, TileGrid grid, int[] tileOwner, int workers) {
        ImageBuffer map = new ImageBuffer(image.width(), image.height());
        Vec3[] palette = palette(Math.max(1, workers));
        for (Tile t : grid.tiles()) {
            int owner = tileOwner[t.index()];
            Vec3 tint = owner >= 0 ? palette[owner % palette.length] : Vec3.ZERO;
            for (int y = t.y0(); y < t.y1(); y++) {
                for (int x = t.x0(); x < t.x1(); x++) {
                    boolean border = x == t.x0() || y == t.y0();
                    Vec3 c = border ? tint.scale(0.35) : image.get(x, y).scale(0.5).add(tint.scale(0.5));
                    map.set(x, y, c);
                }
            }
        }
        return map;
    }

    /** {@code n} colores de tono equiespaciado (HSV con s = 0.75, v = 1), en RGB lineal. */
    static Vec3[] palette(int n) {
        Vec3[] colors = new Vec3[n];
        for (int i = 0; i < n; i++) {
            double h = 6.0 * i / n;
            int sector = (int) Math.floor(h);
            double f = h - sector;
            double v = 1.0;
            double s = 0.75;
            double p = v * (1 - s);
            double q = v * (1 - s * f);
            double r = v * (1 - s * (1 - f));
            colors[i] = switch (sector % 6) {
                case 0 -> new Vec3(v, r, p);
                case 1 -> new Vec3(q, v, p);
                case 2 -> new Vec3(p, v, r);
                case 3 -> new Vec3(p, q, v);
                case 4 -> new Vec3(r, p, v);
                default -> new Vec3(v, p, q);
            };
        }
        return colors;
    }
}
