import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { adminApi, hotelesApi, reservacionesApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaCorta, fechaLarga, formatoMoneda, porcentaje, slug } from "../../utils/formato";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import { PagoBadge, ReservacionBadge } from "../../components/EstadoBadge";
import { useNotificar } from "../../components/Notificaciones";
import GraficaSerie from "../../components/GraficaSerie";
import ConsolaIA from "../../components/asistente/ConsolaIA";

/** Tabla compacta de movimientos del día con su acción (check-in / check-out). */
function Movimientos({ titulo, lista, accion, onAccion, procesando, vacio }) {
  return (
    <section className="adm-panel">
      <h3>{titulo} <small>{lista.length}</small></h3>
      {lista.length === 0 ? <p className="texto-tenue adm-vacio">{vacio}</p> : (
        <div className="tabla-wrap">
          <table className="tabla-consulta adm-tabla">
            <thead><tr><th>Folio</th><th>Huésped</th><th>Hotel · Hab.</th><th>Estancia</th><th>Estado</th><th /></tr></thead>
            <tbody>
              {lista.map((r) => (
                <tr key={r.id}>
                  <td><strong>{r.folio}</strong></td>
                  <td>{r.nombreHuesped}</td>
                  <td>{r.hotel} · {r.numeroHabitacion}</td>
                  <td>{fechaCorta(r.fechaEntrada)} → {fechaCorta(r.fechaSalida)}</td>
                  <td><ReservacionBadge estado={r.estado} /></td>
                  <td className="derecha">
                    {accion(r) && (
                      <button className="adm-accion" disabled={procesando === r.id} onClick={() => onAccion(r)}>
                        {procesando === r.id ? "…" : accion(r)}
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

/**
 * Dashboard del administrador: reservaciones del día, llegadas y salidas programadas, ocupación por sucursal,
 * ingresos del periodo y distribución por estado. Filtro general por sucursal.
 */
export default function DashboardPage() {
  const notificar = useNotificar();
  const [hoteles, setHoteles] = useState([]);
  const [idHotel, setIdHotel] = useState("");
  const [desde, setDesde] = useState("");
  const [hasta, setHasta] = useState("");
  const [datos, setDatos] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);
  const [procesando, setProcesando] = useState(null);

  async function cargar() {
    setCargando(true);
    setError(null);
    try {
      setDatos(await adminApi.dashboard({ idHotel, desde, hasta }));
    } catch (e) {
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
  }

  useEffect(() => { hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {}); }, []);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { cargar(); }, [idHotel]);

  async function mover(r, tipo) {
    setProcesando(r.id);
    try {
      if (tipo === "in") await reservacionesApi.checkIn(r.id);
      else await reservacionesApi.finalizar(r.id);
      notificar("exito", `${tipo === "in" ? "Check-in" : "Check-out"} de ${r.nombreHuesped} (${r.folio}) registrado.`);
      cargar();
    } catch (e) {
      notificar("error", extraerError(e).mensaje);
    } finally {
      setProcesando(null);
    }
  }

  const d = datos;
  const totalEstados = d ? Object.values(d.porEstado).reduce((a, b) => a + b, 0) : 0;
  const maxEstado = d ? Math.max(1, ...Object.values(d.porEstado)) : 1;

  return (
    <div className="pagina adm">
      <h2>Dashboard</h2>
      <p className="adm-subtitulo">{d ? fechaLarga(d.hoy) : " "} · operación de {idHotel ? hoteles.find((h) => String(h.id) === idHotel)?.nombre : "ambas sucursales"}</p>

      <form className="barra-filtros" onSubmit={(e) => { e.preventDefault(); cargar(); }}>
        <label htmlFor="f-hotel">Sucursal:</label>
        <select id="f-hotel" value={idHotel} onChange={(e) => setIdHotel(e.target.value)}>
          <option value="">Todas</option>
          {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
        </select>
        <label htmlFor="f-desde">Ingresos del</label>
        <input id="f-desde" type="date" value={desde} onChange={(e) => setDesde(e.target.value)} />
        <label htmlFor="f-hasta">al</label>
        <input id="f-hasta" type="date" value={hasta} onChange={(e) => setHasta(e.target.value)} />
        <button type="submit">Aplicar</button>
        <span className="espacio" />
        <Link className="adm-enlace" to="/admin/reportes">Reportes e indicadores →</Link>
      </form>

      {cargando && !d && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={cargar} />}

      {d && (
        <>
          {/* --- hoy */}
          <div className="kpi-rejilla">
            <Link to="/reservaciones" className="kpi"><span className="kpi-etiqueta">Reservaciones del día</span><strong>{d.reservacionesDelDia}</strong><small>registradas hoy</small></Link>
            <a href="#llegadas" className="kpi"><span className="kpi-etiqueta">Llegadas (check-in)</span><strong>{d.llegadasHoy}</strong><small>{d.llegadasPendientes} pendientes</small></a>
            <a href="#salidas" className="kpi"><span className="kpi-etiqueta">Salidas (check-out)</span><strong>{d.salidasHoy}</strong><small>{d.salidasPendientes} pendientes</small></a>
            <div className="kpi"><span className="kpi-etiqueta">Huéspedes hospedados</span><strong>{d.hospedadosAhora}</strong><small>{d.retencionesActivas} retenciones de pago activas</small></div>
            <div className="kpi destacado"><span className="kpi-etiqueta">Ocupación esta noche</span><strong>{porcentaje(d.ocupacionGeneral)}</strong><small>habitaciones vendibles</small></div>
          </div>

          <ConsolaIA />

          {/* --- ocupación por sucursal */}
          <section className="adm-panel">
            <h3>Ocupación por sucursal</h3>
            <div className="adm-sucursales">
              {d.ocupacion.map((o) => (
                <div key={o.idHotel} className="adm-sucursal">
                  <div className="adm-sucursal-cabeza">
                    <div><strong>{o.hotel}</strong><span>{o.ciudad}</span></div>
                    <b>{porcentaje(o.porcentajeOcupacion)}</b>
                  </div>
                  <div className="barra-conteo" role="img" aria-label={`Ocupación ${porcentaje(o.porcentajeOcupacion)}`}>
                    <div style={{ width: `${Math.min(100, o.porcentajeOcupacion)}%`, background: "#007F86" }} />
                  </div>
                  <p>{o.ocupadasHoy} ocupadas · {o.disponiblesHoy} libres · {o.enMantenimiento} en mantenimiento · {o.habitaciones} en total</p>
                </div>
              ))}
            </div>
          </section>

          {/* --- ingresos */}
          <section className="adm-panel">
            <h3>Ingresos del periodo <small>{fechaCorta(d.desde)} – {fechaCorta(d.hasta)}</small></h3>
            <div className="adm-ingresos">
              <div><span>Hospedaje (sin impuestos)</span><strong>{formatoMoneda(d.ingresosPeriodo)}</strong></div>
              <div><span>Con IVA e ISH</span><strong>{formatoMoneda(d.ingresosConImpuestos)}</strong></div>
              <div><span>Cobrado en línea (Stripe)</span><strong>{formatoMoneda(d.cobradoEnLinea)}</strong></div>
              <div><span>Reservaciones registradas</span><strong>{d.reservacionesPeriodo}</strong></div>
            </div>
            <p className="adm-grafica-titulo">Ingreso por hospedaje por noche (MXN, sin impuestos)</p>
            <GraficaSerie puntos={d.serie.map((p) => ({ fecha: p.fecha, valor: Number(p.ingresos) }))} formato={formatoMoneda}
              etiqueta="Ingreso diario por hospedaje" />
          </section>

          {/* --- estados */}
          <section className="adm-panel">
            <h3>Reservaciones por estado <small>registradas en el periodo · {totalEstados}</small></h3>
            <ul className="adm-estados">
              {Object.entries(d.porEstado).map(([estado, n]) => (
                <li key={estado}>
                  <span className="adm-estado-nombre"><ReservacionBadge estado={estado} /></span>
                  <span className="adm-estado-barra"><i className={`res-${slug(estado)}`} style={{ width: `${(n / maxEstado) * 100}%` }} /></span>
                  <b>{n}</b>
                </li>
              ))}
            </ul>
          </section>

          <div id="llegadas">
            <Movimientos titulo="Llegadas de hoy" lista={d.llegadas} vacio="No hay llegadas programadas para hoy."
              accion={(r) => (r.estado === "Confirmada" ? "Check-in" : null)} onAccion={(r) => mover(r, "in")} procesando={procesando} />
          </div>
          <div id="salidas">
            <Movimientos titulo="Salidas de hoy" lista={d.salidas} vacio="No hay salidas programadas para hoy."
              accion={(r) => (r.estado === "Hospedada" || r.estado === "Confirmada" ? "Check-out" : null)} onAccion={(r) => mover(r, "out")} procesando={procesando} />
          </div>

          <section className="adm-panel">
            <h3>Registradas hoy <small>{d.nuevasHoy.length}</small></h3>
            {d.nuevasHoy.length === 0 ? <SinDatos icono="📅">Aún no hay reservaciones nuevas hoy.</SinDatos> : (
              <div className="tabla-wrap">
                <table className="tabla-consulta adm-tabla">
                  <thead><tr><th>Folio</th><th>Huésped</th><th>Hotel</th><th>Llegada</th><th className="derecha">Total</th><th>Estado</th><th>Pago</th></tr></thead>
                  <tbody>
                    {d.nuevasHoy.map((r) => (
                      <tr key={r.id}>
                        <td><strong>{r.folio}</strong></td><td>{r.nombreHuesped}</td><td>{r.hotel}</td>
                        <td>{fechaCorta(r.fechaEntrada)}</td><td className="derecha">{formatoMoneda(r.total)}</td>
                        <td><ReservacionBadge estado={r.estado} /></td><td><PagoBadge estado={r.estadoPago} /></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}
