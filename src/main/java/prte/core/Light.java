package prte.core;

/** Luz puntual sin atenuación. {@code intensity} es RGB lineal (componentes &gt;= 0). */
public record Light(Vec3 position, Vec3 intensity) {

    public Light {
        if (intensity.x() < 0 || intensity.y() < 0 || intensity.z() < 0) {
            throw new IllegalArgumentException("intensity no puede ser negativa: " + intensity);
        }
    }
}
