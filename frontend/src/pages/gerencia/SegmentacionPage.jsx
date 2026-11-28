import { useEffect, useMemo, useState } from "react";
import { gerenciaApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaCorta, fechaHora, formatoMoneda } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import { useNotificar } from "../../components/Notificaciones";
import GraficaDispersion, { FIGURAS, Figura } from "../../components/GraficaDispersion";
import GraficaCategorias from "../../components/GraficaCategorias";
import Pagination from "../../components/Pagination";

const POR_PAGINA = 15;
// figura fija por perfil de negocio (sigue a la entidad, no al orden)
const FIGURA_PERFIL = { "Corporativos": "circulo", "Frecuentes leales": "cuadro", "Alta gama": "rombo", "Familias vacacionales": "triangulo", "Ocasionales": "cruz" };
const figuraDe = (nombre, i) => FIGURA_PERFIL[nombre] || FIGURA_PERFIL[nombre?.replace(/ \(variante \d+\)$/, "")] || FIGURAS[i % FIGURAS.length];

/** Cómo leer cada variable del perfil del grupo. */
const VAR = {
  frecuencia: (v) => `${v} estancias`,
  gasto: (v) => formatoMoneda(v),
  tarifa: (v) => `${formatoMoneda(v)}/noche`,
  noches: (v) => `${v} noches`,
  anticipacion: (v) => `${Math.round(v)} días antes`,
  huespedes: (v) => `${v} personas`,
  entreSemana: (v) => `${v} % entre semana`,
  cancelacion: (v) => `${v} % cancela`,
  corporativo: (v) => `${v} % correo de empresa`,
};

function exportarCsv(clientes) {
  const cab = ["correo", "nombre", "segmento", "estancias", "canceladas", "gasto", "tarifa_promedio", "noches_promedio", "anticipacion_dias", "personas", "ultima_estancia", "dias_sin_venir"];
  const filas = clientes.map((c) => [c.correo, c.nombre, c.nombreSegmento, c.estancias, c.canceladas, c.gasto, c.tarifaPromedio, c.nochesPromedio, c.anticipacion, c.huespedes, c.ultimaEstancia, c.diasSinVenir]);
  const texto = [cab, ...filas].map((f) => f.map((x) => `"${String(x ?? "").replace(/"/g, '""')}"`).join(",")).join("\n");
  const url = URL.createObjectURL(new Blob(["﻿" + texto], { type: "text/csv;charset=utf-8" }));
  const a = document.createElement("a");
  a.href = url;
  a.download = "segmentacion_clientes.csv";
  a.click();
  URL.revokeObjectURL(url);
}

/**
 * Machine Learning para el Gerente: segmentación de clientes con K-Means sobre el historial de reservaciones.
 * Muestra los perfiles encontrados (con su peso en el ingreso y acciones sugeridas), el mapa de clientes (PCA 2D),
 * la calidad del modelo (silueta) y la curva del codo para elegir k, y la tabla de clientes exportable.
 */
