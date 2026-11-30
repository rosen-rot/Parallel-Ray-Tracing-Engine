package prte.scheduler;

import prte.core.ImageBuffer;
import prte.renderer.RayTracer;
import prte.renderer.TileGrid;

/**
 * Estrategia de ejecución: decide qué worker renderiza cada tile y cuándo. Es el único
 * componente que conoce la concurrencia.
 *
 * <p>Las implementaciones con pool lo crean en el constructor (fuera del tiempo medido) y lo
 * liberan en {@link #close()}.
 */
public interface RenderScheduler extends AutoCloseable {

    /** Nombre de la estrategia (para informes y CSV). */
    String name();

    /** Número de workers que usa la estrategia. */
    int threads();

    /**
     * Renderiza todos los tiles de {@code grid} en {@code out}. Al retornar, todos los píxeles
     * escritos son visibles para el hilo llamador.
     */
    RenderResult render(RayTracer tracer, TileGrid grid, ImageBuffer out);

    @Override
    default void close() {
    }

    /** Verifica que el buffer y la partición tienen las mismas dimensiones. */
    static void checkDimensions(TileGrid grid, ImageBuffer out) {
        if (grid.width() != out.width() || grid.height() != out.height()) {
            throw new IllegalArgumentException("TileGrid " + grid.width() + "x" + grid.height()
                    + " no coincide con ImageBuffer " + out.width() + "x" + out.height());
        }
    }
}
