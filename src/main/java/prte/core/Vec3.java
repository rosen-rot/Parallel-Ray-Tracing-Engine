package prte.core;

/** Vector 3D inmutable de doble precisión. También se usa para colores RGB lineales. */
public record Vec3(double x, double y, double z) {

    public static final Vec3 ZERO = new Vec3(0, 0, 0);

    public Vec3 add(Vec3 o) {
        return new Vec3(x + o.x, y + o.y, z + o.z);
    }

    public Vec3 sub(Vec3 o) {
        return new Vec3(x - o.x, y - o.y, z - o.z);
    }

    public Vec3 scale(double s) {
        return new Vec3(x * s, y * s, z * s);
    }

    /** Producto componente a componente (Hadamard), usado para modular colores. */
    public Vec3 mul(Vec3 o) {
        return new Vec3(x * o.x, y * o.y, z * o.z);
    }

    public double dot(Vec3 o) {
        return x * o.x + y * o.y + z * o.z;
    }

    public Vec3 cross(Vec3 o) {
        return new Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
    }

    public double lengthSquared() {
        return dot(this);
    }

    public double length() {
        return Math.sqrt(lengthSquared());
    }

    /**
     * @throws ArithmeticException si el vector tiene longitud cero
     */
    public Vec3 normalize() {
        double len = length();
        if (len == 0) {
            throw new ArithmeticException("No se puede normalizar el vector cero");
        }
        return scale(1.0 / len);
    }

    /** Refleja este vector respecto de la normal unitaria {@code n}. */
    public Vec3 reflect(Vec3 n) {
        return sub(n.scale(2 * dot(n)));
    }
}
