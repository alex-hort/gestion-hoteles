import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { hotelesApi, reservacionesApi, urlImagen } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { ESTADOS_RESERVACION, fechaCorta, fechaHora, formatoMoneda, hoyISO, slug } from "../../utils/formato";
import { useNotificar } from "../../components/Notificaciones";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import { OrigenBadge, PagoBadge, ReservacionBadge } from "../../components/EstadoBadge";
import Modal from "../../components/Modal";
import Pagination from "../../components/Pagination";
import { abrirAsistente } from "../../components/asistente/AsistenteFlotante";
import { useSesion } from "../../auth/Sesion";

const POR_PAGINA = 8;
const IMAGENES = ["/images/parrall.jpg", "/images/background.jpg", "/images/bg.jpg"];

/** Texto de confirmación de cada acción de "Update Booking". */
const ACCIONES = {
  confirmar: { titulo: "Confirmar reservación", boton: "Sí, confirmar", texto: (r) => `¿Confirmar la reservación ${r.folio} de ${r.nombreHuesped}? Úselo cuando el huésped paga en recepción; se generará su código de confirmación.` },
  checkIn: { titulo: "Registrar check-in", boton: "Sí, registrar llegada", texto: (r) => `¿Registrar la llegada de ${r.nombreHuesped} (folio ${r.folio})? La habitación ${r.numeroHabitacion} pasará a Ocupada.` },
  finalizar: { titulo: "Registrar check-out", boton: "Sí, finalizar estancia", texto: (r) => `¿Finalizar la estancia de ${r.nombreHuesped} (folio ${r.folio})? La habitación ${r.numeroHabitacion} quedará disponible.` },
  cancelar: { titulo: "Cancelar reservación", boton: "Sí, cancelar", texto: (r) => `¿Cancelar la reservación ${r.folio} de ${r.nombreHuesped}? Las fechas quedarán libres${r.estadoPago === "Pagado" ? " y se reembolsará el pago en línea" : ""}.` },
};

/**
 * ADMIN (Manage Bookings): todas las reservaciones de ambas sucursales, búsqueda por código/folio, nombre o rango de fechas
 * y actualización de estado (confirmar, check-in, check-out, cancelar).
 * HUÉSPED: solo sus reservaciones, con «Pagar ahora» (si está retenida), su recibo y la cancelación antes de llegar.
 */
