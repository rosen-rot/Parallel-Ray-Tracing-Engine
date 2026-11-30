package prte.benchmark;

import java.util.ArrayList;
import java.util.List;
import prte.core.ImageBuffer;
import prte.renderer.RayTracer;
import prte.renderer.TileGrid;
import prte.scheduler.RenderResult;
import prte.scheduler.RenderScheduler;

/**
 * Ejecuta {@code warmup} renders descartados y luego {@code reps} renders medidos sobre el mismo
 * planificador (el pool se reutiliza; su creación queda fuera de la medición, D-012). El buffer
 * de imagen se reutiliza entre repeticiones para no medir asignación de memoria.
 */
public final class BenchmarkRunner {

    /** Resultado de una serie de repeticiones. */
    public record Result(List<RenderResult> runs, Statistics timesMs, Statistics imbalance, ImageBuffer image) {

        public double[] timesMsArray() {
            return runs.stream().mapToDouble(r -> r.renderNanos() / 1e6).toArray();
        }
    }

    private BenchmarkRunner() {
    }

    public static Result run(RenderScheduler scheduler, RayTracer tracer, TileGrid grid, int warmup, int reps) {
        if (warmup < 0 || reps < 1) {
            throw new IllegalArgumentException("warmup >= 0 y reps >= 1: " + warmup + ", " + reps);
        }
        ImageBuffer image = new ImageBuffer(grid.width(), grid.height());
        for (int i = 0; i < warmup; i++) {
            scheduler.render(tracer, grid, image);
        }
        List<RenderResult> runs = new ArrayList<>(reps);
        for (int i = 0; i < reps; i++) {
            runs.add(scheduler.render(tracer, grid, image));
        }
        double[] times = runs.stream().mapToDouble(r -> r.renderNanos() / 1e6).toArray();
        double[] imbalance = runs.stream().mapToDouble(RenderResult::imbalance).toArray();
        return new Result(runs, Statistics.of(times), Statistics.of(imbalance), image);
    }
}
