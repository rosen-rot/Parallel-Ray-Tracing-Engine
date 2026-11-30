package prte.app;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.Locale;
import prte.core.ImageBuffer;
import prte.core.Scene;
import prte.io.PngWriter;
import prte.io.SceneLoader;
import prte.renderer.RayTracer;
import prte.renderer.RenderStats;
import prte.renderer.TileGrid;
import prte.scheduler.RenderResult;
import prte.scheduler.RenderScheduler;
import prte.scheduler.SequentialScheduler;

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

        switch (opts.command()) {
            case HELP -> System.out.println(CliOptions.USAGE);
            case ENV -> EnvironmentCheck.printReport(opts.threads());
            case RENDER -> {
                try {
                    render(opts);
                } catch (NoSuchFileException e) {
                    System.err.println("Error: no existe el archivo " + e.getFile());
                    System.exit(1);
                } catch (IOException | SceneLoader.SceneFormatException e) {
                    System.err.println("Error: " + e.getMessage());
                    System.exit(1);
                }
            }
        }
    }

    private static void render(CliOptions o) throws IOException {
        long tLoad = System.nanoTime();
        Scene scene = SceneLoader.load(o.scene());
        long loadNanos = System.nanoTime() - tLoad;

        RayTracer tracer = new RayTracer(scene, o.maxDepth());
        TileGrid grid = new TileGrid(o.width(), o.height(), o.tileSize());
        ImageBuffer image = new ImageBuffer(o.width(), o.height());

        RenderResult result;
        try (RenderScheduler scheduler = new SequentialScheduler()) {
            result = scheduler.render(tracer, grid, image);
        }

        long tWrite = System.nanoTime();
        PngWriter.write(image, o.out());
        long writeNanos = System.nanoTime() - tWrite;

        RenderStats s = result.totals();
        double renderMs = result.renderNanos() / 1e6;
        double pixels = (double) o.width() * o.height();
        System.out.printf(Locale.ROOT, "Escena      : %s (%d esferas, %d luces)%n",
                o.scene(), scene.spheres().size(), scene.lights().size());
        System.out.printf(Locale.ROOT, "Resolucion  : %dx%d, tile %d (%d tiles), profundidad %d%n",
                o.width(), o.height(), o.tileSize(), grid.size(), o.maxDepth());
        System.out.printf(Locale.ROOT, "Estrategia  : %s, %d hilo(s)%n", result.strategy(), result.threads());
        System.out.printf(Locale.ROOT, "Render      : %.1f ms  (%.2f Mpx/s)  [ejecucion unica, sin calentamiento: no es un benchmark]%n",
                renderMs, pixels / (result.renderNanos() / 1e9) / 1e6);
        System.out.printf(Locale.ROOT, "Rayos       : %d primarios, %d sombra, %d reflexion (total %d)%n",
                s.primaryRays(), s.shadowRays(), s.reflectionRays(), s.totalRays());
        System.out.printf(Locale.ROOT, "Carga/PNG   : %.1f ms / %.1f ms (fuera del tiempo de render)%n",
                loadNanos / 1e6, writeNanos / 1e6);
        System.out.println("Imagen      : " + o.out().toAbsolutePath().normalize());
    }
}
