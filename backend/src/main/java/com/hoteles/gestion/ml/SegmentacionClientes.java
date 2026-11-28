package com.hoteles.gestion.ml;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Segmentación de clientes con K-Means (Machine Learning no supervisado) para el Gerente.
 *
 * <h3>Pipeline</h3>
 * <ol>
 *   <li><b>Agregación por cliente</b> (correo): de sus reservaciones se calculan 9 variables de comportamiento
 *       (modelo RFM extendido con variables propias del hospedaje), ver {@link #VARIABLES}.</li>
 *   <li><b>Transformación</b>: log(1+x) en las variables muy sesgadas (frecuencia, gasto, anticipación) y
 *       estandarización z-score con pesos.</li>
 *   <li><b>K-Means++</b> con varias corridas; k lo elige el gerente (por defecto 5) y se informa el k sugerido
 *       (el mayor k cuya silueta queda a menos del 10 % de la mejor), junto con la curva del codo (inercia por k).</li>
 *   <li><b>Interpretación</b>: cada grupo recibe un nombre de negocio (Corporativo, Frecuente, Alta gama, Familia,
 *       Ocasional) según su centroide, con descripción y acciones de marketing sugeridas.</li>
 *   <li><b>PCA</b> a 2 dimensiones solo para dibujar el mapa de clientes.</li>
 * </ol>
 * Los clientes que solo tienen reservaciones canceladas no tienen comportamiento de estancia: se reportan aparte.
 * Clase sin dependencias de Spring: se puede probar y ejecutar de forma aislada.
 */
public final class SegmentacionClientes {

    /** Una reservación en el formato que usa el modelo (se arma desde la base de datos o desde el CSV histórico). */
    public record EstanciaML(String correo, String nombre, boolean vendida, boolean cancelada, LocalDate entrada,
                             LocalDate salida, LocalDateTime registro, int noches, double subtotal, int huespedes,
                             String origen, String hotel, String tipo) {
    }

    public record Variable(String clave, String nombre, String descripcion, boolean logaritmica, double peso) {
    }

    /** Variables del modelo (orden de las columnas de la matriz). */
    public static final List<Variable> VARIABLES = List.of(
            new Variable("frecuencia", "Frecuencia", "Estancias realizadas (no canceladas)", true, 1.0),
            new Variable("gasto", "Gasto total", "Ingreso por hospedaje del cliente, sin impuestos (MXN)", true, 1.0),
            new Variable("tarifa", "Tarifa promedio", "Gasto por noche: indica el nivel de habitación que elige (MXN)", false, 1.0),
            new Variable("noches", "Noches por estancia", "Duración promedio de la estancia", false, 1.0),
            new Variable("anticipacion", "Anticipación", "Días promedio entre la reservación y la llegada", true, 1.0),
            new Variable("huespedes", "Personas", "Huéspedes promedio por reservación", false, 1.0),
            new Variable("entreSemana", "Llegadas entre semana", "Proporción de llegadas de lunes a jueves (suavizada)", false, 0.6),
            new Variable("cancelacion", "Cancelación", "Proporción de reservaciones canceladas (suavizada)", false, 0.6),
            new Variable("corporativo", "Correo corporativo", "1 si el correo no es de un proveedor gratuito (Gmail, Hotmail…)", false, 1.0));

    private static final Set<String> DOMINIOS_PERSONALES = Set.of("gmail.com", "hotmail.com", "outlook.com", "yahoo.com",
            "yahoo.com.mx", "icloud.com", "live.com", "live.com.mx", "hotmail.es", "outlook.es", "msn.com", "aol.com",
            "protonmail.com", "correo.mx", "prodigy.net.mx");

    // ---------------------------------------------------------------- resultados

    public record PuntoCurva(int k, double inercia, double silueta) {
    }

    public record Cliente(String correo, String nombre, int segmento, String nombreSegmento, int estancias, int canceladas,
                          double gasto, double tarifaPromedio, double nochesPromedio, double anticipacion, double huespedes,
                          LocalDate ultimaEstancia, long diasSinVenir, double x, double y) {
    }

    public record Segmento(int id, String nombre, String descripcion, List<String> acciones, String color, int clientes,
                           double porcentajeClientes, double ingreso, double porcentajeIngreso, int estancias,
                           Map<String, Double> perfil, double diasSinVenirPromedio, String hotelPrincipal,
                           String tipoPrincipal, String canalPrincipal, List<Cliente> principales) {
    }

    public record Resultado(int k, int kSugerido, double silueta, double inercia, int iteraciones, int clientesAnalizados,
                            int reservacionesAnalizadas, int clientesSoloCancelaciones, LocalDate desde, LocalDate hasta,
                            List<Variable> variables, List<PuntoCurva> curva, double[] varianzaExplicada,
                            List<Segmento> segmentos, List<Cliente> clientes) {
    }

    // ---------------------------------------------------------------- perfiles de negocio

    private record Perfil(String nombre, String descripcion, List<String> acciones, String color) {
    }

    private static final Perfil CORPORATIVO = new Perfil("Corporativos",
            "Viajeros de negocios: llegan entre semana, solos, por 1 a 3 noches, reservan con pocos días de anticipación y usan correo de empresa.",
            List.of("Ofrecer convenios corporativos con tarifa preferente y facturación mensual.",
                    "Check-in exprés y salida tardía entre semana.",
                    "Programa de puntos para la empresa (no solo para el viajero)."), "#2a78d6");
    private static final Perfil FRECUENTE = new Perfil("Frecuentes leales",
            "Clientes recurrentes de placer: varias estancias al año, en pareja, de jueves a domingo, con gasto acumulado alto.",
            List.of("Programa de lealtad con noches gratis y mejoras de habitación.",
                    "Comunicar promociones de fin de semana antes que al público.",
                    "Reconocerlos en recepción (bienvenida personalizada)."), "#008300");
    private static final Perfil ALTA_GAMA = new Perfil("Alta gama",
            "Eligen suites y la tarifa más alta, reservan con mucha anticipación y se quedan varias noches: el mayor ingreso por cliente.",
            List.of("Paquetes premium (spa, cena, traslado) y concierge dedicado.",
                    "Preventa de suites para temporada alta.",
                    "Encuestas de satisfacción y atención VIP: cada cliente pesa mucho en el ingreso."), "#e34948");
    private static final Perfil FAMILIA = new Perfil("Familias vacacionales",
            "Grupos de 3 a 4 personas en habitación familiar, en temporada alta (verano, Semana Santa, diciembre) y con estancias largas.",
            List.of("Paquetes familiares (niños gratis, actividades, desayuno incluido).",
                    "Campañas de preventa 2 a 3 meses antes de cada temporada alta.",
                    "Asegurar disponibilidad de habitaciones familiares en esas fechas."), "#eda100");
    private static final Perfil OCASIONAL = new Perfil("Ocasionales",
            "Una sola visita, corta y sin reservar con anticipación (muchos llegan directo a recepción). Es el grupo más numeroso.",
            List.of("Capturar el correo en recepción y enviar un descuento para la segunda visita.",
                    "Ofrecer reservación en línea y por el asistente de IA para la próxima vez.",
                    "Medir cuántos regresan: convertirlos en frecuentes es la mayor oportunidad."), "#1baf7a");
    private static final List<Perfil> PERFILES = List.of(CORPORATIVO, FRECUENTE, ALTA_GAMA, FAMILIA, OCASIONAL);
    // paleta categórica validada (daltonismo y contraste) con scripts/validate_palette.js; el color sigue al PERFIL, no al orden
    private static final String[] COLORES_EXTRA = {"#6250d6", "#e87ba4", "#eb6834"};

    // ---------------------------------------------------------------- configuración

    private final int corridas;
    private final long semilla;

    public SegmentacionClientes(int corridas, long semilla) {
        this.corridas = corridas;
        this.semilla = semilla;
    }

    public SegmentacionClientes() {
        this(20, 2026L);
    }

    // ---------------------------------------------------------------- ejecución

    /** @param k número de grupos; si es null o &lt; 2 se usa el sugerido por la silueta. */
    public Resultado ejecutar(List<EstanciaML> estancias, Integer k, LocalDate referencia) {
        Map<String, List<EstanciaML>> porCliente = new LinkedHashMap<>();
        for (EstanciaML e : estancias) {
            if (!e.vendida() && !e.cancelada()) continue;
            porCliente.computeIfAbsent(e.correo().toLowerCase(Locale.ROOT), c -> new ArrayList<>()).add(e);
        }
        List<String> correos = new ArrayList<>();
        List<double[]> filas = new ArrayList<>();
        List<List<EstanciaML>> grupos = new ArrayList<>();
        int soloCanceladas = 0;
        int usadas = 0;
        LocalDate desde = null;
        LocalDate hasta = null;
        for (Map.Entry<String, List<EstanciaML>> en : porCliente.entrySet()) {
            List<EstanciaML> lista = en.getValue();
            for (EstanciaML e : lista) {
                desde = desde == null || e.entrada().isBefore(desde) ? e.entrada() : desde;
                hasta = hasta == null || e.salida().isAfter(hasta) ? e.salida() : hasta;
            }
            usadas += lista.size();
            if (lista.stream().noneMatch(EstanciaML::vendida)) {
                soloCanceladas++;
                continue;
            }
            correos.add(en.getKey());
            filas.add(caracteristicas(en.getKey(), lista));
            grupos.add(lista);
        }
        int n = filas.size();
        if (n < 10) {
            throw new IllegalStateException("Se necesitan al menos 10 clientes con estancias para segmentar (hay " + n
                    + "). Cargue los datos históricos (app.cargar-datos-historicos=true).");
        }

        double[][] crudos = filas.toArray(new double[0][]);
        double[][] transformados = new double[n][];
        for (int i = 0; i < n; i++) {
            transformados[i] = crudos[i].clone();
            for (int j = 0; j < VARIABLES.size(); j++) {
                if (VARIABLES.get(j).logaritmica()) transformados[i][j] = Math.log1p(transformados[i][j]);
            }
        }
        double[] pesos = VARIABLES.stream().mapToDouble(Variable::peso).toArray();
        double[][] z = Estandarizador.ajustar(transformados, pesos).transformar(transformados);

        // curva del codo y silueta para k = 2..8
        List<PuntoCurva> curva = new ArrayList<>();
        double mejorSilueta = -2;
        int kMax = Math.min(8, n - 1);
        for (int kk = 2; kk <= kMax; kk++) {
            KMeans.Resultado r = new KMeans(kk, corridas, 300, semilla).ajustar(z);
            double s = Metricas.silueta(z, r.etiquetas(), kk);
            curva.add(new PuntoCurva(kk, redondear(r.inercia(), 1), redondear(s, 3)));
            mejorSilueta = Math.max(mejorSilueta, s);
        }
        // k sugerido: el MAYOR k cuya silueta esté a menos del 10 % de la mejor (más detalle sin perder calidad)
        int kSugerido = 2;
        for (PuntoCurva p : curva) {
            if (p.silueta() >= 0.9 * mejorSilueta) kSugerido = p.k();
        }
        int kFinal = k == null || k < 2 ? kSugerido : Math.min(k, kMax);
        KMeans.Resultado modelo = new KMeans(kFinal, corridas, 300, semilla).ajustar(z);
        double silueta = Metricas.silueta(z, modelo.etiquetas(), kFinal);
        Pca.Proyeccion pca = Pca.proyectar(z, 2);

        // perfil (promedios en unidades originales) de cada grupo
        double[][] medias = new double[kFinal][VARIABLES.size()];
        int[] tam = modelo.tamanos();
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < VARIABLES.size(); j++) medias[modelo.etiquetas()[i]][j] += crudos[i][j] / tam[modelo.etiquetas()[i]];
        }
        Perfil[] nombres = nombrarGrupos(medias);

        // clientes
        List<Cliente> clientes = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            List<EstanciaML> lista = grupos.get(i);
            int seg = modelo.etiquetas()[i];
            LocalDate ultima = lista.stream().filter(EstanciaML::vendida).map(EstanciaML::salida).max(Comparator.naturalOrder()).orElse(null);
            String nombre = lista.get(lista.size() - 1).nombre();
            int canceladas = (int) lista.stream().filter(EstanciaML::cancelada).count();
            clientes.add(new Cliente(correos.get(i), nombre, seg, nombres[seg].nombre(), (int) crudos[i][0], canceladas,
                    redondear(crudos[i][1], 2), redondear(crudos[i][2], 2), redondear(crudos[i][3], 2),
                    redondear(crudos[i][4], 1), redondear(crudos[i][5], 2), ultima,
                    ultima == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(ultima, referencia)),
                    redondear(pca.puntos()[i][0], 3), redondear(pca.puntos()[i][1], 3)));
        }

        double ingresoTotal = clientes.stream().mapToDouble(Cliente::gasto).sum();
        List<Segmento> segmentos = new ArrayList<>();
        for (int c = 0; c < kFinal; c++) {
            final int seg = c;
            List<Cliente> delGrupo = clientes.stream().filter(x -> x.segmento() == seg).toList();
            List<EstanciaML> estanciasGrupo = new ArrayList<>();
            for (int i = 0; i < n; i++) if (modelo.etiquetas()[i] == seg) estanciasGrupo.addAll(grupos.get(i));
            double ingreso = delGrupo.stream().mapToDouble(Cliente::gasto).sum();
            Map<String, Double> perfil = new LinkedHashMap<>();
            for (int j = 0; j < VARIABLES.size(); j++) {
                double v = medias[c][j];
                String clave = VARIABLES.get(j).clave();
                boolean proporcion = clave.equals("entreSemana") || clave.equals("cancelacion") || clave.equals("corporativo");
                perfil.put(clave, proporcion ? redondear(v * 100, 1) : redondear(v, 2));
            }
            List<Cliente> principales = delGrupo.stream().sorted(Comparator.comparingDouble(Cliente::gasto).reversed()).limit(5).toList();
            segmentos.add(new Segmento(c, nombres[c].nombre(), nombres[c].descripcion(), nombres[c].acciones(), nombres[c].color(),
                    delGrupo.size(), redondear(100.0 * delGrupo.size() / n, 1), redondear(ingreso, 2),
                    redondear(ingresoTotal > 0 ? 100 * ingreso / ingresoTotal : 0, 1),
                    (int) estanciasGrupo.stream().filter(EstanciaML::vendida).count(), perfil,
                    redondear(delGrupo.stream().mapToLong(Cliente::diasSinVenir).average().orElse(0), 0),
                    moda(estanciasGrupo, EstanciaML::hotel), moda(estanciasGrupo, EstanciaML::tipo),
                    moda(estanciasGrupo, EstanciaML::origen), principales));
        }
        segmentos.sort(Comparator.comparingDouble(Segmento::ingreso).reversed());

        return new Resultado(kFinal, kSugerido, redondear(silueta, 3), redondear(modelo.inercia(), 1), modelo.iteraciones(),
                n, usadas, soloCanceladas, desde, hasta, VARIABLES, curva,
                new double[]{redondear(pca.varianzaExplicada()[0] * 100, 1), redondear(pca.varianzaExplicada()[1] * 100, 1)},
                segmentos, clientes);
    }

    /** Vector de características de un cliente, en el orden de {@link #VARIABLES}. */
    static double[] caracteristicas(String correo, List<EstanciaML> lista) {
        List<EstanciaML> vendidas = lista.stream().filter(EstanciaML::vendida).toList();
        double gasto = vendidas.stream().mapToDouble(EstanciaML::subtotal).sum();
        int nochesVendidas = vendidas.stream().mapToInt(EstanciaML::noches).sum();
        double tarifa = nochesVendidas > 0 ? gasto / nochesVendidas : 0;
        double noches = lista.stream().mapToInt(EstanciaML::noches).average().orElse(0);
        double anticipacion = lista.stream()
                .mapToLong(e -> Math.max(0, ChronoUnit.DAYS.between(e.registro().toLocalDate(), e.entrada()))).average().orElse(0);
        double huespedes = lista.stream().mapToInt(EstanciaML::huespedes).average().orElse(0);
        long entreSemana = lista.stream().filter(e -> e.entrada().getDayOfWeek().getValue() <= DayOfWeek.THURSDAY.getValue()).count();
        long canceladas = lista.stream().filter(EstanciaML::cancelada).count();
        // suavizado de Laplace: con una sola visita la proporción no salta a 0 o 1
        double pEntreSemana = (entreSemana + 1.0) / (lista.size() + 2.0);
        double pCancelacion = canceladas / (lista.size() + 1.0);
        String dominio = correo.contains("@") ? correo.substring(correo.indexOf('@') + 1) : "";
        double corporativo = dominio.isBlank() || DOMINIOS_PERSONALES.contains(dominio) ? 0 : 1;
        return new double[]{vendidas.size(), gasto, tarifa, noches, anticipacion, huespedes, pEntreSemana, pCancelacion, corporativo};
    }

    /**
     * Da nombre de negocio a cada grupo comparando sus promedios con los de los demás grupos (puntaje z entre grupos).
     * Se asigna de forma voraz el par (grupo, perfil) con mayor puntaje, sin repetir perfiles.
     */
    private static Perfil[] nombrarGrupos(double[][] medias) {
        int k = medias.length;
        int d = medias[0].length;
        double[][] zc = new double[k][d];
        for (int j = 0; j < d; j++) {
            double m = 0;
            for (double[] f : medias) m += f[j] / k;
            double s = 0;
            for (double[] f : medias) s += (f[j] - m) * (f[j] - m) / k;
            s = Math.sqrt(s);
            for (int c = 0; c < k; c++) zc[c][j] = s < 1e-12 ? 0 : (medias[c][j] - m) / s;
        }
        // índices: 0 frecuencia, 1 gasto, 2 tarifa, 3 noches, 4 anticipación, 5 huéspedes, 6 entre semana, 7 cancelación, 8 corporativo
        double[][] puntaje = new double[k][PERFILES.size()];
        for (int c = 0; c < k; c++) {
            double[] v = zc[c];
            puntaje[c][0] = 1.5 * v[8] + 0.5 * v[6];                        // corporativo
            puntaje[c][1] = v[0] - 1.0 * v[8] - 0.3 * v[2];                 // frecuente
            puntaje[c][2] = 1.3 * v[2] + 0.3 * v[4] - 0.3 * v[5];           // alta gama
            puntaje[c][3] = 1.3 * v[5] + 0.3 * v[3] - 0.2 * v[2];           // familia
            puntaje[c][4] = -v[0] - 0.6 * v[4] - 0.4 * v[1] - 0.3 * v[3];   // ocasional
        }
        Perfil[] asignado = new Perfil[k];
        boolean[] perfilUsado = new boolean[PERFILES.size()];
        for (int ronda = 0; ronda < Math.min(k, PERFILES.size()); ronda++) {
            int mc = -1;
            int mp = -1;
            double mejor = -Double.MAX_VALUE;
            for (int c = 0; c < k; c++) {
                if (asignado[c] != null) continue;
                for (int p = 0; p < PERFILES.size(); p++) {
                    if (!perfilUsado[p] && puntaje[c][p] > mejor) {
                        mejor = puntaje[c][p];
                        mc = c;
                        mp = p;
                    }
                }
            }
            asignado[mc] = PERFILES.get(mp);
            perfilUsado[mp] = true;
        }
        // si k > 5, los grupos restantes son variantes del perfil al que más se parecen
        int extra = 0;
        Map<String, Integer> variantes = new HashMap<>();
        for (int c = 0; c < k; c++) {
            if (asignado[c] != null) continue;
            int mp = 0;
            for (int p = 1; p < PERFILES.size(); p++) if (puntaje[c][p] > puntaje[c][mp]) mp = p;
            Perfil base = PERFILES.get(mp);
            int num = variantes.merge(base.nombre(), 2, (a, b) -> a + 1);
            asignado[c] = new Perfil(base.nombre() + " (variante " + num + ")", base.descripcion(), base.acciones(),
                    COLORES_EXTRA[extra++ % COLORES_EXTRA.length]);
        }
        return asignado;
    }

    private static String moda(List<EstanciaML> lista, java.util.function.Function<EstanciaML, String> campo) {
        Map<String, Integer> cuenta = new HashMap<>();
        for (EstanciaML e : lista) {
            String v = campo.apply(e);
            if (v != null) cuenta.merge(v, 1, Integer::sum);
        }
        return cuenta.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("—");
    }

    static double redondear(double v, int decimales) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return 0;
        double f = Math.pow(10, decimales);
        return Math.round(v * f) / f;
    }

    /** Solo para depuración: imprime una matriz. */
    static String texto(double[] v) {
        return Arrays.toString(Arrays.stream(v).map(x -> redondear(x, 2)).toArray());
    }
}
