package prte.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import prte.core.ImageBuffer;
import prte.io.SceneLoader;
import prte.renderer.RayTracer;
import prte.renderer.RenderStats;
import prte.renderer.TileGrid;

/**
 * Criterio de consistencia (D-014): toda estrategia paralela debe producir un buffer idéntico bit
 * a bit al secuencial, y el mismo trabajo total (los conteos de rayos son deterministas).
 * Cada configuración se repite varias veces para exponer carreras intermitentes.
 */
class ParallelConsistencyTest {

    private static final int REPETITIONS = 3;
    private static final int[] THREADS = {1, 2, 3, 4, 8, 16};

    /** Dimensiones no múltiplos del tile, para incluir tiles de borde. */
    private static final int WIDTH = 97;
    private static final int HEIGHT = 61;
    private static final int TILE = 8;

    private static RayTracer tracer;
    private static TileGrid grid;
    private static ImageBuffer reference;
    private static RenderStats referenceStats;

    @BeforeAll
    static void renderReference() throws IOException {
        tracer = new RayTracer(SceneLoader.load(Path.of("scenes", "basic.scene")), 5);
        grid = new TileGrid(WIDTH, HEIGHT, TILE);
        reference = new ImageBuffer(WIDTH, HEIGHT);
        referenceStats = new SequentialScheduler().render(tracer, grid, reference).totals();
    }

    @TestFactory
    List<DynamicTest> staticBlockMatchesSequential() {
        return testsFor("static-block", StaticScheduler::block);
    }

    @TestFactory
    List<DynamicTest> staticCyclicMatchesSequential() {
        List<DynamicTest> tests = new ArrayList<>();
        for (int chunk : new int[] {1, 3, 8, 1000}) {
            tests.addAll(testsFor("static-cyclic chunk=" + chunk, p -> StaticScheduler.cyclic(p, chunk)));
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> dynamicMatchesSequential() {
        List<DynamicTest> tests = new ArrayList<>();
        for (int chunk : new int[] {1, 4, 32}) {
            tests.addAll(testsFor("dynamic chunk=" + chunk, p -> new DynamicScheduler(p, chunk)));
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> guidedMatchesSequential() {
        List<DynamicTest> tests = new ArrayList<>();
        for (int chunk : new int[] {1, 4}) {
            tests.addAll(testsFor("guided min=" + chunk, p -> new GuidedScheduler(p, chunk)));
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> forkJoinMatchesSequential() {
        List<DynamicTest> tests = new ArrayList<>();
        for (int grain : new int[] {1, 8}) {
            tests.addAll(testsFor("forkjoin grain=" + grain, p -> new ForkJoinScheduler(p, grain)));
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> moreThreadsThanTiles() {
        // 2x2 tiles = 4 tiles con 16 hilos: varios workers quedan sin trabajo.
        List<IntFunction<RenderScheduler>> factories = List.of(StaticScheduler::block,
                p -> new DynamicScheduler(p, 1), p -> new GuidedScheduler(p, 1), p -> new ForkJoinScheduler(p, 1));
        List<String> names = List.of("static-block", "dynamic", "guided", "forkjoin");
        List<DynamicTest> tests = new ArrayList<>();
        for (int k = 0; k < factories.size(); k++) {
            IntFunction<RenderScheduler> f = factories.get(k);
            tests.add(DynamicTest.dynamicTest("16 hilos, 4 tiles: " + names.get(k), () -> {
                TileGrid small = new TileGrid(16, 16, 8);
                ImageBuffer ref = new ImageBuffer(16, 16);
                new SequentialScheduler().render(tracer, small, ref);
                try (RenderScheduler s = f.apply(16)) {
                    ImageBuffer out = new ImageBuffer(16, 16);
                    RenderResult r = s.render(tracer, small, out);
                    assertTrue(out.contentEquals(ref));
                    assertEquals(4, r.totals().tiles());
                    assertTrue(r.workerStats().size() >= 1);
                }
            }));
        }
        return tests;
    }

    private static List<DynamicTest> testsFor(String label, IntFunction<RenderScheduler> factory) {
        List<DynamicTest> tests = new ArrayList<>();
        for (int p : THREADS) {
            tests.add(DynamicTest.dynamicTest(label + ", " + p + " hilos", () -> {
                try (RenderScheduler s = factory.apply(p)) {
                    for (int rep = 0; rep < REPETITIONS; rep++) {
                        ImageBuffer out = new ImageBuffer(WIDTH, HEIGHT);
                        RenderResult r = s.render(tracer, grid, out);
                        assertTrue(out.contentEquals(reference),
                                label + ", " + p + " hilos, repeticion " + rep + ": imagen distinta a la secuencial");
                        assertSameWork(r, p);
                    }
                }
            }));
        }
        return tests;
    }

    private static void assertSameWork(RenderResult r, int p) {
        RenderStats t = r.totals();
        assertEquals(p, r.threads());
        // Pools fijos: exactamente p workers. ForkJoin: los hilos que participaron, que pueden ser
        // menos que p o más (hilos de compensación al bloquearse en join).
        if (r.strategy().equals("forkjoin")) {
            assertTrue(r.workerStats().size() >= 1);
        } else {
            assertEquals(p, r.workerStats().size());
        }
        int workers = r.workerStats().size();
        for (int owner : r.tileOwner()) {
            assertTrue(owner >= 0 && owner < workers, "tile sin dueno valido: " + owner);
        }
        long[] tilesPerWorker = new long[workers];
        for (int owner : r.tileOwner()) {
            tilesPerWorker[owner]++;
        }
        for (int w = 0; w < workers; w++) {
            assertEquals(r.workerStats().get(w).tiles(), tilesPerWorker[w], "tileOwner incoherente con los contadores");
        }
        assertEquals(grid.size(), t.tiles());
        assertEquals(referenceStats.pixels(), t.pixels());
        assertEquals(referenceStats.primaryRays(), t.primaryRays());
        assertEquals(referenceStats.shadowRays(), t.shadowRays());
        assertEquals(referenceStats.reflectionRays(), t.reflectionRays());
    }
}