export default function SegmentacionPage() {
  const notificar = useNotificar();
  const [k, setK] = useState("");
  const [datos, setDatos] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);
  const [filtro, setFiltro] = useState("");
  const [busqueda, setBusqueda] = useState("");
  const [pagina, setPagina] = useState(1);

  async function cargar(kk = k, entrenar = false) {
    setCargando(true);
    setError(null);
    try {
      const r = entrenar ? await gerenciaApi.entrenar(kk || null) : await gerenciaApi.segmentacion(kk || null);
      setDatos(r);
      setK(String(r.resultado.k));
      setFiltro("");
      setPagina(1);
      if (entrenar) notificar("exito", `Modelo reentrenado: ${r.resultado.k} segmentos, silueta ${r.resultado.silueta}.`);
    } catch (e) {
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { cargar(""); }, []);

  const m = datos?.resultado;
  const grupos = useMemo(() => (m ? m.segmentos.map((s, i) => ({ id: s.id, nombre: s.nombre, color: s.color, figura: figuraDe(s.nombre, i) })) : []), [m]);
  const puntos = useMemo(() => (m ? m.clientes.map((c) => ({ x: c.x, y: c.y, grupo: c.segmento, titulo: c.nombre,
    detalle: `${c.estancias} estancias · ${formatoMoneda(c.gasto)}` })) : []), [m]);
  const clientes = useMemo(() => {
    if (!m) return [];
    const q = busqueda.trim().toLowerCase();
    return m.clientes.filter((c) => (filtro === "" || String(c.segmento) === filtro)
      && (!q || c.nombre.toLowerCase().includes(q) || c.correo.includes(q)))
      .sort((a, b) => b.gasto - a.gasto);
  }, [m, filtro, busqueda]);
  const figuraPorId = Object.fromEntries(grupos.map((g) => [g.id, g]));

  return (
    <div className="pagina adm">
      <h2>Segmentación de clientes (Machine Learning)</h2>
      <p className="adm-subtitulo">K-Means sobre el historial de reservaciones · qué tipos de clientes tiene el hotel y cuánto aporta cada uno</p>

      <form className="barra-filtros" onSubmit={(e) => { e.preventDefault(); cargar(k, false); }}>
        <label htmlFor="sg-k">Número de segmentos (k):</label>
        <select id="sg-k" value={k} onChange={(e) => setK(e.target.value)}>
          {[2, 3, 4, 5, 6, 7, 8].map((n) => <option key={n} value={n}>{n}{m && n === m.kSugerido ? " (sugerido)" : ""}</option>)}
        </select>
        <button type="submit" disabled={cargando}>Aplicar</button>
        <button type="button" className="btn-secundario" disabled={cargando} onClick={() => cargar(k, true)}>Reentrenar con datos actuales</button>
        <span className="espacio" />
        {datos && <span className="texto-tenue">Entrenado {fechaHora(datos.calculado)} · {datos.corridas} corridas</span>}
      </form>

      {cargando && !m && <Cargando texto="Entrenando el modelo…" />}
      {error && <ErrorCarga mensaje={error} onReintentar={() => cargar(k)} />}

      {m && (
        <>
          <div className="kpi-rejilla">
            <div className="kpi"><span className="kpi-etiqueta">Clientes analizados</span><strong>{m.clientesAnalizados.toLocaleString("es-MX")}</strong><small>{m.reservacionesAnalizadas.toLocaleString("es-MX")} reservaciones · {fechaCorta(m.desde)} a {fechaCorta(m.hasta)}</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Segmentos</span><strong>{m.k}</strong><small>sugerido por la silueta: {m.kSugerido}</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Calidad (silueta)</span><strong>{m.silueta.toLocaleString("es-MX")}</strong><small>de −1 a 1; arriba de 0.5 = grupos bien separados</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Solo cancelaciones</span><strong>{m.clientesSoloCancelaciones}</strong><small>sin estancias: fuera del modelo</small></div>
          </div>

          {/* --- segmentos */}
          <div className="sg-tarjetas">
            {m.segmentos.map((s, i) => (
              <article key={s.id} className="sg-tarjeta">
                <header>
                  <svg width="18" height="18" aria-hidden="true"><Figura figura={figuraDe(s.nombre, i)} cx={9} cy={9} r={6} color={s.color} /></svg>
                  <h3>{s.nombre}</h3>
                </header>
                <div className="sg-cifras">
                  <div><strong>{s.porcentajeClientes} %</strong><span>de los clientes ({s.clientes})</span></div>
                  <div><strong>{s.porcentajeIngreso} %</strong><span>del ingreso ({formatoMoneda(s.ingreso)})</span></div>
                </div>
                <div className="sg-barra" role="img" aria-label={`${s.porcentajeIngreso} % del ingreso`}>
                  <i style={{ width: `${s.porcentajeIngreso}%`, background: s.color }} />
                </div>
                <p>{s.descripcion}</p>
                <ul className="sg-perfil">
                  {Object.entries(s.perfil).map(([clave, v]) => <li key={clave}>{VAR[clave] ? VAR[clave](v) : `${clave}: ${v}`}</li>)}
                  <li>Última visita hace {Math.round(s.diasSinVenirPromedio)} días (promedio)</li>
                  <li>Prefiere {s.hotelPrincipal} · {s.tipoPrincipal} · canal {s.canalPrincipal}</li>
                </ul>
                <h4>Acciones sugeridas</h4>
                <ul className="sg-acciones">{s.acciones.map((a) => <li key={a}>{a}</li>)}</ul>
              </article>
            ))}
          </div>

          {/* --- mapa */}
          <section className="adm-panel">
            <h3>Mapa de clientes <small>PCA 2D · explica {m.varianzaExplicada[0] + m.varianzaExplicada[1]} % de la variación ({m.varianzaExplicada[0]} % + {m.varianzaExplicada[1]} %)</small></h3>
            <GraficaDispersion puntos={puntos} grupos={grupos} ejeX={`Componente 1 (${m.varianzaExplicada[0]} %)`} ejeY={`Componente 2 (${m.varianzaExplicada[1]} %)`}
              etiqueta="Mapa de clientes por segmento" />
            <p className="texto-tenue sg-nota">Cada punto es un cliente. El modelo usa las {m.variables.length} variables; el mapa solo las comprime a 2 dimensiones para dibujarlas.</p>
          </section>

          {/* --- elegir k: dos gráficas, una medida cada una */}
          <section className="adm-panel">
            <h3>¿Cuántos segmentos? <small>se prueban k = 2 a 8</small></h3>
            <div className="sg-dos">
              <div>
                <p className="adm-grafica-titulo">Silueta por k (más alto = grupos mejor separados)</p>
                <GraficaCategorias tipo="linea" puntos={m.curva.map((p) => ({ etiqueta: `k=${p.k}`, valor: p.silueta }))}
                  formato={(v) => Number(v).toFixed(3)} eje={(v) => Number(v).toFixed(2)} destacar={m.curva.findIndex((p) => p.k === m.k)} etiqueta="Silueta por número de segmentos" />
              </div>
              <div>
                <p className="adm-grafica-titulo">Inercia por k (método del codo)</p>
                <GraficaCategorias tipo="linea" puntos={m.curva.map((p) => ({ etiqueta: `k=${p.k}`, valor: p.inercia }))}
                  formato={(v) => Number(v).toLocaleString("es-MX")} destacar={m.curva.findIndex((p) => p.k === m.k)} etiqueta="Inercia por número de segmentos" />
              </div>
            </div>
            <p className="texto-tenue sg-nota">k sugerido = el mayor k cuya silueta queda a menos de 10 % de la mejor: más detalle de segmentos sin perder calidad.</p>
          </section>

          {/* --- variables */}
          <section className="adm-panel">
            <h3>Variables del modelo</h3>
            <div className="tabla-wrap">
              <table className="tabla-consulta adm-tabla">
                <thead><tr><th>Variable</th><th>Qué mide</th><th>Transformación</th><th className="derecha">Peso</th></tr></thead>
                <tbody>{m.variables.map((v) => (
                  <tr key={v.clave}><td>{v.nombre}</td><td>{v.descripcion}</td><td>{v.logaritmica ? "log(1+x) + z-score" : "z-score"}</td><td className="derecha">{v.peso}</td></tr>
                ))}</tbody>
              </table>
            </div>
          </section>

          {/* --- clientes */}
          <section className="adm-panel">
            <h3>Clientes por segmento <small>{clientes.length}</small></h3>
            <div className="barra-filtros sg-filtros">
              <select value={filtro} onChange={(e) => { setFiltro(e.target.value); setPagina(1); }} aria-label="Segmento">
                <option value="">Todos los segmentos</option>
                {m.segmentos.map((s) => <option key={s.id} value={s.id}>{s.nombre} ({s.clientes})</option>)}
              </select>
              <input type="text" placeholder="Nombre o correo…" value={busqueda} onChange={(e) => { setBusqueda(e.target.value); setPagina(1); }} />
              <span className="espacio" />
              <button type="button" className="btn-secundario" onClick={() => exportarCsv(clientes)}>Exportar CSV</button>
            </div>
            <div className="tabla-wrap">
              <table className="tabla-consulta adm-tabla">
                <thead><tr><th>Cliente</th><th>Segmento</th><th className="derecha">Estancias</th><th className="derecha">Gasto</th><th className="derecha">Tarifa prom.</th><th className="derecha">Noches prom.</th><th>Última estancia</th></tr></thead>
                <tbody>
                  {clientes.slice((pagina - 1) * POR_PAGINA, pagina * POR_PAGINA).map((c) => (
                    <tr key={c.correo}>
                      <td><strong>{c.nombre}</strong><br /><small className="texto-tenue">{c.correo}</small></td>
                      <td><span className="sg-celda-seg"><svg width="12" height="12" aria-hidden="true"><Figura figura={figuraPorId[c.segmento]?.figura} cx={6} cy={6} r={4} color={figuraPorId[c.segmento]?.color} /></svg>{c.nombreSegmento}</span></td>
                      <td className="derecha">{c.estancias}{c.canceladas ? <small className="texto-tenue"> (+{c.canceladas} canc.)</small> : null}</td>
                      <td className="derecha">{formatoMoneda(c.gasto)}</td>
                      <td className="derecha">{formatoMoneda(c.tarifaPromedio)}</td>
                      <td className="derecha">{c.nochesPromedio}</td>
                      <td>{fechaCorta(c.ultimaEstancia)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination porPagina={POR_PAGINA} total={clientes.length} paginaActual={pagina} cambiarPagina={setPagina} />
          </section>
        </>
      )}
    </div>
  );
}
