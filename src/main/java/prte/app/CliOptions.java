package prte.app;

import java.nio.file.Path;

/**
 * Opciones de línea de comandos. Ver {@link #USAGE}.
 *
 * @param threads hilos del pool (para {@code sequential} siempre 1)
 * @param chunk   valor de {@code --chunk}, o {@link #NO_CHUNK} si no se indicó
 */
public record CliOptions(
        Command command,
        Strategy strategy,
        int threads,
        int chunk,
        Path scene,
        int width,
        int height,
        int maxDepth,
        int tileSize,
        Path out,
        Path tileMap,
        int warmup,
        int reps,
        Path csv,
        boolean verify,
        int cooldownMs) {

    public enum Command { ENV, RENDER, BENCH, HELP }

    /** Estrategias disponibles; {@code cliName} es el nombre aceptado por {@code --strategy}. */
    public enum Strategy {
        SEQUENTIAL("sequential"), STATIC("static"), DYNAMIC("dynamic"), GUIDED("guided"), FORKJOIN("forkjoin");

        public final String cliName;

        Strategy(String cliName) {
            this.cliName = cliName;
        }
    }

    public static final int NO_CHUNK = 0;
    public static final int DEFAULT_WIDTH = 640;
    public static final int DEFAULT_HEIGHT = 480;
    public static final int DEFAULT_DEPTH = 5;
    public static final int DEFAULT_TILE = 16;
    public static final int DEFAULT_WARMUP = 3;
    public static final int DEFAULT_REPS = 5;

    public static final String USAGE = String.join(System.lineSeparator(),
            "Uso:",
            "  prte env    [--threads N]                verificacion de entorno",
            "  prte render --scene ARCHIVO [opciones]   renderiza una vez y escribe PNG",
            "  prte bench  --scene ARCHIVO [opciones]   calentamiento + repeticiones medidas",
            "  prte help",
            "Opciones comunes (render y bench):",
            "  --strategy S  sequential | static | dynamic | guided | forkjoin   (defecto sequential)",
            "  --threads N   hilos (no aplica a sequential)          (defecto: procesadores disponibles)",
            "  --chunk C     static: tiles por chunk ciclico (sin --chunk: bloques contiguos)",
            "                dynamic: tiles por reserva (defecto 1); guided: chunk minimo (defecto 1)",
            "                forkjoin: tiles por tarea hoja (defecto 1)",
            "  --width W     ancho en pixeles      (defecto " + DEFAULT_WIDTH + ")",
            "  --height H    alto en pixeles       (defecto " + DEFAULT_HEIGHT + ")",
            "  --depth D     rebotes de reflexion  (defecto " + DEFAULT_DEPTH + ")",
            "  --tile T      lado del tile en px   (defecto " + DEFAULT_TILE + ")",
            "Solo render:",
            "  --out PNG     imagen de salida (defecto output/images/<escena>.png)",
            "  --tilemap PNG mapa de tiles coloreado por worker",
            "Solo bench:",
            "  --warmup K    renders de calentamiento descartados (defecto " + DEFAULT_WARMUP + ")",
            "  --reps N      renders medidos (defecto " + DEFAULT_REPS + ")",
            "  --csv FILE    agrega una fila de resultados al CSV",
            "  --verify      compara la imagen final con la secuencial (bit a bit)",
            "  --cooldown-ms M  pausa antes de cada repeticion medida (defecto 0)");

    /**
     * @param defaultThreads valor de {@code --threads} si no se indica
     * @throws IllegalArgumentException ante argumentos inválidos
     */
    public static CliOptions parse(String[] args, int defaultThreads) {
        if (args.length == 0) {
            throw new IllegalArgumentException("falta el comando");
        }
        Command command = switch (args[0]) {
            case "env" -> Command.ENV;
            case "render" -> Command.RENDER;
            case "bench" -> Command.BENCH;
            case "help", "--help", "-h" -> Command.HELP;
            default -> throw new IllegalArgumentException("comando desconocido: " + args[0]);
        };

        Strategy strategy = Strategy.SEQUENTIAL;
        Integer threads = null;
        int chunk = NO_CHUNK;
        Path scene = null;
        int width = DEFAULT_WIDTH;
        int height = DEFAULT_HEIGHT;
        int depth = DEFAULT_DEPTH;
        int tile = DEFAULT_TILE;
        Path out = null;
        Path tileMap = null;
        int warmup = DEFAULT_WARMUP;
        int reps = DEFAULT_REPS;
        Path csv = null;
        boolean verify = false;
        int cooldown = 0;

        for (int i = 1; i < args.length; i++) {
            String opt = args[i];
            if (command == Command.HELP) {
                throw new IllegalArgumentException("help no admite opciones");
            }
            if (opt.equals("--verify") && command == Command.BENCH) {
                verify = true;
                continue;
            }
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException(opt + " requiere un valor");
            }
            String val = args[++i];
            if (command == Command.ENV) {
                if (!opt.equals("--threads")) {
                    throw new IllegalArgumentException("opcion desconocida para env: " + opt);
                }
                threads = positiveInt(opt, val);
                continue;
            }
            boolean render = command == Command.RENDER;
            switch (opt) {
                case "--scene" -> scene = Path.of(val);
                case "--strategy" -> strategy = parseStrategy(val);
                case "--threads" -> threads = positiveInt(opt, val);
                case "--chunk" -> chunk = positiveInt(opt, val);
                case "--width" -> width = positiveInt(opt, val);
                case "--height" -> height = positiveInt(opt, val);
                case "--depth" -> depth = nonNegativeInt(opt, val);
                case "--tile" -> tile = positiveInt(opt, val);
                case "--out" -> out = render ? Path.of(val) : unknown(command, opt);
                case "--tilemap" -> tileMap = render ? Path.of(val) : unknown(command, opt);
                case "--warmup" -> warmup = !render ? nonNegativeInt(opt, val) : unknownInt(command, opt);
                case "--reps" -> reps = !render ? positiveInt(opt, val) : unknownInt(command, opt);
                case "--csv" -> csv = !render ? Path.of(val) : unknown(command, opt);
                case "--cooldown-ms" -> cooldown = !render ? nonNegativeInt(opt, val) : unknownInt(command, opt);
                default -> unknown(command, opt);
            }
        }

        int effectiveThreads = threads != null ? threads : defaultThreads;
        if (command == Command.RENDER || command == Command.BENCH) {
            if (scene == null) {
                throw new IllegalArgumentException(args[0] + " requiere --scene");
            }
            if (strategy == Strategy.SEQUENTIAL) {
                if (threads != null) {
                    throw new IllegalArgumentException("--threads no aplica a la estrategia sequential");
                }
                if (chunk != NO_CHUNK) {
                    throw new IllegalArgumentException("--chunk no aplica a la estrategia sequential");
                }
                effectiveThreads = 1;
            }
            if (command == Command.RENDER && out == null) {
                String base = scene.getFileName().toString().replaceFirst("\\.scene$", "");
                out = Path.of("output", "images", base + ".png");
            }
        }
        return new CliOptions(command, strategy, effectiveThreads, chunk, scene, width, height, depth, tile,
                out, tileMap, warmup, reps, csv, verify, cooldown);
    }

    /** Chunk efectivo de la estrategia (aplicando los valores por defecto). 0 = no aplica / bloques. */
    public int effectiveChunk() {
        return switch (strategy) {
            case SEQUENTIAL -> 0;
            case STATIC -> chunk;
            case DYNAMIC, GUIDED, FORKJOIN -> chunk == NO_CHUNK ? 1 : chunk;
        };
    }

    private static Strategy parseStrategy(String val) {
        for (Strategy s : Strategy.values()) {
            if (s.cliName.equals(val)) {
                return s;
            }
        }
        throw new IllegalArgumentException("estrategia desconocida: " + val
                + " (validas: sequential, static, dynamic, guided, forkjoin)");
    }

    private static <T> T unknown(Command c, String opt) {
        throw new IllegalArgumentException("opcion desconocida para " + c.name().toLowerCase() + ": " + opt);
    }

    private static int unknownInt(Command c, String opt) {
        return CliOptions.<Integer>unknown(c, opt);
    }

    private static int positiveInt(String opt, String val) {
        int v = parseInt(opt, val);
        if (v < 1) {
            throw new IllegalArgumentException(opt + " debe ser >= 1: " + v);
        }
        return v;
    }

    private static int nonNegativeInt(String opt, String val) {
        int v = parseInt(opt, val);
        if (v < 0) {
            throw new IllegalArgumentException(opt + " debe ser >= 0: " + v);
        }
        return v;
    }

    private static int parseInt(String opt, String val) {
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(opt + " no es un entero: " + val);
        }
    }
}