export default function ReservacionesPage() {
  const notificar = useNotificar();
  // veTodo: personal (el gerente solo lectura); opera: admin y recepción (confirmar, check-in, check-out, cancelar)
  const { veTodo, opera } = useSesion();
  const esAdmin = veTodo;
  const navegar = useNavigate();
  const [hoteles, setHoteles] = useState([]);
  const [reservaciones, setReservaciones] = useState([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);

  const [filtroHotel, setFiltroHotel] = useState("");
  const [filtroEstado, setFiltroEstado] = useState("");
  const [busqueda, setBusqueda] = useState("");
  const [desde, setDesde] = useState("");
  const [hasta, setHasta] = useState("");
  const [pagina, setPagina] = useState(1);
  const [detalle, setDetalle] = useState(null);
  const [accion, setAccion] = useState(null); // { tipo, r }
  const [errorAccion, setErrorAccion] = useState(null);
  const [procesando, setProcesando] = useState(false);

  async function cargar(filtros = { idHotel: filtroHotel, estado: filtroEstado, q: busqueda.trim(), desde, hasta }) {
    setCargando(true);
    setError(null);
    try {
      setReservaciones(await reservacionesApi.listar(esAdmin ? filtros : {}));
    } catch (e) {
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
  }

  useEffect(() => {
    if (esAdmin) hotelesApi.listar().then(setHoteles).catch(() => {});
    cargar();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  // hotel y estado filtran al instante; texto y fechas con el botón Buscar
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { if (esAdmin) { setPagina(1); cargar(); } }, [filtroHotel, filtroEstado]);

  const visibles = reservaciones.slice((pagina - 1) * POR_PAGINA, pagina * POR_PAGINA);
  const conteo = useMemo(() => {
    const c = {};
    reservaciones.forEach((r) => { c[r.estado] = (c[r.estado] || 0) + 1; });
    return c;
  }, [reservaciones]);

  const hoy = hoyISO();
  const retenida = (r) => r.estado === "Pendiente de pago" && r.retencionExpira && new Date(r.retencionExpira) > new Date();
  const permitidas = (r) => {
    const a = [];
    if (opera) {
      if (["Pendiente de pago", "Expirada", "Pago rechazado"].includes(r.estado) && r.fechaSalida > hoy) a.push("confirmar");
      if (r.estado === "Confirmada" && r.fechaEntrada <= hoy && r.fechaSalida > hoy) a.push("checkIn");
      if (r.estado === "Hospedada" || (r.estado === "Confirmada" && r.fechaEntrada < hoy)) a.push("finalizar");
      if (["Confirmada", "Hospedada", "Pendiente de pago"].includes(r.estado)) a.push("cancelar");
    } else if (!veTodo && ["Confirmada", "Pendiente de pago"].includes(r.estado) && r.fechaEntrada > hoy) {
      a.push("cancelar");
    }
    return a;
  };

  async function ejecutarAccion() {
    setProcesando(true);
    setErrorAccion(null);
    try {
      const { tipo, r } = accion;
      const hecho = await reservacionesApi[tipo](r.id);
      const textos = { confirmar: `confirmada (código ${hecho.codigoConfirmacion})`, checkIn: "con check-in registrado", finalizar: "finalizada (check-out)", cancelar: "cancelada" };
      notificar("exito", `Reservación ${r.folio} ${textos[tipo]}.`);
      setAccion(null);
      setDetalle(null);
      cargar();
    } catch (e) {
      setErrorAccion(extraerError(e).mensaje);
    } finally {
      setProcesando(false);
    }
  }

  function limpiar() {
    setBusqueda(""); setDesde(""); setHasta(""); setFiltroHotel(""); setFiltroEstado(""); setPagina(1);
    cargar({});
  }

  const etiquetaBoton = { confirmar: "Confirmar", checkIn: "Check-in", finalizar: "Check-out", cancelar: "Cancelar" };
  const claseBoton = { confirmar: "btn-confirmar", checkIn: "edit-room-button", finalizar: "edit-room-button", cancelar: "btn-peligro" };

  return (
    <div className="pagina">
      <h2>{esAdmin ? "Reservaciones" : "Mis reservaciones"}</h2>

      <div className="barra-filtros">
        {ESTADOS_RESERVACION.filter((e) => conteo[e]).map((e) => (
          <span key={e} className={`badge res-${slug(e)}`}>{e}: {conteo[e]}</span>
        ))}
        {reservaciones.length === 0 && !cargando && <span className="texto-tenue">Sin reservaciones</span>}
        <span className="espacio" />
        <button className="add-room-button" style={{ float: "none", margin: 0 }} onClick={() => navegar("/reservaciones/nueva")}>Nueva reservación</button>
      </div>

      {esAdmin && (
        <>
          <div className="barra-filtros">
            <label>Hotel:</label>
            <select value={filtroHotel} onChange={(e) => setFiltroHotel(e.target.value)}>
              <option value="">Ambas sucursales</option>
              {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
            </select>
            <label>Estado:</label>
            <select value={filtroEstado} onChange={(e) => setFiltroEstado(e.target.value)}>
              <option value="">Todos</option>
              {ESTADOS_RESERVACION.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
          </div>
          <form className="barra-filtros" onSubmit={(e) => { e.preventDefault(); setPagina(1); cargar(); }}>
            <label htmlFor="b-q">Buscar:</label>
            <input id="b-q" type="text" placeholder="Código de confirmación, folio, nombre o correo…" value={busqueda}
              onChange={(e) => setBusqueda(e.target.value)} style={{ width: 340 }} />
            <label htmlFor="b-desde">Estancia del</label>
            <input id="b-desde" type="date" value={desde} onChange={(e) => setDesde(e.target.value)} />
            <label htmlFor="b-hasta">al</label>
            <input id="b-hasta" type="date" value={hasta} min={desde || undefined} onChange={(e) => setHasta(e.target.value)} />
            <button type="submit">Buscar</button>
            <button type="button" className="btn-secundario" onClick={limpiar}>Limpiar</button>
          </form>
        </>
      )}
      {!esAdmin && (
        <div className="barra-filtros">
          <span className="espacio" />
          <button type="button" className="enlace-ia" onClick={() => abrirAsistente("Quiero hacer una reservación")}>✦ Reservar con el asistente de IA</button>
        </div>
      )}

      {cargando && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={() => cargar()} />}

      {!cargando && !error && (
        reservaciones.length === 0 ? (
          <SinDatos icono="📅">{esAdmin ? "Ninguna reservación coincide con la búsqueda." : "Aún no tiene reservaciones. ¡Reserve su próxima estancia!"}</SinDatos>
        ) : (
          <>
            <section className="room-results">
              <div className="room-list">
                {visibles.map((r, i) => (
                  <div className={`room-list-item ${["Cancelada", "Expirada", "Pago rechazado"].includes(r.estado) ? "res-apagada" : ""}`} key={r.id}>
                    <img className="room-list-item-image" src={urlImagen(r.imagenUrl) || IMAGENES[i % IMAGENES.length]} alt={`Habitación ${r.numeroHabitacion}`} />
                    <div className="room-details">
                      <h3>{r.folio} · {r.nombreHuesped}</h3>
                      {r.codigoConfirmacion && <p><strong>Código de confirmación:</strong> <span className="res-codigo">{r.codigoConfirmacion}</span></p>}
                      <p><strong>Hotel:</strong> {r.hotel} · <strong>Habitación:</strong> {r.numeroHabitacion} ({r.tipo})</p>
                      <p><strong>Estancia:</strong> {fechaCorta(r.fechaEntrada)} → {fechaCorta(r.fechaSalida)} · {r.noches} {r.noches === 1 ? "noche" : "noches"} · 👤 {r.huespedes}</p>
                      <p><strong>Total:</strong> {formatoMoneda(r.total)} <span className="texto-tenue">({formatoMoneda(r.subtotal)} + {formatoMoneda(r.impuestos)} de impuestos)</span></p>
                      <p className="res-insignias">
                        <ReservacionBadge estado={r.estado} />
                        <PagoBadge estado={r.estadoPago} />
                        {esAdmin && <OrigenBadge origen={r.origen} />}
                      </p>
                      {retenida(r) && <p className="res-retencion">Apartada hasta las {String(r.retencionExpira).slice(11, 16)} h: complete el pago para confirmarla.</p>}
                    </div>
                    <div className="book-now-div">
                      {!esAdmin && retenida(r) && <Link className="update-button res-pagar" to={`/pago/${r.id}`}>Pagar ahora</Link>}
                      {["Pagado", "Reembolsado"].includes(r.estadoPago) && <Link className="btn-secundario res-enlace" to={`/reservaciones/${r.id}/recibo`}>Ver recibo</Link>}
                      <button className="btn-secundario" onClick={() => setDetalle(r)}>Ver detalle</button>
                      {permitidas(r).map((t) => (
                        <button key={t} className={claseBoton[t]} onClick={() => { setErrorAccion(null); setAccion({ tipo: t, r }); }}>{etiquetaBoton[t]}</button>
                      ))}
                    </div>
                  </div>
                ))}
              </div>
            </section>
            <Pagination porPagina={POR_PAGINA} total={reservaciones.length} paginaActual={pagina} cambiarPagina={setPagina} />
          </>
        )
      )}

      <Modal abierto={!!detalle} titulo={detalle ? `Reservación ${detalle.folio}` : ""} onCerrar={() => setDetalle(null)}
        pie={<button onClick={() => setDetalle(null)}>Cerrar</button>}>
        {detalle && (
          <dl>
            <dt>Código</dt><dd>{detalle.codigoConfirmacion || "— (se genera al confirmar)"}</dd>
            <dt>Huésped</dt><dd>{detalle.nombreHuesped}</dd>
            <dt>Correo</dt><dd>{detalle.correoHuesped}</dd>
            <dt>Teléfono</dt><dd>{detalle.telefonoHuesped || "—"}</dd>
            <dt>Hotel</dt><dd>{detalle.hotel} ({detalle.ciudad})</dd>
            <dt>Habitación</dt><dd>{detalle.numeroHabitacion} · piso {detalle.piso} · {detalle.tipo}</dd>
            <dt>Huéspedes</dt><dd>{detalle.huespedes} de {detalle.capacidad} posibles</dd>
            <dt>Entrada</dt><dd>{fechaCorta(detalle.fechaEntrada)}</dd>
            <dt>Salida</dt><dd>{fechaCorta(detalle.fechaSalida)}</dd>
            <dt>Tarifa</dt><dd>{detalle.noches} × {formatoMoneda(detalle.precioNoche)} = {formatoMoneda(detalle.subtotal)}</dd>
            <dt>Impuestos</dt><dd>{formatoMoneda(detalle.impuestos)}</dd>
            <dt>Total</dt><dd><strong>{formatoMoneda(detalle.total)}</strong></dd>
            <dt>Estado</dt><dd><ReservacionBadge estado={detalle.estado} /></dd>
            <dt>Pago</dt><dd><PagoBadge estado={detalle.estadoPago} /> {detalle.metodoPago && <small className="texto-tenue">{detalle.metodoPago}</small>}</dd>
            <dt>Origen</dt><dd><OrigenBadge origen={detalle.origen} /></dd>
            {detalle.notas && <><dt>Notas</dt><dd>{detalle.notas}</dd></>}
            <dt>Registrada</dt><dd>{fechaHora(detalle.fechaRegistro)}</dd>
          </dl>
        )}
      </Modal>

      <Modal abierto={!!accion} titulo={accion ? ACCIONES[accion.tipo].titulo : ""} onCerrar={() => setAccion(null)}
        pie={
          <>
            <button className="btn-secundario" onClick={() => setAccion(null)} disabled={procesando}>Volver</button>
            {!errorAccion && accion && (
              <button className={accion.tipo === "cancelar" ? "btn-peligro" : ""} onClick={ejecutarAccion} disabled={procesando}>
                {procesando ? "Procesando…" : ACCIONES[accion.tipo].boton}
              </button>
            )}
          </>
        }>
        {errorAccion ? <div className="modal-aviso-error">{errorAccion}</div> : accion && <p>{ACCIONES[accion.tipo].texto(accion.r)}</p>}
      </Modal>
    </div>
  );
}
