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
        return run(scheduler, tracer, grid, warmup, reps, 0);
    }

    /**
     * @param cooldownMs pausa antes de cada repetición medida (fuera del tiempo medido). Permite
     *                   que la CPU recupere su presupuesto de potencia cuando la plataforma reduce
     *                   la frecuencia bajo carga sostenida en todos los núcleos (D-028). 0 = sin pausa
     */
    public static Result run(RenderScheduler scheduler, RayTracer tracer, TileGrid grid, int warmup, int reps,
                             long cooldownMs) {
        if (warmup < 0 || reps < 1 || cooldownMs < 0) {
            throw new IllegalArgumentException("warmup >= 0, reps >= 1, cooldown >= 0: "
                    + warmup + ", " + reps + ", " + cooldownMs);
        }
        ImageBuffer image = new ImageBuffer(grid.width(), grid.height());
        for (int i = 0; i < warmup; i++) {
            scheduler.render(tracer, grid, image);
        }
        List<RenderResult> runs = new ArrayList<>(reps);
        for (int i = 0; i < reps; i++) {
            pause(cooldownMs);
            runs.add(scheduler.render(tracer, grid, image));
        }
        double[] times = runs.stream().mapToDouble(r -> r.renderNanos() / 1e6).toArray();
        double[] imbalance = runs.stream().mapToDouble(RenderResult::imbalance).toArray();
        return new Result(runs, Statistics.of(times), Statistics.of(imbalance), image);
    }

    private static void pause(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("benchmark interrumpido", e);
        }
    }
}
