package prte.benchmark;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import prte.renderer.RenderStats;

/**
 * Agrega una fila por configuración a un CSV (separador {@code ,}, decimales con punto). Crea el
 * archivo con encabezado si no existe. El speedup y la eficiencia se calculan después
 * ({@code scripts/run_benchmarks.py}), porque requieren el tiempo secuencial de otra ejecución.
 */
public final class CsvExporter {

    public static final List<String> HEADER = List.of(
            "timestamp", "scene", "width", "height", "depth", "tile", "strategy", "threads", "chunk",
            "warmup", "reps", "median_ms", "mean_ms", "stddev_ms", "min_ms", "max_ms", "times_ms",
            "pixels", "total_rays", "mpx_per_s", "imbalance_median", "imbalance_max",
            "worker_busy_ms", "java_version", "available_processors", "os", "cooldown_ms");

    /** Datos de configuración de la fila. */
    public record Config(String scene, int width, int height, int depth, int tile, String strategy,
                         int threads, int chunk, int warmup, int reps, int cooldownMs) {
    }

    private CsvExporter() {
    }

    public static void append(Path csv, Config c, BenchmarkRunner.Result r) throws IOException {
        Path parent = csv.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        boolean newFile = !Files.exists(csv) || Files.size(csv) == 0;
        if (!newFile) {
            String existing;
            try (var lines = Files.lines(csv, StandardCharsets.UTF_8)) {
                existing = lines.findFirst().orElse("");
            }
            if (!existing.equals(String.join(",", HEADER))) {
                throw new IOException("El encabezado de " + csv + " no coincide con el formato actual; "
                        + "use un archivo nuevo para no mezclar columnas");
            }
        }
        StringBuilder sb = new StringBuilder();
        if (newFile) {
            sb.append(String.join(",", HEADER)).append('\n');
        }
        sb.append(String.join(",", row(c, r))).append('\n');
        Files.writeString(csv, sb, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    static List<String> row(Config c, BenchmarkRunner.Result r) {
        Statistics t = r.timesMs();
        long pixels = (long) c.width() * c.height();
        String times = Arrays.stream(r.timesMsArray()).mapToObj(CsvExporter::fmt).collect(Collectors.joining(";"));
        // Tiempo ocupado por worker en la repetición mediana.
        String busy = r.runs().get(medianIndex(r)).workerStats().stream()
                .map((RenderStats s) -> fmt(s.busyNanos() / 1e6)).collect(Collectors.joining(";"));
        return List.of(
                OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString(),
                c.scene(), Integer.toString(c.width()), Integer.toString(c.height()), Integer.toString(c.depth()),
                Integer.toString(c.tile()), c.strategy(), Integer.toString(c.threads()), Integer.toString(c.chunk()),
                Integer.toString(c.warmup()), Integer.toString(c.reps()),
                fmt(t.median()), fmt(t.mean()), fmt(t.stddev()), fmt(t.min()), fmt(t.max()), times,
                Long.toString(pixels), Long.toString(r.runs().get(0).totals().totalRays()),
                fmt(pixels / (t.median() / 1e3) / 1e6),
                fmt(r.imbalance().median()), fmt(r.imbalance().max()), busy,
                System.getProperty("java.version"), Integer.toString(Runtime.getRuntime().availableProcessors()),
                sanitize(System.getProperty("os.name")), Integer.toString(c.cooldownMs()));
    }

    /** Índice de la repetición cuyo tiempo es la mediana (la menor de las dos centrales si n es par). */
    private static int medianIndex(BenchmarkRunner.Result r) {
        double[] times = r.timesMsArray();
        Integer[] idx = new Integer[times.length];
        for (int i = 0; i < idx.length; i++) {
            idx[i] = i;
        }
        Arrays.sort(idx, (a, b) -> Double.compare(times[a], times[b]));
        return idx[(idx.length - 1) / 2];
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private static String sanitize(String s) {
        return s.replace(',', ' ');
    }
}
