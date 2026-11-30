package prte.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Verificación del entorno (Fase 0): informa los procesadores disponibles y comprueba que un
 * {@link ExecutorService} de tamaño configurable ejecuta tareas en varios hilos.
 *
 * <p>No forma parte del motor. Se mantiene como diagnóstico rápido del entorno de ejecución.
 */
public final class EnvironmentCheck {

    /** Resultado de una prueba del pool. */
    public record ProbeResult(int poolSize, int tasks, int completedTasks, Set<String> threadNames) {
    }

    private EnvironmentCheck() {
    }

    /**
     * Ejecuta {@code tasks} tareas en un pool fijo de {@code poolSize} hilos y registra qué hilos
     * las ejecutaron.
     *
     * @throws IllegalArgumentException si {@code poolSize} o {@code tasks} no son positivos
     */
    public static ProbeResult runProbe(int poolSize, int tasks) throws InterruptedException {
        if (poolSize < 1) {
            throw new IllegalArgumentException("poolSize debe ser >= 1, recibido: " + poolSize);
        }
        if (tasks < 1) {
            throw new IllegalArgumentException("tasks debe ser >= 1, recibido: " + tasks);
        }

        Set<String> threadNames = ConcurrentHashMap.newKeySet();
        List<Callable<Long>> work = new ArrayList<>(tasks);
        for (int i = 0; i < tasks; i++) {
            final long seed = i;
            work.add(() -> {
                threadNames.add(Thread.currentThread().getName());
                return busyWork(seed);
            });
        }

        ExecutorService pool = Executors.newFixedThreadPool(poolSize);
        int completed = 0;
        try {
            for (Future<Long> f : pool.invokeAll(work)) {
                try {
                    f.get();
                    completed++;
                } catch (ExecutionException e) {
                    throw new IllegalStateException("Una tarea de prueba falló", e.getCause());
                }
            }
        } finally {
            pool.shutdown();
            if (!pool.awaitTermination(10, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        }
        return new ProbeResult(poolSize, tasks, completed, Set.copyOf(threadNames));
    }

    /** Carga de CPU breve para que las tareas no terminen antes de que arranquen otros hilos. */
    private static long busyWork(long seed) {
        long x = seed + 1;
        for (int i = 0; i < 2_000_000; i++) {
            x = x * 6364136223846793005L + 1442695040888963407L;
        }
        return x;
    }

    /** Imprime información del entorno y el resultado de la prueba del pool. */
    public static void printReport(int poolSize) throws InterruptedException {
        Runtime rt = Runtime.getRuntime();
        System.out.println("PRTE - verificacion de entorno");
        System.out.println("  Java              : " + System.getProperty("java.version")
                + " (" + System.getProperty("java.vendor") + ")");
        System.out.println("  JVM               : " + System.getProperty("java.vm.name"));
        System.out.println("  SO                : " + System.getProperty("os.name")
                + " " + System.getProperty("os.arch"));
        System.out.println("  Procesadores (JVM): " + rt.availableProcessors());
        System.out.println("  Memoria max (MiB) : " + rt.maxMemory() / (1024 * 1024));

        int tasks = poolSize * 4;
        long t0 = System.nanoTime();
        ProbeResult r = runProbe(poolSize, tasks);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000;

        System.out.println("  Prueba de pool    : " + r.completedTasks() + "/" + r.tasks()
                + " tareas completadas con pool de " + r.poolSize() + " hilos");
        System.out.println("  Hilos distintos   : " + r.threadNames().size()
                + " (tiempo " + elapsedMs + " ms, incluye creacion del pool; no es un benchmark)");
    }
}
