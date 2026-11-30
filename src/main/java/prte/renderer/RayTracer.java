package prte.renderer;

import prte.core.HitRecord;
import prte.core.ImageBuffer;
import prte.core.Light;
import prte.core.Material;
import prte.core.Ray;
import prte.core.Scene;
import prte.core.Vec3;

/**
 * Trazador de rayos (Whitted simplificado): ambiente + difuso Lambert + especular Blinn-Phong,
 * sombras duras por luz puntual y reflexión especular recursiva hasta {@code maxDepth} rebotes.
 *
 * <p>No conoce la concurrencia (regla fundamental, D-011). Es inmutable y seguro de compartir
 * entre hilos. El color de cada píxel depende solo de (x, y), la escena y la configuración
 * (D-014).
 */
public final class RayTracer {

    /** Desplazamiento a lo largo de la normal para evitar auto-intersecciones ("acné"). */
    static final double SURFACE_EPSILON = 1e-4;

    private final Scene scene;
    private final int maxDepth;

    /**
     * @param maxDepth número máximo de rebotes de reflexión (0 = sin reflexiones)
     */
    public RayTracer(Scene scene, int maxDepth) {
        if (maxDepth < 0) {
            throw new IllegalArgumentException("maxDepth debe ser >= 0: " + maxDepth);
        }
        this.scene = scene;
        this.maxDepth = maxDepth;
    }

    /** Renderiza los píxeles del tile en {@code out}. Escribe únicamente dentro del tile. */
    public void renderTile(Tile tile, ImageBuffer out, RenderStats stats) {
        int width = out.width();
        int height = out.height();
        for (int y = tile.y0(); y < tile.y1(); y++) {
            for (int x = tile.x0(); x < tile.x1(); x++) {
                Ray ray = scene.camera().ray(x + 0.5, y + 0.5, width, height);
                stats.addPrimaryRay();
                out.set(x, y, trace(ray, 0, stats));
            }
        }
        stats.addTile(tile.pixelCount());
    }

    /** Color RGB lineal (sin acotar) visto a lo largo de un rayo. */
    public Vec3 trace(Ray ray, RenderStats stats) {
        return trace(ray, 0, stats);
    }

    private Vec3 trace(Ray ray, int depth, RenderStats stats) {
        HitRecord hit = scene.closestHit(ray, 0, Double.POSITIVE_INFINITY);
        if (hit == null) {
            return scene.background();
        }
        Material m = hit.material();
        Vec3 local = shade(ray, hit, stats);

        if (m.reflectivity() > 0 && depth < maxDepth) {
            Vec3 dir = ray.direction().reflect(hit.normal()).normalize();
            Ray reflected = new Ray(hit.point().add(hit.normal().scale(SURFACE_EPSILON)), dir);
            stats.addReflectionRay();
            Vec3 reflectedColor = trace(reflected, depth + 1, stats);
            return local.scale(1 - m.reflectivity()).add(reflectedColor.scale(m.reflectivity()));
        }
        return local;
    }

    /** Iluminación local: ambiente + difuso + especular para cada luz no ocluida. */
    private Vec3 shade(Ray ray, HitRecord hit, RenderStats stats) {
        Material m = hit.material();
        Vec3 n = hit.normal();
        Vec3 p = hit.point();
        Vec3 shadowOrigin = p.add(n.scale(SURFACE_EPSILON));
        Vec3 color = scene.ambient().mul(m.color());

        for (Light light : scene.lights()) {
            Vec3 toLight = light.position().sub(shadowOrigin);
            double dist = toLight.length();
            if (dist == 0) {
                continue;
            }
            Vec3 l = toLight.scale(1.0 / dist);
            double nDotL = n.dot(l);
            if (nDotL <= 0) {
                continue; // la luz está detrás de la superficie
            }
            stats.addShadowRay();
            if (scene.occluded(new Ray(shadowOrigin, l), 0, dist)) {
                continue;
            }
            Vec3 diffuse = m.color().mul(light.intensity()).scale(m.diffuse() * nDotL);
            color = color.add(diffuse);

            if (m.specular() > 0) {
                Vec3 h = l.sub(ray.direction()).normalize();
                double nDotH = Math.max(0, n.dot(h));
                double spec = m.specular() * StrictMath.pow(nDotH, m.shininess());
                color = color.add(light.intensity().scale(spec));
            }
        }
        return color;
    }

    public Scene scene() {
        return scene;
    }

    public int maxDepth() {
        return maxDepth;
    }
}
