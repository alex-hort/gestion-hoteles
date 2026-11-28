package com.hoteles.gestion.ml;

import java.util.Arrays;
import java.util.SplittableRandom;

/**
 * K-Means (algoritmo de Lloyd) con inicialización K-Means++ y varias corridas (se conserva la de menor inercia).
 * Implementación propia, sin librerías externas, para que el algoritmo sea visible y explicable en el reporte:
 * <ol>
 *   <li><b>K-Means++</b>: el primer centroide se elige al azar; cada siguiente, con probabilidad proporcional a D(x)²
 *       (distancia al centroide más cercano). Así los centroides iniciales quedan separados y se converge mejor.</li>
 *   <li><b>Asignación</b>: cada punto va al centroide más cercano (distancia euclidiana²).</li>
 *   <li><b>Actualización</b>: cada centroide se mueve al promedio de sus puntos.</li>
 *   <li>Se repite hasta que ninguna asignación cambia o se llega a {@code maxIteraciones}.</li>
 * </ol>
 * Inercia (WCSS) = Σ distancia² de cada punto a su centroide; es lo que el algoritmo minimiza.
 * Determinista: con la misma semilla siempre da el mismo resultado.
 */
public final class KMeans {

    /** Resultado de una corrida: centroides (k × d), etiqueta por punto, inercia e iteraciones usadas. */
    public record Resultado(double[][] centroides, int[] etiquetas, double inercia, int iteraciones) {
        public int k() {
            return centroides.length;
        }

        public int[] tamanos() {
            int[] t = new int[centroides.length];
            for (int e : etiquetas) t[e]++;
            return t;
        }
    }

    private final int k;
    private final int corridas;
    private final int maxIteraciones;
    private final long semilla;

    public KMeans(int k, int corridas, int maxIteraciones, long semilla) {
        if (k < 1) throw new IllegalArgumentException("k debe ser al menos 1");
        this.k = k;
        this.corridas = Math.max(1, corridas);
        this.maxIteraciones = Math.max(1, maxIteraciones);
        this.semilla = semilla;
    }

    public Resultado ajustar(double[][] x) {
        if (x.length < k) {
            throw new IllegalArgumentException("Se necesitan al menos " + k + " registros para formar " + k + " grupos (hay " + x.length + ").");
        }
        SplittableRandom azar = new SplittableRandom(semilla);
        Resultado mejor = null;
        for (int c = 0; c < corridas; c++) {
            Resultado r = unaCorrida(x, azar.split());
            if (mejor == null || r.inercia() < mejor.inercia()) {
                mejor = r;
            }
        }
        return mejor;
    }

    private Resultado unaCorrida(double[][] x, SplittableRandom azar) {
        int n = x.length;
        int d = x[0].length;
        double[][] centroides = inicializarKMeansMasMas(x, azar);
        int[] etiquetas = new int[n];
        Arrays.fill(etiquetas, -1);
        int iter = 0;
        boolean cambio = true;
        while (cambio && iter < maxIteraciones) {
            iter++;
            cambio = false;
            // 1) asignación
            for (int i = 0; i < n; i++) {
                int cercano = masCercano(x[i], centroides);
                if (cercano != etiquetas[i]) {
                    etiquetas[i] = cercano;
                    cambio = true;
                }
            }
            // 2) actualización
            double[][] suma = new double[k][d];
            int[] cuenta = new int[k];
            for (int i = 0; i < n; i++) {
                cuenta[etiquetas[i]]++;
                for (int j = 0; j < d; j++) suma[etiquetas[i]][j] += x[i][j];
            }
            for (int c = 0; c < k; c++) {
                if (cuenta[c] == 0) {
                    // grupo vacío: se reubica en el punto más lejano de su centroide actual
                    int lejano = puntoMasLejano(x, etiquetas, centroides);
                    centroides[c] = x[lejano].clone();
                    etiquetas[lejano] = c;
                    cambio = true;
                } else {
                    for (int j = 0; j < d; j++) centroides[c][j] = suma[c][j] / cuenta[c];
                }
            }
        }
        double inercia = 0;
        for (int i = 0; i < n; i++) inercia += distancia2(x[i], centroides[etiquetas[i]]);
        return new Resultado(centroides, etiquetas, inercia, iter);
    }

    private double[][] inicializarKMeansMasMas(double[][] x, SplittableRandom azar) {
        int n = x.length;
        double[][] c = new double[k][];
        c[0] = x[azar.nextInt(n)].clone();
        double[] d2 = new double[n];
        Arrays.fill(d2, Double.MAX_VALUE);
        for (int m = 1; m < k; m++) {
            double total = 0;
            for (int i = 0; i < n; i++) {
                d2[i] = Math.min(d2[i], distancia2(x[i], c[m - 1]));
                total += d2[i];
            }
            int elegido = n - 1;
            if (total > 0) {
                double r = azar.nextDouble() * total;
                double acumulado = 0;
                for (int i = 0; i < n; i++) {
                    acumulado += d2[i];
                    if (acumulado >= r) {
                        elegido = i;
                        break;
                    }
                }
            } else {
                elegido = azar.nextInt(n);
            }
            c[m] = x[elegido].clone();
        }
        return c;
    }

    private static int puntoMasLejano(double[][] x, int[] etiquetas, double[][] centroides) {
        int mejor = 0;
        double max = -1;
        for (int i = 0; i < x.length; i++) {
            double dd = distancia2(x[i], centroides[etiquetas[i]]);
            if (dd > max) {
                max = dd;
                mejor = i;
            }
        }
        return mejor;
    }

    public static int masCercano(double[] p, double[][] centroides) {
        int mejor = 0;
        double min = Double.MAX_VALUE;
        for (int c = 0; c < centroides.length; c++) {
            double dd = distancia2(p, centroides[c]);
            if (dd < min) {
                min = dd;
                mejor = c;
            }
        }
        return mejor;
    }

    public static double distancia2(double[] a, double[] b) {
        double s = 0;
        for (int j = 0; j < a.length; j++) {
            double t = a[j] - b[j];
            s += t * t;
        }
        return s;
    }
}
