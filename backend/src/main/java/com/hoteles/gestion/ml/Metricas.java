package com.hoteles.gestion.ml;

/**
 * Métricas para evaluar la segmentación y elegir k.
 * <ul>
 *   <li><b>Coeficiente de silueta</b> (−1 a 1): para cada punto, s = (b − a) / max(a, b), donde a = distancia promedio a los
 *       de su grupo y b = distancia promedio al grupo vecino más cercano. Cerca de 1: grupos compactos y bien separados.</li>
 *   <li><b>Inercia / método del codo</b>: la inercia baja al aumentar k; el "codo" de la curva sugiere un k razonable.</li>
 * </ul>
 */
public final class Metricas {

    private Metricas() {
    }

    /** Silueta promedio. Usa distancia euclidiana (no al cuadrado), como la definición original de Rousseeuw (1987). */
    public static double silueta(double[][] x, int[] etiquetas, int k) {
        int n = x.length;
        if (k < 2 || n < 3) return 0;
        int[] tam = new int[k];
        for (int e : etiquetas) tam[e]++;
        double suma = 0;
        int contados = 0;
        double[] acumulado = new double[k];
        for (int i = 0; i < n; i++) {
            java.util.Arrays.fill(acumulado, 0);
            for (int j = 0; j < n; j++) {
                if (i != j) acumulado[etiquetas[j]] += Math.sqrt(KMeans.distancia2(x[i], x[j]));
            }
            int propio = etiquetas[i];
            if (tam[propio] <= 1) {
                contados++; // por definición s = 0 en grupos de un solo elemento
                continue;
            }
            double a = acumulado[propio] / (tam[propio] - 1);
            double b = Double.MAX_VALUE;
            for (int c = 0; c < k; c++) {
                if (c != propio && tam[c] > 0) b = Math.min(b, acumulado[c] / tam[c]);
            }
            if (b == Double.MAX_VALUE) continue;
            double s = (b - a) / Math.max(a, b);
            suma += s;
            contados++;
        }
        return contados == 0 ? 0 : suma / contados;
    }
}
