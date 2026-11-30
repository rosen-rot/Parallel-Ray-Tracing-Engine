package prte.core;

/**
 * Cámara pinhole definida por posición, punto observado, vector "arriba" y campo de visión
 * vertical. La base ortonormal se precalcula. La resolución se recibe en cada llamada para que la
 * misma escena pueda renderizarse a distintos tamaños.
 */
public final class Camera {

    private final Vec3 from;
    private final Vec3 at;
    private final Vec3 up;
    private final double verticalFovDegrees;

    private final Vec3 u;
    private final Vec3 v;
    private final Vec3 w;
    private final double halfHeight;

    /**
     * @throws IllegalArgumentException si el FOV está fuera de (0, 180), {@code from == at} o
     *                                  {@code up} es paralelo a la dirección de visión
     */
    public Camera(Vec3 from, Vec3 at, Vec3 up, double verticalFovDegrees) {
        if (!(verticalFovDegrees > 0 && verticalFovDegrees < 180)) {
            throw new IllegalArgumentException("FOV debe estar en (0, 180): " + verticalFovDegrees);
        }
        Vec3 back = from.sub(at);
        if (back.lengthSquared() == 0) {
            throw new IllegalArgumentException("La cámara no puede mirar a su propia posición");
        }
        Vec3 side = up.cross(back);
        if (side.lengthSquared() == 0) {
            throw new IllegalArgumentException("El vector 'up' no puede ser paralelo a la vista");
        }
        this.from = from;
        this.at = at;
        this.up = up;
        this.verticalFovDegrees = verticalFovDegrees;
        this.w = back.normalize();
        this.u = side.normalize();
        this.v = w.cross(u);
        this.halfHeight = StrictMath.tan(StrictMath.toRadians(verticalFovDegrees) / 2);
    }

    /**
     * Rayo primario que pasa por la coordenada de imagen {@code (px, py)}, medida en píxeles
     * desde la esquina superior izquierda. El centro del píxel (x, y) es (x + 0.5, y + 0.5).
     */
    public Ray ray(double px, double py, int width, int height) {
        double halfWidth = halfHeight * ((double) width / height);
        double sx = (2 * px / width - 1) * halfWidth;
        double sy = (1 - 2 * py / height) * halfHeight;
        Vec3 dir = u.scale(sx).add(v.scale(sy)).sub(w).normalize();
        return new Ray(from, dir);
    }

    public Vec3 from() {
        return from;
    }

    public Vec3 at() {
        return at;
    }

    public Vec3 up() {
        return up;
    }

    public double verticalFovDegrees() {
        return verticalFovDegrees;
    }
}
