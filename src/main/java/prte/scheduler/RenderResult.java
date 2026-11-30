package prte.scheduler;

import java.util.List;
import prte.renderer.RenderStats;

/**
 * Resultado de un render.
 *
 * @param renderNanos tiempo de render medido con {@link System#nanoTime()}, sin incluir la
 *                    creación del pool, la carga de escena ni la escritura del PNG
 * @param workerStats contadores por worker (uno por worker que participó)
 * @param tileOwner   {@code tileOwner[i]} = worker que renderizó el tile {@code i}. El arreglo no
 *                    se copia por su tamaño; no debe modificarse
 */
public record RenderResult(String strategy, int threads, long renderNanos, List<RenderStats> workerStats,
                           int[] tileOwner) {

    public RenderResult {
        workerStats = List.copyOf(workerStats);
    }

    /** Suma de los contadores de todos los workers. */
    public RenderStats totals() {
        RenderStats total = new RenderStats();
        workerStats.forEach(total::merge);
        return total;
    }

    /**
     * Factor de desbalance: max(tiempo ocupado) / media(tiempo ocupado) sobre
     * {@code max(threads, workerStats.size())} workers. Los workers que no trabajaron cuentan con 0.
     * Vale 1.0 con balance perfecto y {@code threads} si un único worker hizo todo. (ForkJoin puede
     * registrar más hilos que {@code threads} por los hilos de compensación.)
     */
    public double imbalance() {
        long max = 0;
        long sum = 0;
        for (RenderStats s : workerStats) {
            max = Math.max(max, s.busyNanos());
            sum += s.busyNanos();
        }
        if (sum == 0) {
            return 1.0;
        }
        double mean = (double) sum / Math.max(threads, workerStats.size());
        return max / mean;
    }
}
