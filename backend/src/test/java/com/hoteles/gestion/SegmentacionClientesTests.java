package com.hoteles.gestion;

import com.hoteles.gestion.ml.KMeans;
import com.hoteles.gestion.ml.Metricas;
import com.hoteles.gestion.ml.SegmentacionClientes;
import com.hoteles.gestion.ml.SegmentacionClientes.EstanciaML;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Pruebas unitarias del módulo de Machine Learning (sin Spring ni base de datos). */
class SegmentacionClientesTests {

    @Test
    void kMeansSeparaDosGruposEvidentes() {
        double[][] x = {{0, 0}, {0.1, 0.2}, {0.2, 0.1}, {10, 10}, {10.1, 9.9}, {9.8, 10.2}};
        KMeans.Resultado r = new KMeans(2, 5, 100, 1L).ajustar(x);
        assertThat(r.etiquetas()[0]).isEqualTo(r.etiquetas()[1]).isEqualTo(r.etiquetas()[2]);
        assertThat(r.etiquetas()[3]).isEqualTo(r.etiquetas()[4]).isEqualTo(r.etiquetas()[5]);
        assertThat(r.etiquetas()[0]).isNotEqualTo(r.etiquetas()[3]);
        assertThat(Metricas.silueta(x, r.etiquetas(), 2)).isGreaterThan(0.9);
        // determinista: misma semilla, mismo resultado
        assertThat(new KMeans(2, 5, 100, 1L).ajustar(x).inercia()).isEqualTo(r.inercia());
    }

    @Test
    void recuperaLosPerfilesSimuladosDelHistorico() throws Exception {
        List<EstanciaML> lista = new ArrayList<>();
        Map<String, String> perfil = new HashMap<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                new ClassPathResource("historico/reservaciones_2020_2026.csv").getInputStream(), StandardCharsets.UTF_8))) {
            String[] h = in.readLine().split(",");
            Map<String, Integer> ix = new HashMap<>();
            for (int i = 0; i < h.length; i++) ix.put(h[i], i);
            String l;
            while ((l = in.readLine()) != null) {
                String[] c = l.split(",", -1);
                String estado = c[ix.get("estado")];
                lista.add(new EstanciaML(c[ix.get("correo")], c[ix.get("nombre")], estado.equals("Finalizada"), estado.equals("Cancelada"),
                        LocalDate.parse(c[ix.get("fecha_entrada")]), LocalDate.parse(c[ix.get("fecha_salida")]),
                        LocalDateTime.parse(c[ix.get("fecha_registro")]), Integer.parseInt(c[ix.get("noches")]),
                        Double.parseDouble(c[ix.get("subtotal")]), Integer.parseInt(c[ix.get("huespedes")]),
                        c[ix.get("origen")], c[ix.get("hotel")], c[ix.get("tipo")]));
                perfil.put(c[ix.get("correo")].toLowerCase(), c[ix.get("perfil_simulado")]);
            }
        }
        assertThat(lista).hasSize(2000);
        SegmentacionClientes.Resultado r = new SegmentacionClientes().ejecutar(lista, 5, LocalDate.of(2026, 11, 16));
        assertThat(r.k()).isEqualTo(5);
        assertThat(r.kSugerido()).isEqualTo(5);
        // pureza: % de clientes cuyo grupo coincide con el perfil mayoritario del grupo (el modelo nunca ve el perfil)
        Map<String, Map<String, Integer>> tabla = new HashMap<>();
        for (SegmentacionClientes.Cliente c : r.clientes()) {
            tabla.computeIfAbsent(c.nombreSegmento(), x -> new HashMap<>()).merge(perfil.get(c.correo()), 1, Integer::sum);
        }
        int puros = tabla.values().stream().mapToInt(m -> m.values().stream().max(Integer::compare).orElse(0)).sum();
        assertThat((double) puros / r.clientesAnalizados()).isGreaterThan(0.95);
        assertThat(tabla.get("Corporativos")).containsOnlyKeys("Corporativo");
    }
}
