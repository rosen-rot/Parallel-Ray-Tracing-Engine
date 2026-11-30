package prte.scheduler;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import prte.core.Camera;
import prte.core.ImageBuffer;
import prte.core.Scene;
import prte.core.Vec3;
import prte.renderer.RayTracer;
import prte.renderer.TileGrid;

/** Reparto de tiles y ciclo de vida de los planificadores. */
class SchedulerCoverageTest {

    /** Cada tile aparece exactamente una vez y en orden creciente dentro de cada worker. */
    private static void assertExactCover(int[][] assignment, int tileCount) {
        int[] seen = new int[tileCount];
        for (int[] tiles : assignment) {
            for (int k = 0; k < tiles.length; k++) {
                seen[tiles[k]]++;
                if (k > 0) {
                    assertTrue(tiles[k] > tiles[k - 1], "los tiles de un worker deben estar ordenados");
                }
            }
        }
        for (int i = 0; i < tileCount; i++) {
            assertEquals(1, seen[i], "tile " + i + " asignado " + seen[i] + " veces");
        }
    }

    @Test
    void blockPartitionCoversAllTilesWithBalancedCounts() {
        for (int n : new int[] {1, 7, 100, 1900, 8160}) {
            for (int p : new int[] {1, 2, 3, 8, 16}) {
                int[][] a = StaticScheduler.partition(n, p, StaticScheduler.BLOCK);
                assertEquals(p, a.length);
                assertExactCover(a, n);
                int min = Integer.MAX_VALUE;
                int max = 0;
                for (int[] tiles : a) {
                    min = Math.min(min, tiles.length);
                    max = Math.max(max, tiles.length);
                    for (int k = 1; k < tiles.length; k++) {
                        assertEquals(tiles[k - 1] + 1, tiles[k], "los bloques deben ser contiguos");
                    }
                }
                assertTrue(max - min <= 1, "n=" + n + " p=" + p + ": bloques desbalanceados " + min + ".." + max);
            }
        }
    }

    @Test
    void cyclicPartitionCoversAllTilesRoundRobin() {
        for (int n : new int[] {1, 7, 100, 1900}) {
            for (int p : new int[] {1, 2, 3, 8, 16}) {
                for (int chunk : new int[] {1, 4, 32}) {
                    int[][] a = StaticScheduler.partition(n, p, chunk);
                    assertExactCover(a, n);
                    for (int w = 0; w < p; w++) {
                        for (int i : a[w]) {
                            assertEquals(w, (i / chunk) % p, "tile " + i + " en worker incorrecto");
                        }
                    }
                }
            }
        }
    }

    @Test
    void cyclicExample() {
        int[][] a = StaticScheduler.partition(10, 2, 3);
        assertArrayEquals(new int[] {0, 1, 2, 6, 7, 8}, a[0]);
        assertArrayEquals(new int[] {3, 4, 5, 9}, a[1]);
    }

    @Test
    void invalidArgumentsRejected() {
        assertThrows(IllegalArgumentException.class, () -> StaticScheduler.block(0));
        assertThrows(IllegalArgumentException.class, () -> StaticScheduler.cyclic(2, 0));
        assertThrows(IllegalArgumentException.class, () -> new DynamicScheduler(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new DynamicScheduler(2, 0));
        assertThrows(IllegalArgumentException.class, () -> new GuidedScheduler(2, 0));
        assertThrows(IllegalArgumentException.class, () -> new ForkJoinScheduler(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new ForkJoinScheduler(2, 0));
    }

    @Test
    void guidedChunkSizeDecreasesAndRespectsMinimum() {
        assertEquals(25, GuidedScheduler.chunkSize(100, 4, 1));
        assertEquals(1, GuidedScheduler.chunkSize(3, 4, 1));
        assertEquals(3, GuidedScheduler.chunkSize(3, 4, 8), "nunca mayor que lo restante");
        assertEquals(8, GuidedScheduler.chunkSize(20, 4, 8), "respeta el minimo");
        // Secuencia completa: cubre exactamente n, con tamaños no crecientes.
        int remaining = 1000;
        int prev = Integer.MAX_VALUE;
        int total = 0;
        while (remaining > 0) {
            int c = GuidedScheduler.chunkSize(remaining, 8, 2);
            assertTrue(c >= 1 && c <= prev);
            prev = c;
            total += c;
            remaining -= c;
        }
        assertEquals(1000, total);
    }

    @Test
    void dynamicSchedulingDistributesWorkAmongWorkers() {
        // Con muchos tiles y varios hilos, cada tile tiene un único dueño y la suma cuadra.
        Scene scene = new Scene(new Camera(Vec3.ZERO, new Vec3(0, 0, -1), new Vec3(0, 1, 0), 60),
                List.of(), List.of(), new Vec3(0.5, 0.5, 0.5), Vec3.ZERO);
        RayTracer tracer = new RayTracer(scene, 0);
        TileGrid grid = new TileGrid(256, 256, 4);
        try (DynamicScheduler s = new DynamicScheduler(4, 2)) {
            RenderResult r = s.render(tracer, grid, new ImageBuffer(256, 256));
            long sum = r.workerStats().stream().mapToLong(st -> st.tiles()).sum();
            assertEquals(grid.size(), sum);
            for (int owner : r.tileOwner()) {
                assertTrue(owner >= 0 && owner < 4);
            }
            assertTrue(r.imbalance() >= 1.0 && r.imbalance() <= 4.0);
        }
    }

    @Test
    void schedulerIsReusableAndCloseIsIdempotent() {
        Scene scene = new Scene(new Camera(Vec3.ZERO, new Vec3(0, 0, -1), new Vec3(0, 1, 0), 60),
                List.of(), List.of(), new Vec3(0.5, 0.5, 0.5), Vec3.ZERO);
        RayTracer tracer = new RayTracer(scene, 0);
        TileGrid grid = new TileGrid(20, 20, 4);
        StaticScheduler s = StaticScheduler.cyclic(4, 2);
        assertEquals("static-cyclic", s.name());
        assertEquals(4, s.threads());
        for (int i = 0; i < 3; i++) {
            RenderResult r = s.render(tracer, grid, new ImageBuffer(20, 20));
            assertEquals(grid.size(), r.totals().tiles());
            assertTrue(r.renderNanos() > 0);
        }
        s.close();
        s.close();
        assertThrows(RuntimeException.class, () -> s.render(tracer, grid, new ImageBuffer(20, 20)),
                "un pool cerrado no debe aceptar trabajo");
    }
}
