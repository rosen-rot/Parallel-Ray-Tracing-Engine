package prte.core;

/** Rayo con origen y dirección. La dirección se espera unitaria. */
public record Ray(Vec3 origin, Vec3 direction) {

    public Vec3 at(double t) {
        return origin.add(direction.scale(t));
    }
}
