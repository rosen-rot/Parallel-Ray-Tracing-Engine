package prte.core;

/** Esfera con material. */
public record Sphere(Vec3 center, double radius, Material material) {

    /** Valor devuelto por {@link #intersect} cuando no hay impacto. */
    public static final double MISS = Double.POSITIVE_INFINITY;

    public Sphere {
        if (!(radius > 0)) {
            throw new IllegalArgumentException("radius debe ser > 0: " + radius);
        }
    }

    /**
     * Distancia {@code t} del impacto más cercano con {@code tMin < t < tMax}, o {@link #MISS}.
     * Asume una dirección de rayo unitaria. Si el origen está dentro de la esfera, devuelve la
     * salida.
     */
    public double intersect(Ray ray, double tMin, double tMax) {
        Vec3 oc = ray.origin().sub(center);
        double b = oc.dot(ray.direction());
        double c = oc.lengthSquared() - radius * radius;
        double disc = b * b - c;
        if (disc < 0) {
            return MISS;
        }
        double sq = Math.sqrt(disc);
        double t = -b - sq;
        if (t <= tMin || t >= tMax) {
            t = -b + sq;
            if (t <= tMin || t >= tMax) {
                return MISS;
            }
        }
        return t;
    }

    /** Normal unitaria exterior en un punto de la superficie. */
    public Vec3 normalAt(Vec3 point) {
        return point.sub(center).scale(1.0 / radius);
    }
}
