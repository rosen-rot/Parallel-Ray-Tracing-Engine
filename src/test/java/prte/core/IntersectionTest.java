package prte.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class IntersectionTest {

    private static final double EPS = 1e-12;
    private static final double INF = Double.POSITIVE_INFINITY;
    private static final Material M = new Material(new Vec3(1, 1, 1), 1, 0, 1, 0);
    private static final Vec3 MINUS_Z = new Vec3(0, 0, -1);

    private final Sphere unit = new Sphere(new Vec3(0, 0, -5), 1, M);

    @Test
    void hitFromOutsideReturnsNearestRoot() {
        double t = unit.intersect(new Ray(Vec3.ZERO, MINUS_Z), 0, INF);
        assertEquals(4.0, t, EPS);
    }

    @Test
    void missReturnsMiss() {
        Ray r = new Ray(new Vec3(0, 2, 0), MINUS_Z);
        assertEquals(Sphere.MISS, unit.intersect(r, 0, INF));
    }

    @Test
    void tangentRayHitsOnce() {
        Ray r = new Ray(new Vec3(0, 1, 0), MINUS_Z);
        assertEquals(5.0, unit.intersect(r, 0, INF), EPS);
    }

    @Test
    void originInsideReturnsExit() {
        Ray r = new Ray(new Vec3(0, 0, -5), MINUS_Z);
        assertEquals(1.0, unit.intersect(r, 0, INF), EPS);
    }

    @Test
    void sphereBehindRayIsMissed() {
        Ray r = new Ray(Vec3.ZERO, new Vec3(0, 0, 1));
        assertEquals(Sphere.MISS, unit.intersect(r, 0, INF));
    }

    @Test
    void respectsTRange() {
        Ray r = new Ray(Vec3.ZERO, MINUS_Z);
        assertEquals(6.0, unit.intersect(r, 4.5, INF), EPS, "con tMin > raíz cercana, usa la lejana");
        assertEquals(Sphere.MISS, unit.intersect(r, 0, 3.9), "impacto más allá de tMax");
    }

    @Test
    void normalIsUnitAndOutward() {
        Vec3 n = unit.normalAt(new Vec3(0, 0, -4));
        assertEquals(new Vec3(0, 0, 1), n);
    }

    @Test
    void invalidRadiusRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Sphere(Vec3.ZERO, 0, M));
    }

    @Test
    void sceneReturnsClosestOfSeveralSpheres() {
        Sphere far = new Sphere(new Vec3(0, 0, -10), 1, M);
        Sphere near = new Sphere(new Vec3(0, 0, -5), 1, M);
        Scene scene = sceneOf(List.of(far, near));
        HitRecord hit = scene.closestHit(new Ray(Vec3.ZERO, MINUS_Z), 0, INF);
        assertNotNull(hit);
        assertEquals(4.0, hit.t(), EPS);
        assertSame(M, hit.material());
    }

    @Test
    void sceneNormalFacesIncomingRayFromInside() {
        Scene scene = sceneOf(List.of(unit));
        HitRecord hit = scene.closestHit(new Ray(new Vec3(0, 0, -5), MINUS_Z), 0, INF);
        assertNotNull(hit);
        assertTrue(hit.normal().dot(MINUS_Z) < 0, "la normal debe oponerse al rayo");
    }

    @Test
    void sceneMissAndOcclusion() {
        Scene scene = sceneOf(List.of(unit));
        assertNull(scene.closestHit(new Ray(new Vec3(0, 5, 0), MINUS_Z), 0, INF));
        Ray r = new Ray(Vec3.ZERO, MINUS_Z);
        assertTrue(scene.occluded(r, 0, 10));
        assertTrue(!scene.occluded(r, 0, 3.5), "el obstáculo está más allá de la luz");
    }

    private static Scene sceneOf(List<Sphere> spheres) {
        Camera cam = new Camera(Vec3.ZERO, MINUS_Z, new Vec3(0, 1, 0), 60);
        return new Scene(cam, spheres, List.of(), Vec3.ZERO, Vec3.ZERO);
    }
}
