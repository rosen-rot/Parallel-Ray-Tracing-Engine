package prte.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import prte.core.Camera;
import prte.core.Light;
import prte.core.Material;
import prte.core.Scene;
import prte.core.Sphere;
import prte.core.Vec3;
import prte.renderer.RayTracer;
import prte.renderer.TileGrid;
import prte.scheduler.DynamicScheduler;
import prte.scheduler.RenderScheduler;

class BenchmarkTest {

    private static final double EPS = 1e-9;

    @Test
    void statisticsOddAndEven() {
        Statistics s = Statistics.of(new double[] {5, 1, 3});
        assertEquals(3, s.n());
        assertEquals(3.0, s.mean(), EPS);
        assertEquals(3.0, s.median(), EPS);
        assertEquals(2.0, s.stddev(), EPS); // muestral: sqrt(((2)^2+0+(2)^2)/2)
        assertEquals(1.0, s.min(), EPS);
        assertEquals(5.0, s.max(), EPS);

        Statistics e = Statistics.of(new double[] {4, 1, 3, 2});
        assertEquals(2.5, e.median(), EPS);
        assertEquals(0.0, Statistics.of(new double[] {7}).stddev(), EPS);
        assertThrows(IllegalArgumentException.class, () -> Statistics.of(new double[0]));
    }

    @Test
    void runnerMeasuresRequestedRepetitionsAndCsvIsWritten(@TempDir Path dir) throws IOException {
        Material m = new Material(new Vec3(0.8, 0.2, 0.2), 0.9, 0.3, 16, 0.2);
        Scene scene = new Scene(new Camera(new Vec3(0, 0, 3), Vec3.ZERO, new Vec3(0, 1, 0), 50),
                List.of(new Sphere(Vec3.ZERO, 1, m)), List.of(new Light(new Vec3(2, 3, 4), new Vec3(1, 1, 1))),
                new Vec3(0.1, 0.1, 0.2), new Vec3(0.05, 0.05, 0.05));
        RayTracer tracer = new RayTracer(scene, 2);
        TileGrid grid = new TileGrid(48, 32, 8);

        BenchmarkRunner.Result r;
        try (RenderScheduler s = new DynamicScheduler(3, 1)) {
            r = BenchmarkRunner.run(s, tracer, grid, 2, 4);
        }
        assertEquals(4, r.runs().size());
        assertEquals(4, r.timesMs().n());
        assertTrue(r.timesMs().min() > 0);
        assertTrue(r.imbalance().min() >= 1.0);

        Path csv = dir.resolve("out/results.csv");
        CsvExporter.Config c = new CsvExporter.Config("test", 48, 32, 2, 8, "dynamic", 3, 1, 2, 4, 0);
        CsvExporter.append(csv, c, r);
        CsvExporter.append(csv, c, r);
        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8);
        assertEquals(3, lines.size(), "encabezado + 2 filas");
        assertEquals(String.join(",", CsvExporter.HEADER), lines.get(0));
        String[] cols = lines.get(1).split(",", -1);
        assertEquals(CsvExporter.HEADER.size(), cols.length);
        assertEquals("dynamic", cols[CsvExporter.HEADER.indexOf("strategy")]);
        assertEquals(4, cols[CsvExporter.HEADER.indexOf("times_ms")].split(";").length);
        assertEquals("1536", cols[CsvExporter.HEADER.indexOf("pixels")]);

        // Un CSV con otro encabezado no se mezcla.
        Path old = dir.resolve("old.csv");
        Files.writeString(old, "a,b,c\n1,2,3\n");
        assertThrows(IOException.class, () -> CsvExporter.append(old, c, r));
    }

    @Test
    void runnerRejectsInvalidArguments() {
        Scene scene = new Scene(new Camera(new Vec3(0, 0, 3), Vec3.ZERO, new Vec3(0, 1, 0), 50),
                List.of(), List.of(), Vec3.ZERO, Vec3.ZERO);
        RayTracer tracer = new RayTracer(scene, 0);
        TileGrid grid = new TileGrid(8, 8, 4);
        try (RenderScheduler s = new DynamicScheduler(1, 1)) {
            assertThrows(IllegalArgumentException.class, () -> BenchmarkRunner.run(s, tracer, grid, -1, 1));
            assertThrows(IllegalArgumentException.class, () -> BenchmarkRunner.run(s, tracer, grid, 0, 0));
            assertThrows(IllegalArgumentException.class, () -> BenchmarkRunner.run(s, tracer, grid, 0, 1, -1));
            assertEquals(2, BenchmarkRunner.run(s, tracer, grid, 0, 2, 1).runs().size());
        }
    }
}
