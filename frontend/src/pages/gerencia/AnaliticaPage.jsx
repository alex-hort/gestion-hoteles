import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { gerenciaApi, hotelesApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaCorta, formatoMoneda, porcentaje } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import GraficaCategorias from "../../components/GraficaCategorias";

const dinero = (v) => formatoMoneda(v);
const dineroCompacto = (v) => (v >= 1e6 ? `$${(v / 1e6).toLocaleString("es-MX", { maximumFractionDigits: 1 })}M` : `$${Math.round(v / 1000).toLocaleString("es-MX")}K`);

/** Barras horizontales de una mezcla (canal, tipo, sucursal, día). Texto en tinta; la barra solo indica magnitud. */
function Mezcla({ titulo, filas, campo = "porcentaje" }) {
  const max = Math.max(1, ...filas.map((f) => f[campo]));
  return (
    <section className="adm-panel an-mezcla">
      <h3>{titulo}</h3>
      <ul className="adm-estados">
        {filas.map((f) => (
          <li key={f.nombre}>
            <span className="adm-estado-nombre">{f.nombre}</span>
            <span className="adm-estado-barra"><i style={{ width: `${(f[campo] / max) * 100}%`, background: "#2a78d6" }} /></span>
            <b>{f.porcentaje} %</b>
          </li>
        ))}
      </ul>
      <p className="texto-tenue an-nota">{filas.reduce((a, f) => a + f.reservaciones, 0).toLocaleString("es-MX")} estancias vendidas</p>
    </section>
  );
}

/**
 * Analítica histórica del Gerente (2020 → hoy): evolución anual de ingresos, ocupación, ADR y cancelación,
 * estacionalidad por mes, mezcla por canal / tipo / sucursal / día de llegada y tiempo de espera en recepción.
 */
