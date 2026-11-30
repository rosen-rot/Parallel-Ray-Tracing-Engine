package prte.scheduler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import prte.core.ImageBuffer;
import prte.renderer.RayTracer;
import prte.renderer.RenderStats;
import prte.renderer.TileGrid;

/**
 * Base de las estrategias con pool fijo de {@code p} hilos (estática, dinámica, guided).
 *
 * <p>El pool se crea con sus hilos ya arrancados en el constructor (fuera del tiempo medido) y
 * se libera en {@link #close()}. En cada render se lanza un worker por hilo. Todos ejecutan el
 * mismo bucle y lo único que cambia entre estrategias es <b>cómo obtiene cada worker su siguiente
 * tile</b>, definido por {@link #plan}.
 *
 * <p>Visibilidad: {@code invokeAll} + {@link Future#get()} establecen <i>happens-before</i>
 * entre las escrituras de los workers (buffer, {@code tileOwner}, contadores) y el hilo llamador.
 */
abstract class PoolScheduler implements RenderScheduler {

    /** Fuente de tiles de un worker. Cada instancia la usa un único hilo. */
    interface TileIterator {
        /** Índice del siguiente tile a renderizar, o -1 si no queda trabajo. */
        int next();
    }

    private final int threads;
    private final ThreadPoolExecutor pool;

    PoolScheduler(int threads, String threadPrefix) {
        if (threads < 1) {
            throw new IllegalArgumentException("threads debe ser >= 1: " + threads);
        }
        this.threads = threads;
        this.pool = new ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(), namedDaemonThreads(threadPrefix));
        pool.prestartAllCoreThreads();
    }

    /**
     * Prepara un render de {@code tileCount} tiles y devuelve un iterador por worker
     * ({@code threads()} elementos). Se ejecuta dentro del tiempo medido: el costo de planificar
     * forma parte del overhead de la estrategia.
     */
    protected abstract TileIterator[] plan(int tileCount);

    @Override
    public final RenderResult render(RayTracer tracer, TileGrid grid, ImageBuffer out) {
        RenderScheduler.checkDimensions(grid, out);
        int[] tileOwner = new int[grid.size()];
        Arrays.fill(tileOwner, -1);

        long t0 = System.nanoTime();
        TileIterator[] iterators = plan(grid.size());
        if (iterators.length != threads) {
            throw new IllegalStateException("se esperaban " + threads + " iteradores, hay " + iterators.length);
        }
        List<Callable<RenderStats>> workers = new ArrayList<>(threads);
        for (int w = 0; w < threads; w++) {
            final int worker = w;
            final TileIterator it = iterators[w];
            workers.add(() -> {
                RenderStats stats = new RenderStats();
                long start = System.nanoTime();
                for (int i = it.next(); i >= 0; i = it.next()) {
                    tracer.renderTile(grid.tile(i), out, stats);
                    tileOwner[i] = worker;
                }
                stats.addBusyNanos(System.nanoTime() - start);
                return stats;
            });
        }
        List<RenderStats> stats = new ArrayList<>(threads);
        try {
            for (Future<RenderStats> f : pool.invokeAll(workers)) {
                stats.add(f.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("render interrumpido", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("un worker fallo durante el render", e.getCause());
        }
        long elapsed = System.nanoTime() - t0;
        return new RenderResult(name(), threads, elapsed, stats, tileOwner);
    }

    @Override
    public final int threads() {
        return threads;
    }

    /** Libera el pool. Idempotente. */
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

    static ThreadFactory namedDaemonThreads(String prefix) {
        AtomicInteger counter = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, prefix + "-" + counter.getAndIncrement());
            t.setDaemon(true);
            return t;
        };
    }
}
