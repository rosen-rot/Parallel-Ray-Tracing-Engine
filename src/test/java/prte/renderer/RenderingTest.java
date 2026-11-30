package prte.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import prte.core.Camera;
import prte.core.ImageBuffer;
import prte.core.Light;
import prte.core.Material;
import prte.core.Ray;
import prte.core.Scene;
import prte.core.Sphere;
import prte.core.Vec3;
import prte.scheduler.RenderResult;
import prte.scheduler.SequentialScheduler;

class RenderingTest {

    private static final double EPS = 1e-9;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 MINUS_Z = new Vec3(0, 0, -1);
    private static final Vec3 BACKGROUND = new Vec3(0.2, 0.3, 0.4);
    private static final Vec3 AMBIENT = new Vec3(0.1, 0.1, 0.1);
    private static final Vec3 WHITE = new Vec3(1, 1, 1);

    private static Scene scene(List<Sphere> spheres, List<Light> lights) {
        Camera cam = new Camera(Vec3.ZERO, MINUS_Z, UP, 60);
        return new Scene(cam, spheres, lights, BACKGROUND, AMBIENT);
    }

    private static void assertColor(Vec3 expected, Vec3 actual, double eps) {
        assertEquals(expected.x(), actual.x(), eps, "R");
        assertEquals(expected.y(), actual.y(), eps, "G");
        assertEquals(expected.z(), actual.z(), eps, "B");
    }

    @Test
    void frontalHitMatchesAnalyticShading() {
        // Luz en la cámara, impacto frontal: n·l = 1 y n·h = 1.
        Vec3 color = new Vec3(0.5, 0.25, 1.0);
        Material m = new Material(color, 0.8, 0.5, 16, 0);
        Scene s = scene(List.of(new Sphere(new Vec3(0, 0, -5), 1, m)), List.of(new Light(Vec3.ZERO, WHITE)));
        RayTracer rt = new RayTracer(s, 0);

        Vec3 got = rt.trace(new Ray(Vec3.ZERO, MINUS_Z), new RenderStats());
        Vec3 expected = AMBIENT.mul(color).add(color.scale(0.8)).add(WHITE.scale(0.5));
        assertColor(expected, got, EPS);
    }

    @Test
    void missReturnsBackground() {
        Scene s = scene(List.of(), List.of());
        assertEquals(BACKGROUND, new RayTracer(s, 3).trace(new Ray(Vec3.ZERO, MINUS_Z), new RenderStats()));
    }

    @Test
    void occludedPointReceivesOnlyAmbient() {
        Vec3 color = new Vec3(0.6, 0.6, 0.6);
        Material m = new Material(color, 1, 0, 1, 0);
        Sphere target = new Sphere(new Vec3(0, 0, -5), 1, m);
        // Luz detrás de la cámara; el bloqueador queda entre el punto de impacto y la luz.
        Sphere blocker = new Sphere(new Vec3(0, 0, -2), 0.5, m);
        Light light = new Light(new Vec3(0, 0, 10), WHITE);
        RayTracer rt = new RayTracer(scene(List.of(target, blocker), List.of(light)), 0);

        // Rayo que parte entre el bloqueador y el objetivo, apuntando al objetivo.
        Vec3 got = rt.trace(new Ray(new Vec3(0, 0, -3), MINUS_Z), new RenderStats());
        assertColor(AMBIENT.mul(color), got, EPS);
    }

    @Test
    void perfectMirrorShowsBackgroundAndDepthZeroDisablesReflection() {
        Material mirror = new Material(new Vec3(1, 1, 1), 0.5, 0, 1, 1.0);
        Scene s = scene(List.of(new Sphere(new Vec3(0, 0, -5), 1, mirror)), List.of(new Light(Vec3.ZERO, WHITE)));
        Ray r = new Ray(Vec3.ZERO, MINUS_Z);

        RenderStats stats = new RenderStats();
        assertColor(BACKGROUND, new RayTracer(s, 1).trace(r, stats), EPS);
        assertEquals(1, stats.reflectionRays());

        Vec3 localOnly = new RayTracer(s, 0).trace(r, new RenderStats());
        assertColor(AMBIENT.add(WHITE.scale(0.5)), localOnly, EPS);
    }

    @Test
    void tileGridCoversImageExactlyOnce() {
        TileGrid grid = new TileGrid(37, 23, 8);
        assertEquals(5 * 3, grid.size());
        Set<Long> seen = new HashSet<>();
        long total = 0;
        for (int i = 0; i < grid.size(); i++) {
            Tile t = grid.tile(i);
            assertEquals(i, t.index());
            total += t.pixelCount();
            for (int y = t.y0(); y < t.y1(); y++) {
                for (int x = t.x0(); x < t.x1(); x++) {
                    assertTrue(seen.add((long) y * 37 + x), "píxel repetido");
                }
            }
        }
        assertEquals(37L * 23, total);
        assertEquals(37 * 23, seen.size());
    }

    @Test
    void sequentialRenderIsDeterministicAndCountsWork() {
        Material m = new Material(new Vec3(0.7, 0.3, 0.2), 0.9, 0.4, 32, 0.3);
        Scene s = scene(List.of(new Sphere(new Vec3(0, 0, -5), 1.5, m), new Sphere(new Vec3(2, 0, -6), 1, m)),
                List.of(new Light(new Vec3(3, 4, 0), WHITE)));
        RayTracer rt = new RayTracer(s, 3);
        TileGrid grid = new TileGrid(41, 29, 8);

        ImageBuffer a = new ImageBuffer(41, 29);
        ImageBuffer b = new ImageBuffer(41, 29);
        RenderResult ra = new SequentialScheduler().render(rt, grid, a);
        new SequentialScheduler().render(rt, grid, b);

        assertTrue(a.contentEquals(b), "dos renders secuenciales deben ser idénticos bit a bit");
        RenderStats total = ra.totals();
        assertEquals(41L * 29, total.pixels());
        assertEquals(41L * 29, total.primaryRays());
        assertEquals(grid.size(), total.tiles());
        assertEquals(1, ra.workerStats().size());
        // La esquina superior izquierda no impacta ninguna esfera.
        Vec3 corner = a.get(0, 0);
        assertColor(BACKGROUND, corner, 1e-6);
    }

    @Test
    void tileMapTintsEachTileWithItsOwnerColor() {
        TileGrid grid = new TileGrid(8, 4, 4); // 2 tiles
        ImageBuffer img = new ImageBuffer(8, 4);
        ImageBuffer map = TileMap.render(img, grid, new int[] {0, 1}, 2);
        Vec3[] palette = TileMap.palette(2);
        // Píxel interior (no borde) del tile 1: 50 % imagen (negra) + 50 % color del worker 1.
        assertColor(palette[1].scale(0.5), map.get(6, 2), 1e-6);
        assertColor(palette[0].scale(0.5), map.get(2, 2), 1e-6);
        assertTrue(!palette[0].equals(palette[1]));
    }

    @Test
    void schedulerRejectsMismatchedDimensions() {
        RayTracer rt = new RayTracer(scene(List.of(), List.of()), 0);
        assertThrows(IllegalArgumentException.class,
                () -> new SequentialScheduler().render(rt, new TileGrid(10, 10, 4), new ImageBuffer(10, 11)));
    }
}
