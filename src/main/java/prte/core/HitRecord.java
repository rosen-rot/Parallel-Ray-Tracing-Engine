package prte.core;

/**
 * Resultado de una intersección.
 *
 * @param normal normal unitaria orientada en contra del rayo incidente
 */
public record HitRecord(double t, Vec3 point, Vec3 normal, Material material) {
}
