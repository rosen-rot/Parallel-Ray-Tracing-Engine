package prte.app;

import java.nio.file.Path;

/**
 * Opciones de línea de comandos.
 *
 * <pre>
 * prte env    [--threads N]
 * prte render --scene ARCHIVO [--width W] [--height H] [--depth D] [--tile T] [--out PNG]
 * prte help
 * </pre>
 */
public record CliOptions(
        Command command,
        int threads,
        Path scene,
        int width,
        int height,
        int maxDepth,
        int tileSize,
        Path out) {

    public enum Command { ENV, RENDER, HELP }

    public static final int DEFAULT_WIDTH = 640;
    public static final int DEFAULT_HEIGHT = 480;
    public static final int DEFAULT_DEPTH = 5;
    public static final int DEFAULT_TILE = 16;

    public static final String USAGE = String.join(System.lineSeparator(),
            "Uso:",
            "  prte env    [--threads N]          verificacion de entorno",
            "  prte render --scene ARCHIVO [opciones]",
            "      --width W    ancho en pixeles        (defecto " + DEFAULT_WIDTH + ")",
            "      --height H   alto en pixeles         (defecto " + DEFAULT_HEIGHT + ")",
            "      --depth D    rebotes de reflexion    (defecto " + DEFAULT_DEPTH + ")",
            "      --tile T     lado del tile en px     (defecto " + DEFAULT_TILE + ")",
            "      --out PNG    archivo de salida       (defecto output/images/<escena>.png)",
            "  prte help");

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
            case "help", "--help", "-h" -> Command.HELP;
            default -> throw new IllegalArgumentException("comando desconocido: " + args[0]);
        };

        int threads = defaultThreads;
        Path scene = null;
        int width = DEFAULT_WIDTH;
        int height = DEFAULT_HEIGHT;
        int depth = DEFAULT_DEPTH;
        int tile = DEFAULT_TILE;
        Path out = null;

        for (int i = 1; i < args.length; i++) {
            String opt = args[i];
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException(opt + " requiere un valor");
            }
            String val = args[++i];
            switch (command) {
                case ENV -> {
                    if (!opt.equals("--threads")) {
                        throw new IllegalArgumentException("opcion desconocida para env: " + opt);
                    }
                    threads = positiveInt(opt, val);
                }
                case RENDER -> {
                    switch (opt) {
                        case "--scene" -> scene = Path.of(val);
                        case "--width" -> width = positiveInt(opt, val);
                        case "--height" -> height = positiveInt(opt, val);
                        case "--depth" -> depth = nonNegativeInt(opt, val);
                        case "--tile" -> tile = positiveInt(opt, val);
                        case "--out" -> out = Path.of(val);
                        default -> throw new IllegalArgumentException("opcion desconocida para render: " + opt);
                    }
                }
                case HELP -> throw new IllegalArgumentException("help no admite opciones");
            }
        }

        if (command == Command.RENDER) {
            if (scene == null) {
                throw new IllegalArgumentException("render requiere --scene");
            }
            if (out == null) {
                String base = scene.getFileName().toString().replaceFirst("\\.scene$", "");
                out = Path.of("output", "images", base + ".png");
            }
        }
        return new CliOptions(command, threads, scene, width, height, depth, tile, out);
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
