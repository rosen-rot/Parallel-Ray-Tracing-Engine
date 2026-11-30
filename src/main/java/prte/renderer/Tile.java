package prte.renderer;

/** Rectángulo de píxeles {@code [x0, x1) × [y0, y1)}. */
public record Tile(int index, int x0, int y0, int x1, int y1) {

    public Tile {
        if (x0 < 0 || y0 < 0 || x1 <= x0 || y1 <= y0) {
            throw new IllegalArgumentException("Tile inválido: [" + x0 + "," + x1 + ")x[" + y0 + "," + y1 + ")");
        }
    }

    public int pixelCount() {
        return (x1 - x0) * (y1 - y0);
    }
}