export default function AnaliticaPage() {
  const [hoteles, setHoteles] = useState([]);
  const [idHotel, setIdHotel] = useState("");
  const [d, setD] = useState(null);
  const [error, setError] = useState(null);
  const [cargando, setCargando] = useState(true);

  async function cargar() {
    setCargando(true);
    setError(null);
    try {
      setD(await gerenciaApi.analitica(idHotel || null));
    } catch (e) {
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
  }
  useEffect(() => { hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {}); }, []);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { cargar(); }, [idHotel]);

  const t = d?.totales;
  const mejorMes = d ? d.estacionalidad.reduce((m, x) => (x.ocupacionPromedio > m.ocupacionPromedio ? x : m), d.estacionalidad[0]) : null;
  const peorMes = d ? d.estacionalidad.reduce((m, x) => (x.ocupacionPromedio < m.ocupacionPromedio ? x : m), d.estacionalidad[0]) : null;
  const espera = d?.esperaRecepcion || [];

  return (
    <div className="pagina adm">
      <h2>Analítica histórica</h2>
      <p className="adm-subtitulo">{d ? `${fechaCorta(d.desde)} a ${fechaCorta(d.hasta)}` : " "} · {idHotel ? hoteles.find((h) => String(h.id) === idHotel)?.nombre : "ambas sucursales"} · ingresos sin impuestos, reconocidos por noche</p>

      <div className="barra-filtros">
        <label htmlFor="an-hotel">Sucursal:</label>
        <select id="an-hotel" value={idHotel} onChange={(e) => setIdHotel(e.target.value)}>
          <option value="">Todas</option>
          {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
        </select>
        <span className="espacio" />
        <Link className="adm-enlace" to="/gerencia/segmentacion">Segmentación de clientes (ML) →</Link>
      </div>

      {cargando && !d && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={cargar} />}

      {d && (
        <>
          <div className="kpi-rejilla">
            <div className="kpi"><span className="kpi-etiqueta">Ingreso por hospedaje</span><strong>{dineroCompacto(Number(t.ingreso))}</strong><small>{formatoMoneda(t.ingreso)}</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Noches vendidas</span><strong>{t.nochesVendidas.toLocaleString("es-MX")}</strong><small>{t.reservaciones.toLocaleString("es-MX")} reservaciones</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Tarifa promedio (ADR)</span><strong>{formatoMoneda(t.adr)}</strong><small>por noche vendida</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Clientes únicos</span><strong>{t.clientesUnicos.toLocaleString("es-MX")}</strong><small>con al menos una estancia</small></div>
            <div className="kpi destacado"><span className="kpi-etiqueta">Cancelación</span><strong>{porcentaje(t.tasaCancelacion)}</strong><small>de todo el periodo</small></div>
          </div>

          <section className="adm-panel">
            <h3>Ingreso por hospedaje por año <small>MXN sin impuestos{d.porAnio.at(-1)?.anio === new Date().getFullYear() ? " · el año en curso, acumulado a hoy" : ""}</small></h3>
            <GraficaCategorias puntos={d.porAnio.map((a) => ({ etiqueta: String(a.anio), valor: Number(a.ingreso),
              detalle: `${a.nochesVendidas.toLocaleString("es-MX")} noches · ocupación ${a.ocupacion} %` }))}
              formato={dinero} eje={(v) => dineroCompacto(v)} etiqueta="Ingreso por año" />
            <div className="tabla-wrap">
              <table className="tabla-consulta adm-tabla">
                <thead><tr><th>Año</th><th className="derecha">Reservaciones</th><th className="derecha">Noches</th><th className="derecha">Ingreso</th><th className="derecha">ADR</th><th className="derecha">Ocupación</th><th className="derecha">Cancelación</th><th className="derecha">Crecimiento</th></tr></thead>
                <tbody>
                  {d.porAnio.map((a) => (
                    <tr key={a.anio}>
                      <td><strong>{a.anio}</strong></td><td className="derecha">{a.reservaciones}</td><td className="derecha">{a.nochesVendidas.toLocaleString("es-MX")}</td>
                      <td className="derecha">{formatoMoneda(a.ingreso)}</td><td className="derecha">{formatoMoneda(a.adr)}</td>
                      <td className="derecha">{porcentaje(a.ocupacion)}</td><td className="derecha">{porcentaje(a.tasaCancelacion)}</td>
                      <td className="derecha">{a.crecimientoIngreso === null ? "—" : `${a.crecimientoIngreso > 0 ? "▲" : "▼"} ${Math.abs(a.crecimientoIngreso)} %`}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <p className="texto-tenue an-nota">Crecimiento contra el año anterior; el año en curso se compara con el mismo periodo (1 de enero a hoy) del año anterior. 2020–2021 reflejan la caída por la pandemia.</p>
          </section>

          <section className="adm-panel">
            <h3>Estacionalidad: ocupación promedio por mes <small>{mejorMes && `más alta en ${mejorMes.nombre.toLowerCase()} (${mejorMes.ocupacionPromedio} %), más baja en ${peorMes.nombre.toLowerCase()} (${peorMes.ocupacionPromedio} %)`}</small></h3>
            <GraficaCategorias puntos={d.estacionalidad.map((m) => ({ etiqueta: m.nombre.slice(0, 3), valor: m.ocupacionPromedio,
              detalle: `${formatoMoneda(m.ingresoPromedio)} de ingreso promedio` }))}
              formato={(v) => `${v} %`} eje={(v) => `${v}%`} etiqueta="Ocupación promedio por mes" />
          </section>

          <div className="an-rejilla">
            <Mezcla titulo="Canal de la reservación" filas={d.porCanal} />
            <Mezcla titulo="Tipo de habitación" filas={d.porTipo} />
            <Mezcla titulo="Sucursal" filas={d.porSucursal} />
            <Mezcla titulo="Día de llegada" filas={d.porDiaLlegada} />
          </div>

          <section className="adm-panel">
            <h3>Espera en recepción por año <small>minutos promedio del registro de llegada al check-in (huéspedes sin reservación)</small></h3>
            {espera.length === 0 ? <p className="texto-tenue">Aún no hay registros de llegada con check-in.</p> : (
              <>
                <GraficaCategorias puntos={espera.map((e) => ({ etiqueta: String(e.anio), valor: e.esperaPromedioMin, detalle: `${e.llegadas} llegadas` }))}
                  formato={(v) => `${v} min`} eje={(v) => `${v}`} etiqueta="Espera promedio en recepción por año" />
                <p className="texto-tenue an-nota">Datos 2020–2026 simulados: el registro digital de llegada (desde agosto de 2025) reduce la espera; las llegadas nuevas se miden en tiempo real.</p>
              </>
            )}
          </section>
        </>
      )}
    </div>
  );
}
