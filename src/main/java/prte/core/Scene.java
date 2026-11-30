package prte.core;

import java.util.List;

/** Escena inmutable: cámara, esferas, luces, color de fondo y luz ambiente. */
public final class Scene {

    private final Camera camera;
    private final Sphere[] spheres;
    private final List<Sphere> sphereList;
    private final List<Light> lights;
    private final Vec3 background;
    private final Vec3 ambient;

    public Scene(Camera camera, List<Sphere> spheres, List<Light> lights, Vec3 background, Vec3 ambient) {
        if (camera == null) {
            throw new IllegalArgumentException("La escena requiere una cámara");
        }
        this.camera = camera;
        this.sphereList = List.copyOf(spheres);
        this.spheres = sphereList.toArray(new Sphere[0]);
        this.lights = List.copyOf(lights);
        this.background = background;
        this.ambient = ambient;
    }

    /** Impacto más cercano en (tMin, tMax), o {@code null} si el rayo no impacta nada. */
    public HitRecord closestHit(Ray ray, double tMin, double tMax) {
        Sphere nearest = null;
        double closest = tMax;
        for (Sphere s : spheres) {
            double t = s.intersect(ray, tMin, closest);
            if (t < closest) {
                closest = t;
                nearest = s;
            }
        }
        if (nearest == null) {
            return null;
        }
        Vec3 p = ray.at(closest);
        Vec3 n = nearest.normalAt(p);
        if (n.dot(ray.direction()) > 0) {
            n = n.scale(-1); // origen dentro de la esfera
        }
        return new HitRecord(closest, p, n, nearest.material());
    }

    /** {@code true} si algún objeto intercepta el rayo en (tMin, tMax). */
    public boolean occluded(Ray ray, double tMin, double tMax) {
        for (Sphere s : spheres) {
            if (s.intersect(ray, tMin, tMax) != Sphere.MISS) {
                return true;
            }
        }
        return false;
    }

    public Camera camera() {
        return camera;
    }

    public List<Sphere> spheres() {
        return sphereList;
    }

    public List<Light> lights() {
        return lights;
    }

    public Vec3 background() {
        return background;
    }

    public Vec3 ambient() {
        return ambient;
    }
}
