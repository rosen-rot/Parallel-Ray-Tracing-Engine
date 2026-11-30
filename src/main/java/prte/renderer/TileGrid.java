package prte.renderer;

import java.util.ArrayList;
import java.util.List;

/**
 * Partición de la imagen en tiles cuadrados disjuntos que la cubren completa, en orden por filas
 * (row-major). Los tiles del borde derecho e inferior pueden ser más pequeños.
 */
public final class TileGrid {

    private final int width;
    private final int height;
    private final int tileSize;
    private final List<Tile> tiles;

    public TileGrid(int width, int height, int tileSize) {
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("Dimensiones inválidas: " + width + "x" + height);
        }
        if (tileSize < 1) {
            throw new IllegalArgumentException("tileSize debe ser >= 1: " + tileSize);
        }
        this.width = width;
        this.height = height;
        this.tileSize = tileSize;
        List<Tile> list = new ArrayList<>();
        for (int y = 0; y < height; y += tileSize) {
            for (int x = 0; x < width; x += tileSize) {
                list.add(new Tile(list.size(), x, y, Math.min(x + tileSize, width), Math.min(y + tileSize, height)));
            }
        }
        this.tiles = List.copyOf(list);
    }

    public Tile tile(int i) {
        return tiles.get(i);
    }

    public int size() {
        return tiles.size();
    }

    public List<Tile> tiles() {
        return tiles;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int tileSize() {
        return tileSize;
    }
}
