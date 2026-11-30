package prte.scheduler;

import java.util.List;
import prte.core.ImageBuffer;
import prte.renderer.RayTracer;
import prte.renderer.RenderStats;
import prte.renderer.TileGrid;

/** Estrategia A: el hilo llamador renderiza todos los tiles en orden. Es la referencia (T_s). */
public final class SequentialScheduler implements RenderScheduler {

    @Override
    public String name() {
        return "sequential";
    }

    @Override
    public int threads() {
        return 1;
    }

    @Override
    public RenderResult render(RayTracer tracer, TileGrid grid, ImageBuffer out) {
        RenderScheduler.checkDimensions(grid, out);
        RenderStats stats = new RenderStats();
        long t0 = System.nanoTime();
        for (int i = 0; i < grid.size(); i++) {
            tracer.renderTile(grid.tile(i), out, stats);
        }
        long elapsed = System.nanoTime() - t0;
        stats.addBusyNanos(elapsed);
        return new RenderResult(name(), 1, elapsed, List.of(stats), new int[grid.size()]);
    }
}
