package prte.core;

import java.util.Arrays;

/**
 * Buffer RGB lineal ({@code float}, 3 componentes por píxel, fila 0 arriba).
 *
 * <p>No es thread-safe por diseño: la corrección en ejecución paralela se basa en que cada píxel
 * tiene un único escritor (tiles disjuntos) y en la sincronización final del planificador.
 */
public final class ImageBuffer {

    private final int width;
    private final int height;
    private final float[] data;

    public ImageBuffer(int width, int height) {
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("Dimensiones inválidas: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.data = new float[Math.multiplyExact(Math.multiplyExact(width, height), 3)];
    }

    public void set(int x, int y, Vec3 color) {
        int i = index(x, y);
        data[i] = (float) color.x();
        data[i + 1] = (float) color.y();
        data[i + 2] = (float) color.z();
    }

    public Vec3 get(int x, int y) {
        int i = index(x, y);
        return new Vec3(data[i], data[i + 1], data[i + 2]);
    }

    private int index(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IndexOutOfBoundsException("Píxel fuera de rango: (" + x + ", " + y + ")");
        }
        return (y * width + x) * 3;
    }

    /** Igualdad bit a bit del contenido (criterio de consistencia, D-014). */
    public boolean contentEquals(ImageBuffer other) {
        return width == other.width && height == other.height && Arrays.equals(data, other.data);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }
}
