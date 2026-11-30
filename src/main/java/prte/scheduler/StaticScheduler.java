package prte.scheduler;

import java.util.ArrayList;
import java.util.List;

/**
 * Estrategia B: planificación estática. Los tiles se asignan a los workers <b>antes</b> de
 * empezar a renderizar, y cada worker procesa solo su lista fija, sin coordinación posterior.
 *
 * <ul>
 *   <li><b>Bloques</b> ({@link #block}): el worker {@code w} recibe un rango contiguo de
 *       ~{@code n/p} tiles (como {@code schedule(static)} de OpenMP).</li>
 *   <li><b>Cíclico</b> ({@link #cyclic}): los tiles se agrupan en chunks de {@code chunk} tiles y
 *       el chunk {@code k} va al worker {@code k mod p} (como {@code schedule(static, chunk)}).</li>
 * </ul>
 */
public final class StaticScheduler extends PoolScheduler {

    /** Valor de {@link #chunk()} en el modo por bloques. */
    public static final int BLOCK = 0;

    private final int chunk;

    private StaticScheduler(int threads, int chunk) {
        super(threads, "prte-static");
        this.chunk = chunk;
    }

    /** Reparto en {@code threads} bloques contiguos. */
    public static StaticScheduler block(int threads) {
        return new StaticScheduler(threads, BLOCK);
    }

    /** Reparto cíclico en chunks de {@code chunk} tiles. */
    public static StaticScheduler cyclic(int threads, int chunk) {
        if (chunk < 1) {
            throw new IllegalArgumentException("chunk debe ser >= 1: " + chunk);
        }
        return new StaticScheduler(threads, chunk);
    }

    @Override
    public String name() {
        return chunk == BLOCK ? "static-block" : "static-cyclic";
    }

    /** Tamaño de chunk, o {@link #BLOCK}. */
    public int chunk() {
        return chunk;
    }

    @Override
    protected TileIterator[] plan(int tileCount) {
        int[][] assignment = partition(tileCount, threads(), chunk);
        TileIterator[] its = new TileIterator[assignment.length];
        for (int w = 0; w < assignment.length; w++) {
            int[] tiles = assignment[w];
            its[w] = new TileIterator() {
                private int pos;

                @Override
                public int next() {
                    return pos < tiles.length ? tiles[pos++] : -1;
                }
            };
        }
        return its;
    }

    /**
     * Asignación de índices de tile a workers. {@code result[w]} son los tiles del worker
     * {@code w}, en orden creciente. Cada índice en [0, tileCount) aparece exactamente una vez.
     *
     * @param chunk {@link #BLOCK} o tamaño de chunk &gt;= 1
     */
    static int[][] partition(int tileCount, int workers, int chunk) {
        int[][] result = new int[workers][];
        if (chunk == BLOCK) {
            for (int w = 0; w < workers; w++) {
                int start = (int) ((long) w * tileCount / workers);
                int end = (int) ((long) (w + 1) * tileCount / workers);
                result[w] = new int[end - start];
                for (int i = start; i < end; i++) {
                    result[w][i - start] = i;
                }
            }
            return result;
        }
        List<List<Integer>> lists = new ArrayList<>(workers);
        for (int w = 0; w < workers; w++) {
            lists.add(new ArrayList<>());
        }
        for (int start = 0, k = 0; start < tileCount; start += chunk, k++) {
            List<Integer> target = lists.get(k % workers);
            for (int i = start; i < Math.min(start + chunk, tileCount); i++) {
                target.add(i);
            }
        }
        for (int w = 0; w < workers; w++) {
            result[w] = lists.get(w).stream().mapToInt(Integer::intValue).toArray();
        }
        return result;
    }
}
