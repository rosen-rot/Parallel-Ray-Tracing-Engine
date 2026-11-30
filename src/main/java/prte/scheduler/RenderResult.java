package prte.scheduler;

import java.util.List;
import prte.renderer.RenderStats;

/**
 * Resultado de un render.
 *
 * @param renderNanos tiempo de render medido con {@link System#nanoTime()}, sin incluir la
 *                    creación del pool, la carga de escena ni la escritura del PNG
 * @param workerStats un elemento por worker
 */
public record RenderResult(String strategy, int threads, long renderNanos, List<RenderStats> workerStats) {

    public RenderResult {
        workerStats = List.copyOf(workerStats);
    }

    /** Suma de los contadores de todos los workers. */
    public RenderStats totals() {
        RenderStats total = new RenderStats();
        workerStats.forEach(total::merge);
        return total;
    }
}
