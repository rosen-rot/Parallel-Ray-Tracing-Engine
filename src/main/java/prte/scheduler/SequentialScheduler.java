package prte.scheduler;

import java.util.List;
import prte.core.ImageBuffer;
import prte.renderer.RayTracer;
import prte.renderer.RenderStats;
import prte.renderer.Tile;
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
        for (Tile tile : grid.tiles()) {
            tracer.renderTile(tile, out, stats);
        }
        long elapsed = System.nanoTime() - t0;
        return new RenderResult(name(), 1, elapsed, List.of(stats));
    }
}
