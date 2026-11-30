package prte.renderer;

/**
 * Contadores de trabajo de un worker. No es thread-safe: cada worker usa su propia instancia y
 * las instancias se agregan después de la sincronización final.
 */
public final class RenderStats {

    private long tiles;
    private long pixels;
    private long primaryRays;
    private long shadowRays;
    private long reflectionRays;
    private long busyNanos;

    /** Tiempo durante el cual el worker estuvo renderizando (lo registra el planificador). */
    public void addBusyNanos(long nanos) {
        busyNanos += nanos;
    }

    public long busyNanos() {
        return busyNanos;
    }

    void addTile(int pixelCount) {
        tiles++;
        pixels += pixelCount;
    }

    void addPrimaryRay() {
        primaryRays++;
    }

    void addShadowRay() {
        shadowRays++;
    }

    void addReflectionRay() {
        reflectionRays++;
    }

    /** Suma los contadores de {@code other} en esta instancia. */
    public void merge(RenderStats other) {
        tiles += other.tiles;
        pixels += other.pixels;
        primaryRays += other.primaryRays;
        shadowRays += other.shadowRays;
        reflectionRays += other.reflectionRays;
        busyNanos += other.busyNanos;
    }

    public long tiles() {
        return tiles;
    }

    public long pixels() {
        return pixels;
    }

    public long primaryRays() {
        return primaryRays;
    }

    public long shadowRays() {
        return shadowRays;
    }

    public long reflectionRays() {
        return reflectionRays;
    }

    public long totalRays() {
        return primaryRays + shadowRays + reflectionRays;
    }
}
