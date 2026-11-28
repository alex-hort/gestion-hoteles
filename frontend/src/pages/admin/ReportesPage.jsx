import { useEffect, useState } from "react";
import { adminApi, hotelesApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaCorta, formatoMoneda, hoyISO, porcentaje } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import GraficaSerie from "../../components/GraficaSerie";

const restar = (iso, dias) => {
  const [y, m, d] = iso.split("-").map(Number);
  const f = new Date(y, m - 1, d - dias);
  return `${f.getFullYear()}-${String(f.getMonth() + 1).padStart(2, "0")}-${String(f.getDate()).padStart(2, "0")}`;
};
const PERIODOS = [{ t: "7 días", n: 7 }, { t: "30 días", n: 30 }, { t: "90 días", n: 90 }];

/** Descarga el comparativo por sucursal como CSV (se abre en Excel). */
function exportarCsv(r) {
  const filas = [["Sucursal", "Habitaciones", "Noches disponibles", "Noches vendidas", "Ocupación %", "Ingreso habitaciones",
    "ADR", "RevPAR", "Ingresos con impuestos", "Reservaciones", "Canceladas", "Tasa cancelación %"]];
  [...r.porSucursal, r.total].forEach((x) => filas.push([x.hotel, x.habitaciones, x.nochesDisponibles, x.nochesVendidas, x.ocupacion,
    x.ingresoHabitaciones, x.adr, x.revpar, x.ingresosConImpuestos, x.reservaciones, x.canceladas, x.tasaCancelacion]));
  const csv = "﻿" + filas.map((f) => f.map((c) => `"${String(c).replace(/"/g, '""')}"`).join(",")).join("\n");
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  a.download = `indicadores_${r.desde}_${r.hasta}.csv`;
  a.click();
  URL.revokeObjectURL(a.href);
}

