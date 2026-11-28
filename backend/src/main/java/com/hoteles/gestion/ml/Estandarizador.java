package com.hoteles.gestion.ml;

/**
 * Estandarización z-score por columna: z = (x − media) / desviación estándar, multiplicada por un peso opcional.
 * K-Means usa distancias, así que sin esto una variable en pesos (gasto) dominaría a una en proporción (0 a 1).
 * Los pesos permiten bajar la influencia de variables secundarias (por ejemplo, % de llegadas entre semana).
 */
public final class Estandarizador {

    private final double[] medias;
    private final double[] desviaciones;
    private final double[] pesos;

    private Estandarizador(double[] medias, double[] desviaciones, double[] pesos) {
        this.medias = medias;
        this.desviaciones = desviaciones;
        this.pesos = pesos;
    }

    public static Estandarizador ajustar(double[][] x, double[] pesos) {
        int n = x.length;
        int d = x[0].length;
        double[] m = new double[d];
        double[] s = new double[d];
        for (double[] fila : x) for (int j = 0; j < d; j++) m[j] += fila[j];
        for (int j = 0; j < d; j++) m[j] /= n;
        for (double[] fila : x) for (int j = 0; j < d; j++) s[j] += (fila[j] - m[j]) * (fila[j] - m[j]);
        for (int j = 0; j < d; j++) {
            s[j] = Math.sqrt(s[j] / n);
            if (s[j] < 1e-12) s[j] = 1; // columna constante: no aporta, se deja en 0
        }
        double[] w = pesos != null ? pesos.clone() : filled(d, 1.0);
        return new Estandarizador(m, s, w);
    }

    public double[][] transformar(double[][] x) {
        double[][] z = new double[x.length][];
        for (int i = 0; i < x.length; i++) {
            z[i] = new double[x[i].length];
            for (int j = 0; j < x[i].length; j++) z[i][j] = (x[i][j] - medias[j]) / desviaciones[j] * pesos[j];
        }
        return z;
    }

    /** Regresa un punto estandarizado (por ejemplo, un centroide) a las unidades originales. */
    public double[] invertir(double[] z) {
        double[] x = new double[z.length];
        for (int j = 0; j < z.length; j++) x[j] = z[j] / pesos[j] * desviaciones[j] + medias[j];
        return x;
    }

    public double[] medias() {
        return medias.clone();
    }

    private static double[] filled(int d, double v) {
        double[] a = new double[d];
        java.util.Arrays.fill(a, v);
        return a;
    }
}
