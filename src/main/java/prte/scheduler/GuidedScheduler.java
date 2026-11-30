package prte.scheduler;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Estrategia E (opcional): planificación guiada. Como la dinámica, pero el tamaño de cada chunk
 * es proporcional al trabajo pendiente: {@code max(minChunk, ceil(restantes / p))}. Los primeros
 * chunks son grandes (poca coordinación) y los últimos pequeños (buen balance al final). Es
 * equivalente a {@code schedule(guided, minChunk)} de OpenMP, que no existe de forma nativa en Java.
 *
 * <p>La reserva usa un bucle CAS, porque el tamaño depende del valor leído del contador.
 */
public final class GuidedScheduler extends PoolScheduler {

    private final int minChunk;

    public GuidedScheduler(int threads, int minChunk) {
        super(threads, "prte-guided");
        if (minChunk < 1) {
            throw new IllegalArgumentException("minChunk debe ser >= 1: " + minChunk);
        }
        this.minChunk = minChunk;
    }

    @Override
    public String name() {
        return "guided";
    }

    public int minChunk() {
        return minChunk;
    }

    @Override
    protected TileIterator[] plan(int tileCount) {
        AtomicInteger nextFree = new AtomicInteger();
        int p = threads();
        TileIterator[] its = new TileIterator[p];
        for (int w = 0; w < p; w++) {
            its[w] = new TileIterator() {
                private int pos;
                private int end;

                @Override
                public int next() {
                    if (pos < end) {
                        return pos++;
                    }
                    while (true) {
                        int start = nextFree.get();
                        if (start >= tileCount) {
                            return -1;
                        }
                        int size = chunkSize(tileCount - start, p, minChunk);
                        if (nextFree.compareAndSet(start, start + size)) {
                            pos = start;
                            end = start + size;
                            return pos++;
                        }
                    }
                }
            };
        }
        return its;
    }

    /** Tamaño del siguiente chunk dados los tiles restantes (nunca mayor que {@code remaining}). */
    static int chunkSize(int remaining, int threads, int minChunk) {
        int proportional = (remaining + threads - 1) / threads;
        return Math.min(remaining, Math.max(minChunk, proportional));
    }
}