/** Reportes e indicadores: ocupación, RevPAR, ADR, ingresos comparativos por sucursal y tasa de cancelaciones. */
export default function ReportesPage() {
  const hoy = hoyISO();
  const [hoteles, setHoteles] = useState([]);
  const [idHotel, setIdHotel] = useState("");
  const [desde, setDesde] = useState(restar(hoy, 29));
  const [hasta, setHasta] = useState(hoy);
  const [r, setR] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);

  async function cargar(f = { idHotel, desde, hasta }) {
    setCargando(true);
    setError(null);
    try {
      setR(await adminApi.reportes(f));
    } catch (e) {
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
  }

  useEffect(() => { hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {}); }, []);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { cargar(); }, [idHotel]);

  function periodo(n) {
    const d = restar(hoy, n - 1);
    setDesde(d);
    setHasta(hoy);
    cargar({ idHotel, desde: d, hasta: hoy });
  }

  const t = r?.total;
  const maxIngreso = r ? Math.max(1, ...r.porSucursal.map((x) => Number(x.ingresoHabitaciones))) : 1;

  return (
    <div className="pagina adm">
      <h2>Reportes e indicadores</h2>
      <p className="adm-subtitulo">{r ? `${fechaCorta(r.desde)} – ${fechaCorta(r.hasta)} · ${r.dias} días` : " "}</p>

      <form className="barra-filtros" onSubmit={(e) => { e.preventDefault(); cargar(); }}>
        <label htmlFor="r-hotel">Sucursal:</label>
        <select id="r-hotel" value={idHotel} onChange={(e) => setIdHotel(e.target.value)}>
          <option value="">Ambas (comparativo)</option>
          {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
        </select>
        <label htmlFor="r-desde">Del</label>
        <input id="r-desde" type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} />
        <label htmlFor="r-hasta">al</label>
        <input id="r-hasta" type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} />
        <button type="submit">Calcular</button>
        <div className="adm-presets">
          {PERIODOS.map((p) => <button type="button" key={p.n} className="btn-secundario" onClick={() => periodo(p.n)}>{p.t}</button>)}
        </div>
        <span className="espacio" />
        {r && <button type="button" className="btn-aviso" onClick={() => exportarCsv(r)}>Exportar CSV</button>}
      </form>

      {cargando && !r && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={() => cargar()} />}

      {r && t && (
        <>
          <div className="kpi-rejilla">
            <div className="kpi destacado"><span className="kpi-etiqueta">Ocupación</span><strong>{porcentaje(t.ocupacion)}</strong><small>{t.nochesVendidas} de {t.nochesDisponibles} noches</small></div>
            <div className="kpi"><span className="kpi-etiqueta">RevPAR</span><strong>{formatoMoneda(t.revpar)}</strong><small>ingreso por habitación disponible</small></div>
            <div className="kpi"><span className="kpi-etiqueta">ADR</span><strong>{formatoMoneda(t.adr)}</strong><small>tarifa promedio diaria</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Ingreso por habitaciones</span><strong>{formatoMoneda(t.ingresoHabitaciones)}</strong><small>{formatoMoneda(t.ingresosConImpuestos)} con impuestos</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Tasa de cancelación</span><strong>{porcentaje(t.tasaCancelacion)}</strong><small>{t.canceladas} de {t.reservaciones} reservaciones</small></div>
          </div>

          <section className="adm-panel">
            <h3>Comparativo por sucursal</h3>
            <div className="tabla-wrap">
              <table className="tabla-consulta adm-tabla">
                <thead>
                  <tr><th>Sucursal</th><th className="derecha">Ocupación</th><th className="derecha">Noches vendidas</th>
                    <th className="derecha">ADR</th><th className="derecha">RevPAR</th><th>Ingreso por habitaciones</th>
                    <th className="derecha">Cancelación</th></tr>
                </thead>
                <tbody>
                  {r.porSucursal.map((x) => (
                    <tr key={x.idHotel}>
                      <td><strong>{x.hotel}</strong><br /><small className="texto-tenue">{x.habitaciones} habitaciones</small></td>
                      <td className="derecha">{porcentaje(x.ocupacion)}</td>
                      <td className="derecha">{x.nochesVendidas} / {x.nochesDisponibles}</td>
                      <td className="derecha">{formatoMoneda(x.adr)}</td>
                      <td className="derecha">{formatoMoneda(x.revpar)}</td>
                      <td>
                        <div className="adm-barra-celda">
                          <span className="barra-conteo"><div style={{ width: `${(Number(x.ingresoHabitaciones) / maxIngreso) * 100}%`, background: "#007F86" }} /></span>
                          <b>{formatoMoneda(x.ingresoHabitaciones)}</b>
                        </div>
                      </td>
                      <td className="derecha">{porcentaje(x.tasaCancelacion)}</td>
                    </tr>
                  ))}
                  {r.porSucursal.length > 1 && (
                    <tr className="adm-fila-total">
                      <td><strong>Total</strong></td><td className="derecha">{porcentaje(t.ocupacion)}</td>
                      <td className="derecha">{t.nochesVendidas} / {t.nochesDisponibles}</td><td className="derecha">{formatoMoneda(t.adr)}</td>
                      <td className="derecha">{formatoMoneda(t.revpar)}</td><td><b>{formatoMoneda(t.ingresoHabitaciones)}</b></td>
                      <td className="derecha">{porcentaje(t.tasaCancelacion)}</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
            <p className="pie-tabla">ADR = ingreso por habitaciones ÷ noches vendidas · RevPAR = ingreso por habitaciones ÷ noches disponibles
              (habitaciones fuera de mantenimiento × días) · Montos sin impuestos.</p>
          </section>

          <section className="adm-panel">
            <h3>Ocupación diaria</h3>
            <GraficaSerie tipo="linea" maximo={100} puntos={r.serie.map((p) => ({ fecha: p.fecha, valor: Number(p.ocupacion) }))}
              formato={porcentaje} etiqueta="Porcentaje de ocupación por día" />
          </section>

          <section className="adm-panel">
            <h3>Cobros en línea <small>{r.cobros.proveedor}</small></h3>
            <div className="adm-ingresos">
              <div><span>Aprobados</span><strong>{formatoMoneda(r.cobros.montoAprobado)}</strong><small>{r.cobros.aprobados} pagos</small></div>
              <div><span>Rechazados</span><strong>{formatoMoneda(r.cobros.montoRechazado)}</strong><small>{r.cobros.rechazados} intentos</small></div>
              <div><span>Reembolsados</span><strong>{formatoMoneda(r.cobros.montoReembolsado)}</strong><small>{r.cobros.reembolsados} reembolsos</small></div>
              <div><span>Pendientes</span><strong>{r.cobros.pendientes}</strong><small>en proceso</small></div>
            </div>
          </section>
        </>
      )}
    </div>
  );
}
