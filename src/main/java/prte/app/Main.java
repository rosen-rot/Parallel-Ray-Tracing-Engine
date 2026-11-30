package prte.app;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.Locale;
import prte.benchmark.BenchmarkRunner;
import prte.benchmark.CsvExporter;
import prte.benchmark.Statistics;
import prte.core.ImageBuffer;
import prte.core.Scene;
import prte.io.PngWriter;
import prte.io.SceneLoader;
import prte.renderer.RayTracer;
import prte.renderer.RenderStats;
import prte.renderer.TileGrid;
import prte.renderer.TileMap;
import prte.scheduler.DynamicScheduler;
import prte.scheduler.ForkJoinScheduler;
import prte.scheduler.GuidedScheduler;
import prte.scheduler.RenderResult;
import prte.scheduler.RenderScheduler;
import prte.scheduler.SequentialScheduler;
import prte.scheduler.StaticScheduler;

/** Punto de entrada de PRTE. Ver {@link CliOptions#USAGE}. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws InterruptedException {
        System.setProperty("java.awt.headless", "true");
        CliOptions opts;
        try {
            opts = CliOptions.parse(args, Runtime.getRuntime().availableProcessors());
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println(CliOptions.USAGE);
            System.exit(2);
            return;
        }

        try {
            switch (opts.command()) {
                case HELP -> System.out.println(CliOptions.USAGE);
                case ENV -> EnvironmentCheck.printReport(opts.threads());
                case RENDER -> render(opts);
                case BENCH -> {
                    if (!bench(opts)) {
                        System.exit(3);
                    }
                }
            }
        } catch (NoSuchFileException e) {
            System.err.println("Error: no existe el archivo " + e.getFile());
            System.exit(1);
        } catch (IOException | SceneLoader.SceneFormatException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Crea el planificador indicado por las opciones. */
    static RenderScheduler createScheduler(CliOptions o) {
        int p = o.threads();
        int c = o.effectiveChunk();
        return switch (o.strategy()) {
            case SEQUENTIAL -> new SequentialScheduler();
            case STATIC -> c == CliOptions.NO_CHUNK ? StaticScheduler.block(p) : StaticScheduler.cyclic(p, c);
            case DYNAMIC -> new DynamicScheduler(p, c);
            case GUIDED -> new GuidedScheduler(p, c);
            case FORKJOIN -> new ForkJoinScheduler(p, c);
        };
    }

    private static void render(CliOptions o) throws IOException {
        long tLoad = System.nanoTime();
        Scene scene = SceneLoader.load(o.scene());
        long loadNanos = System.nanoTime() - tLoad;

        RayTracer tracer = new RayTracer(scene, o.maxDepth());
        TileGrid grid = new TileGrid(o.width(), o.height(), o.tileSize());
        ImageBuffer image = new ImageBuffer(o.width(), o.height());

        RenderResult result;
        try (RenderScheduler scheduler = createScheduler(o)) {
            result = scheduler.render(tracer, grid, image);
        }

        long tWrite = System.nanoTime();
        PngWriter.write(image, o.out());
        if (o.tileMap() != null) {
            int workers = Math.max(result.threads(), result.workerStats().size());
            PngWriter.write(TileMap.render(image, grid, result.tileOwner(), workers), o.tileMap());
        }
        long writeNanos = System.nanoTime() - tWrite;

        printHeader(o, scene, grid);
        RenderStats s = result.totals();
        double pixels = (double) o.width() * o.height();
        System.out.printf(Locale.ROOT, "Render      : %.1f ms  (%.2f Mpx/s)  [ejecucion unica, sin calentamiento: no es un benchmark]%n",
                result.renderNanos() / 1e6, pixels / (result.renderNanos() / 1e9) / 1e6);
        System.out.printf(Locale.ROOT, "Rayos       : %d primarios, %d sombra, %d reflexion (total %d)%n",
                s.primaryRays(), s.shadowRays(), s.reflectionRays(), s.totalRays());
        printWorkers(result);
        System.out.printf(Locale.ROOT, "Carga/PNG   : %.1f ms / %.1f ms (fuera del tiempo de render)%n",
                loadNanos / 1e6, writeNanos / 1e6);
        System.out.println("Imagen      : " + o.out().toAbsolutePath().normalize());
        if (o.tileMap() != null) {
            System.out.println("Mapa tiles  : " + o.tileMap().toAbsolutePath().normalize());
        }
    }

    /** @return {@code false} si la verificación de consistencia falló */
    private static boolean bench(CliOptions o) throws IOException {
        Scene scene = SceneLoader.load(o.scene());
        RayTracer tracer = new RayTracer(scene, o.maxDepth());
        TileGrid grid = new TileGrid(o.width(), o.height(), o.tileSize());

        BenchmarkRunner.Result r;
        String strategyName;
        try (RenderScheduler scheduler = createScheduler(o)) {
            strategyName = scheduler.name();
            r = BenchmarkRunner.run(scheduler, tracer, grid, o.warmup(), o.reps(), o.cooldownMs());
        }

        printHeader(o, scene, grid);
        Statistics t = r.timesMs();
        System.out.printf(Locale.ROOT, "Repeticiones: %d medidas tras %d de calentamiento%s%n", o.reps(), o.warmup(),
                o.cooldownMs() > 0 ? ", pausa " + o.cooldownMs() + " ms entre repeticiones" : "");
        System.out.printf(Locale.ROOT, "Tiempo (ms) : mediana %.2f | media %.2f | desv %.2f (CV %.1f%%) | min %.2f | max %.2f%n",
                t.median(), t.mean(), t.stddev(), 100 * t.cv(), t.min(), t.max());
        System.out.printf(Locale.ROOT, "Throughput  : %.2f Mpx/s (mediana)%n",
                (double) o.width() * o.height() / (t.median() / 1e3) / 1e6);
        System.out.printf(Locale.ROOT, "Desbalance  : mediana %.3f | max %.3f  (max/media del tiempo ocupado)%n",
                r.imbalance().median(), r.imbalance().max());
        printWorkers(r.runs().get(r.runs().size() - 1));

        boolean ok = true;
        if (o.verify()) {
            ImageBuffer ref = new ImageBuffer(o.width(), o.height());
            new SequentialScheduler().render(tracer, grid, ref);
            ok = ref.contentEquals(r.image());
            System.out.println("Verificacion: " + (ok ? "OK, imagen identica a la secuencial (bit a bit)"
                    : "FALLO, la imagen difiere de la secuencial"));
        }
        if (o.csv() != null) {
            CsvExporter.append(o.csv(), new CsvExporter.Config(
                    o.scene().getFileName().toString().replaceFirst("\\.scene$", ""),
                    o.width(), o.height(), o.maxDepth(), o.tileSize(), strategyName,
                    o.threads(), o.effectiveChunk(), o.warmup(), o.reps(), o.cooldownMs()), r);
            System.out.println("CSV         : " + o.csv().toAbsolutePath().normalize());
        }
        return ok;
    }

    private static void printHeader(CliOptions o, Scene scene, TileGrid grid) {
        System.out.printf(Locale.ROOT, "Escena      : %s (%d esferas, %d luces)%n",
                o.scene(), scene.spheres().size(), scene.lights().size());
        System.out.printf(Locale.ROOT, "Resolucion  : %dx%d, tile %d (%d tiles), profundidad %d%n",
                o.width(), o.height(), o.tileSize(), grid.size(), o.maxDepth());
        int c = o.effectiveChunk();
        System.out.printf(Locale.ROOT, "Estrategia  : %s, %d hilo(s)%s%n", o.strategy().cliName, o.threads(),
                c != 0 ? ", chunk " + c : (o.strategy() == CliOptions.Strategy.STATIC ? ", bloques" : ""));
    }

    private static void printWorkers(RenderResult result) {
        if (result.threads() <= 1) {
            return;
        }
        RenderStats total = result.totals();
        System.out.println("Por worker  : tiles | rayos (% del total) | ocupado ms");
        for (int w = 0; w < result.workerStats().size(); w++) {
            RenderStats ws = result.workerStats().get(w);
            System.out.printf(Locale.ROOT, "  w%-3d      : %6d | %10d (%5.1f%%) | %8.1f%n",
                    w, ws.tiles(), ws.totalRays(), 100.0 * ws.totalRays() / total.totalRays(), ws.busyNanos() / 1e6);
        }
    }
}
