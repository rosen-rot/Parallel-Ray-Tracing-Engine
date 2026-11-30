package prte.scheduler;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Estrategia C: planificación dinámica. Los workers comparten un contador atómico con el índice
 * del siguiente tile libre. Cuando un worker termina su chunk actual, reserva los
 * {@code chunk} tiles siguientes con un único {@code getAndAdd} (equivalente a
 * {@code schedule(dynamic, chunk)} de OpenMP).
 *
 * <p>Costo de coordinación: una operación atómica por chunk, sobre una variable compartida por
 * todos los workers. Un chunk menor mejora el balance, pero aumenta la contención.
 */
public final class DynamicScheduler extends PoolScheduler {

    private final int chunk;

    public DynamicScheduler(int threads, int chunk) {
        super(threads, "prte-dynamic");
        if (chunk < 1) {
            throw new IllegalArgumentException("chunk debe ser >= 1: " + chunk);
        }
        this.chunk = chunk;
    }

    @Override
    public String name() {
        return "dynamic";
    }

    public int chunk() {
        return chunk;
    }

    @Override
    protected TileIterator[] plan(int tileCount) {
        AtomicInteger nextFree = new AtomicInteger();
        TileIterator[] its = new TileIterator[threads()];
        for (int w = 0; w < its.length; w++) {
            its[w] = new TileIterator() {
                private int pos;
                private int end;

                @Override
                public int next() {
                    if (pos < end) {
                        return pos++;
                    }
                    int start = nextFree.getAndAdd(chunk);
                    if (start >= tileCount) {
                        return -1;
                    }
                    pos = start;
                    end = Math.min(start + chunk, tileCount);
                    return pos++;
                }
            };
        }
        return its;
    }
}
