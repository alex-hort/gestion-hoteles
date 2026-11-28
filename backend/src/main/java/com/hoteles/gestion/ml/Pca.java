package com.hoteles.gestion.ml;

import java.util.SplittableRandom;

/**
 * Análisis de componentes principales (PCA) para DIBUJAR los grupos en 2D (el modelo se entrena con todas las
 * variables; esto es solo visualización). Se calcula la matriz de covarianza y sus eigenvectores principales con el
 * método de la potencia + deflación.
 */
public final class Pca {

    /** Proyección 2D y porcentaje de varianza que explica cada componente. */
    public record Proyeccion(double[][] puntos, double[] varianzaExplicada, double[][] componentes) {
    }

    private Pca() {
    }

    public static Proyeccion proyectar(double[][] z, int componentes) {
        int n = z.length;
        int d = z[0].length;
        double[] media = new double[d];
        for (double[] f : z) for (int j = 0; j < d; j++) media[j] += f[j] / n;
        double[][] cov = new double[d][d];
        for (double[] f : z) {
            for (int a = 0; a < d; a++) {
                double da = f[a] - media[a];
                for (int b = a; b < d; b++) cov[a][b] += da * (f[b] - media[b]) / n;
            }
        }
        for (int a = 0; a < d; a++) for (int b = 0; b < a; b++) cov[a][b] = cov[b][a];
        double traza = 0;
        for (int a = 0; a < d; a++) traza += cov[a][a];

        int m = Math.min(componentes, d);
        double[][] vectores = new double[m][];
        double[] valores = new double[m];
        SplittableRandom azar = new SplittableRandom(42);
        for (int c = 0; c < m; c++) {
            double[] v = new double[d];
            for (int j = 0; j < d; j++) v[j] = azar.nextDouble() - 0.5;
            normalizar(v);
            double lambda = 0;
            for (int it = 0; it < 500; it++) {
                double[] w = multiplicar(cov, v);
                double nuevo = norma(w);
                if (nuevo < 1e-15) break;
                for (int j = 0; j < d; j++) w[j] /= nuevo;
                double dif = 0;
                for (int j = 0; j < d; j++) dif += Math.abs(w[j] - v[j]);
                v = w;
                lambda = nuevo;
                if (dif < 1e-10) break;
            }
            vectores[c] = v;
            valores[c] = lambda;
            // deflación: se quita la componente encontrada para hallar la siguiente
            for (int a = 0; a < d; a++) for (int b = 0; b < d; b++) cov[a][b] -= lambda * v[a] * v[b];
        }
        double[][] puntos = new double[n][m];
        for (int i = 0; i < n; i++) {
            for (int c = 0; c < m; c++) {
                double s = 0;
                for (int j = 0; j < d; j++) s += (z[i][j] - media[j]) * vectores[c][j];
                puntos[i][c] = s;
            }
        }
        double[] explicada = new double[m];
        for (int c = 0; c < m; c++) explicada[c] = traza > 0 ? valores[c] / traza : 0;
        return new Proyeccion(puntos, explicada, vectores);
    }

    private static double[] multiplicar(double[][] a, double[] v) {
        double[] r = new double[v.length];
        for (int i = 0; i < a.length; i++) {
            double s = 0;
            for (int j = 0; j < v.length; j++) s += a[i][j] * v[j];
            r[i] = s;
        }
        return r;
    }

    private static double norma(double[] v) {
        double s = 0;
        for (double x : v) s += x * x;
        return Math.sqrt(s);
    }

    private static void normalizar(double[] v) {
        double n = norma(v);
        for (int j = 0; j < v.length; j++) v[j] /= n;
    }
}
