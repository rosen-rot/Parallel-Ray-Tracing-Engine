package prte.app;

/**
 * Punto de entrada de PRTE.
 *
 * <p>Fase 0: solo ofrece la verificación de entorno. La CLI de render se incorpora en fases
 * posteriores (ver docs/PROJECT_PLAN.md).
 *
 * <pre>
 * Uso: java -jar prte.jar [--threads N]
 *   --threads N   tamaño del pool de prueba (por defecto: availableProcessors)
 * </pre>
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws InterruptedException {
        int threads;
        try {
            threads = parseThreads(args, Runtime.getRuntime().availableProcessors());
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println("Uso: java -jar prte.jar [--threads N]");
            System.exit(2);
            return;
        }
        EnvironmentCheck.printReport(threads);
    }

    /**
     * Interpreta {@code --threads N}. Sin argumentos devuelve {@code defaultThreads}.
     *
     * @throws IllegalArgumentException ante argumentos desconocidos o valores inválidos
     */
    static int parseThreads(String[] args, int defaultThreads) {
        int threads = defaultThreads;
        for (int i = 0; i < args.length; i++) {
            if ("--threads".equals(args[i])) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("--threads requiere un valor");
                }
                String raw = args[++i];
                try {
                    threads = Integer.parseInt(raw);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("--threads no es un entero: " + raw);
                }
                if (threads < 1) {
                    throw new IllegalArgumentException("--threads debe ser >= 1: " + threads);
                }
            } else {
                throw new IllegalArgumentException("argumento desconocido: " + args[i]);
            }
        }
        return threads;
    }
}
