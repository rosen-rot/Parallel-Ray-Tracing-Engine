package prte.benchmark;

import java.util.Arrays;

/**
 * Estadísticos descriptivos de una muestra.
 *
 * @param stddev desviación estándar muestral (n − 1); 0 si n = 1
 */
public record Statistics(int n, double mean, double median, double stddev, double min, double max) {

    public static Statistics of(double[] values) {
        if (values.length == 0) {
            throw new IllegalArgumentException("muestra vacia");
        }
        double[] v = values.clone();
        Arrays.sort(v);
        int n = v.length;
        double sum = 0;
        for (double x : v) {
            sum += x;
        }
        double mean = sum / n;
        double median = n % 2 == 1 ? v[n / 2] : (v[n / 2 - 1] + v[n / 2]) / 2;
        double sq = 0;
        for (double x : v) {
            sq += (x - mean) * (x - mean);
        }
        double stddev = n > 1 ? Math.sqrt(sq / (n - 1)) : 0;
        return new Statistics(n, mean, median, stddev, v[0], v[n - 1]);
    }

    /** Coeficiente de variación (stddev / media). */
    public double cv() {
        return mean == 0 ? 0 : stddev / mean;
    }
}
