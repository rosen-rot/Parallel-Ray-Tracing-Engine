package prte.scheduler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import prte.core.ImageBuffer;
import prte.renderer.RayTracer;
import prte.renderer.RenderStats;
import prte.renderer.TileGrid;

/**
 * Estrategia D (extensión): work stealing con un {@link ForkJoinPool} propio de paralelismo
 * {@code p} (nunca {@code commonPool}, D-010). Una {@link RecursiveAction} divide el rango de tiles
 * por la mitad hasta llegar a {@code grain} tiles o menos. Cada worker trabaja en su propia
 * deque, y los que quedan ociosos roban subtareas grandes a otros.
 *
 * <p>Los contadores se mantienen por hilo (se crean al primer uso). {@code workerStats} puede
 * tener menos de {@code p} elementos si algún hilo no llegó a trabajar, o <b>más</b> de {@code p}:
 * cuando un worker se bloquea en {@code join} esperando una subtarea robada, el pool puede activar
 * un hilo de compensación para mantener el paralelismo (observado en los tests; los hilos activos
 * simultáneos siguen siendo ~{@code p}).
 * Los hilos del {@code ForkJoinPool} se crean bajo demanda: el primer render incluye su creación,
 * y por eso el benchmark descarta las iteraciones de calentamiento.
 */
public final class ForkJoinScheduler implements RenderScheduler {

    private final int threads;
    private final int grain;
    private final ForkJoinPool pool;

    public ForkJoinScheduler(int threads, int grain) {
        if (threads < 1) {
            throw new IllegalArgumentException("threads debe ser >= 1: " + threads);
        }
        if (grain < 1) {
            throw new IllegalArgumentException("grain debe ser >= 1: " + grain);
        }
        this.threads = threads;
        this.grain = grain;
        this.pool = new ForkJoinPool(threads);
    }

    @Override
    public String name() {
        return "forkjoin";
    }

    @Override
    public int threads() {
        return threads;
    }

    public int grain() {
        return grain;
    }

    @Override
    public RenderResult render(RayTracer tracer, TileGrid grid, ImageBuffer out) {
        RenderScheduler.checkDimensions(grid, out);
        int[] tileOwner = new int[grid.size()];
        Arrays.fill(tileOwner, -1);
        Map<Thread, Worker> workers = new ConcurrentHashMap<>();
        AtomicInteger nextId = new AtomicInteger();

        long t0 = System.nanoTime();
        pool.invoke(new RenderRange(grain, 0, grid.size(), tracer, grid, out, tileOwner, workers, nextId));
        long elapsed = System.nanoTime() - t0;

        List<Worker> ordered = new ArrayList<>(workers.values());
        ordered.sort((a, b) -> Integer.compare(a.id, b.id));
        List<RenderStats> stats = new ArrayList<>(ordered.size());
        for (Worker w : ordered) {
            stats.add(w.stats);
        }
        return new RenderResult(name(), threads, elapsed, stats, tileOwner);
    }

    @Override
    public void close() {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /** Estado por hilo: solo lo modifica su propio hilo. */
    private static final class Worker {
        final int id;
        final RenderStats stats = new RenderStats();

        Worker(int id) {
            this.id = id;
        }
    }

    private static final class RenderRange extends RecursiveAction {
        private static final long serialVersionUID = 1L;

        private final int grain;
        private final int lo;
        private final int hi;
        private final transient RayTracer tracer;
        private final transient TileGrid grid;
        private final transient ImageBuffer out;
        private final transient int[] tileOwner;
        private final transient Map<Thread, Worker> workers;
        private final transient AtomicInteger nextId;

        RenderRange(int grain, int lo, int hi, RayTracer tracer, TileGrid grid, ImageBuffer out, int[] tileOwner,
                    Map<Thread, Worker> workers, AtomicInteger nextId) {
            this.grain = grain;
            this.lo = lo;
            this.hi = hi;
            this.tracer = tracer;
            this.grid = grid;
            this.out = out;
            this.tileOwner = tileOwner;
            this.workers = workers;
            this.nextId = nextId;
        }

        @Override
        protected void compute() {
            if (hi - lo <= grain) {
                Worker w = workers.computeIfAbsent(Thread.currentThread(), t -> new Worker(nextId.getAndIncrement()));
                long start = System.nanoTime();
                for (int i = lo; i < hi; i++) {
                    tracer.renderTile(grid.tile(i), out, w.stats);
                    tileOwner[i] = w.id;
                }
                w.stats.addBusyNanos(System.nanoTime() - start);
                return;
            }
            int mid = (lo + hi) >>> 1;
            invokeAll(new RenderRange(grain, lo, mid, tracer, grid, out, tileOwner, workers, nextId),
                    new RenderRange(grain, mid, hi, tracer, grid, out, tileOwner, workers, nextId));
        }
    }
}
