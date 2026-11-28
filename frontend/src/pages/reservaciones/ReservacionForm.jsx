import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { hotelesApi, reservacionesApi, tiposApi, urlImagen } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_CORREO, REGEX_TELEFONO, fechaLarga, formatoMoneda } from "../../utils/formato";
import Calendario, { aISO, deISO, formatoFecha } from "../../components/Calendario";
import { useNotificar } from "../../components/Notificaciones";
import Campo from "../../components/Campo";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import Modal from "../../components/Modal";
import { useSesion } from "../../auth/Sesion";

const IMAGENES = ["/images/parrall.jpg", "/images/background.jpg", "/images/bg.jpg"];
const sumarDias = (iso, n) => { const d = deISO(iso); d.setDate(d.getDate() + n); return aISO(d); };
const HUESPED_VACIO = { nombreHuesped: "", correoHuesped: "", telefonoHuesped: "", notas: "" };

function validarHuesped(v) {
  const e = {};
  if (!v.nombreHuesped.trim()) e.nombreHuesped = "El nombre del huésped es obligatorio";
  if (!v.correoHuesped.trim()) e.correoHuesped = "El correo del huésped es obligatorio";
  else if (!REGEX_CORREO.test(v.correoHuesped.trim())) e.correoHuesped = "El correo electrónico tiene un formato incorrecto";
  if (v.telefonoHuesped.trim() && !REGEX_TELEFONO.test(v.telefonoHuesped.trim())) e.telefonoHuesped = "El teléfono no es válido (use de 10 a 15 dígitos)";
  return e;
}

/**
 * Reservación en pasos: (1) fechas y huéspedes, (2) elegir una habitación libre (con su cotización: noches, impuestos y
 * total), (3) datos del huésped. El HUÉSPED pasa después al pago con Stripe: al dar clic en «Reservar y pagar» la
 * habitación queda retenida unos minutos para que nadie más la reserve. El ADMIN registra la reservación ya confirmada
 * (cobro en recepción). El backend vuelve a validar todo (traslapes, retenciones, capacidad, hotel activo…).
 */
export default function ReservacionForm() {
  const [params] = useSearchParams();
  const navegar = useNavigate();
  const notificar = useNotificar();
  const hoy = aISO(new Date());

  const [entrada, setEntrada] = useState(params.get("entrada") >= hoy ? params.get("entrada") : hoy);
  const [salida, setSalida] = useState(() => {
    const s = params.get("salida");
    const e = params.get("entrada") >= hoy ? params.get("entrada") : hoy;
    return s && s > e ? s : sumarDias(e, 1);
  });
  const [huespedes, setHuespedes] = useState(Math.max(1, Number(params.get("huespedes")) || 2));
  const [idHotel, setIdHotel] = useState(params.get("hotel") || "");
  const [idTipo, setIdTipo] = useState(params.get("tipo") || "");
  const [calAbierto, setCalAbierto] = useState(false);

  const [hoteles, setHoteles] = useState([]);
  const [tipos, setTipos] = useState([]);
  const [libres, setLibres] = useState(null);
  const [buscando, setBuscando] = useState(false);
  const [errorBusqueda, setErrorBusqueda] = useState(null);
  const [elegida, setElegida] = useState(null);

  const { usuario, esHuesped, opera } = useSesion();
  const esAdmin = opera; // admin y recepción registran la reservación ya confirmada (cobro en mostrador)
  // Un huésped reserva normalmente para sí mismo: se precargan sus datos (puede cambiarlos)
  const datosPropios = esHuesped && usuario
    ? { ...HUESPED_VACIO, nombreHuesped: usuario.nombreCompleto, correoHuesped: usuario.correo, telefonoHuesped: usuario.telefono || "" }
    : HUESPED_VACIO;
  const [huesped, setHuesped] = useState(datosPropios);
  const [errores, setErrores] = useState({});
  const [guardando, setGuardando] = useState(false);
  const [creada, setCreada] = useState(null);
  const pasoHuesped = useRef(null);

  const noches = Math.max(1, Math.round((deISO(salida) - deISO(entrada)) / 86400000));

  async function buscar(preseleccion = null) {
    setBuscando(true);
    setErrorBusqueda(null);
    setElegida(null);
    try {
      const lista = await reservacionesApi.disponibilidad({ entrada, salida, huespedes, idHotel, idTipo });
      setLibres(lista);
      if (preseleccion) {
        const h = lista.find((x) => String(x.idHabitacion) === String(preseleccion));
        if (h) elegir(h);
        else notificar("error", "La habitación indicada no está libre en esas fechas o no admite tantos huéspedes. Elija otra.");
      }
    } catch (e) {
      setLibres(null);
      setErrorBusqueda(extraerError(e).mensaje);
    } finally {
      setBuscando(false);
    }
  }

  useEffect(() => {
    hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {});
    tiposApi.listar().then(setTipos).catch(() => {});
    buscar(params.get("habitacion"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  function elegir(h) {
    setElegida(h);
    setTimeout(() => pasoHuesped.current?.scrollIntoView({ behavior: "smooth", block: "start" }), 50);
  }

  const cambiar = (campo) => (e) => {
    setHuesped((v) => ({ ...v, [campo]: e.target.value }));
    if (errores[campo]) setErrores((x) => ({ ...x, [campo]: undefined }));
  };
  const cls = (campo) => (errores[campo] ? "input-error" : "");

  async function confirmar(e) {
    e.preventDefault();
    const locales = validarHuesped(huesped);
    if (Object.keys(locales).length > 0) {
      setErrores(locales);
      notificar("error", "Hay datos incompletos o inválidos. Revise el formulario.");
      return;
    }
    setGuardando(true);
    try {
      const r = await reservacionesApi.crear({
        idHabitacion: elegida.idHabitacion,
        nombreHuesped: huesped.nombreHuesped.trim(),
        correoHuesped: huesped.correoHuesped.trim(),
        telefonoHuesped: huesped.telefonoHuesped.trim(),
        huespedes,
        fechaEntrada: entrada,
        fechaSalida: salida,
        notas: huesped.notas.trim() || null,
      });
      if (r.estado === "Pendiente de pago") {
        // huésped: la habitación ya está retenida; sigue el pago en línea
        navegar(`/pago/${r.id}`);
        return;
      }
      setCreada(r);
      notificar("exito", `Reservación ${r.folio} registrada correctamente.`);
    } catch (err) {
      const { mensaje, errores: delServidor } = extraerError(err);
      setErrores(delServidor);
      notificar("error", mensaje);
      // otra persona pudo haber reservado la misma habitación: se actualiza la lista
      if (err.response?.status === 409) buscar();
    } finally {
      setGuardando(false);
    }
  }

  function otraReservacion() {
    setCreada(null);
    setHuesped(datosPropios);
    setErrores({});
    buscar();
  }

  return (
    <div className="pagina flujo-reserva">
      <h2>Nueva reservación</h2>

      <ol className="res-pasos">
        <li className="hecho">Fechas y huéspedes</li>
        <li className={elegida ? "hecho" : libres ? "actual" : ""}>Habitación</li>
        <li className={elegida ? "actual" : ""}>Datos del huésped</li>
        {!esAdmin && <li>Pago</li>}
      </ol>

      {/* ---------- Paso 1: fechas ---------- */}
      <form className="barra-filtros res-barra cal-ctx" onSubmit={(e) => { e.preventDefault(); setCalAbierto(false); buscar(); }}>
        <div className="res-campo">
          <label>Entrada — Salida</label>
          <button type="button" className="res-fechas" onClick={() => setCalAbierto(!calAbierto)}>
            {formatoFecha(entrada)} - {formatoFecha(salida)} <i>⌄</i>
          </button>
          {calAbierto && (
            <Calendario entrada={entrada} salida={salida}
              onAplicar={(e, s) => { setEntrada(e); setSalida(s); setCalAbierto(false); }} />
          )}
        </div>
        <div className="res-campo">
          <label>Huéspedes</label>
          <input type="number" min="1" max="20" value={huespedes} onChange={(e) => setHuespedes(Math.max(1, Number(e.target.value) || 1))} style={{ width: 90 }} />
        </div>
        <div className="res-campo">
          <label>Hotel</label>
          <select value={idHotel} onChange={(e) => setIdHotel(e.target.value)}>
            <option value="">Todos</option>
            {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
          </select>
        </div>
        <div className="res-campo">
          <label>Tipo</label>
          <select value={idTipo} onChange={(e) => setIdTipo(e.target.value)}>
            <option value="">Todos</option>
            {tipos.map((t) => <option key={t.id} value={t.id}>{t.nombre}</option>)}
          </select>
        </div>
        <button type="submit" className="res-buscar" disabled={buscando}>{buscando ? "Buscando…" : "Buscar habitaciones"}</button>
      </form>
      <p className="texto-consulta texto-tenue">
        {noches} {noches === 1 ? "noche" : "noches"}: del {fechaLarga(entrada)} al {fechaLarga(salida)}. Se muestran las habitaciones sin reservaciones
        en esas fechas, de hoteles activos y que no estén en mantenimiento.
      </p>

      {/* ---------- Paso 2: habitación ---------- */}
      {buscando && <Cargando texto="Buscando habitaciones libres…" />}
      {errorBusqueda && <ErrorCarga mensaje={errorBusqueda} onReintentar={() => buscar()} />}
      {!buscando && !errorBusqueda && libres && (
        libres.length === 0 ? (
          <SinDatos icono="🛏️">No hay habitaciones libres para esas fechas y {huespedes} huésped(es). Pruebe otras fechas u otro hotel.</SinDatos>
        ) : (
          <section className="room-results">
            <div className="pie-tabla" style={{ marginBottom: 8 }}>{libres.length} habitación(es) libre(s) · ordenadas de la más económica a la más cara</div>
            <div className="room-list">
              {libres.map((h, i) => {
                const activa = elegida?.idHabitacion === h.idHabitacion;
                return (
                  <div className={`room-list-item ${activa ? "res-elegida" : ""}`} key={h.idHabitacion}>
                    <img className="room-list-item-image" src={urlImagen(h.imagenUrl) || IMAGENES[i % IMAGENES.length]} alt={`Habitación ${h.numero}`} />
                    <div className="room-details">
                      <h3>Habitación {h.numero} · {h.tipo}</h3>
                      <p><strong>Hotel:</strong> {h.hotel} ({h.ciudad})</p>
                      <p><strong>Piso:</strong> {h.piso} · <strong>Capacidad:</strong> 👤 {h.capacidad}</p>
                      <p><strong>Precio:</strong> {formatoMoneda(h.precioNoche)} / noche · <strong>{h.noches} {h.noches === 1 ? "noche" : "noches"}:</strong> {formatoMoneda(h.subtotal)} + impuestos {formatoMoneda(h.impuestos)} = <strong>{formatoMoneda(h.total)}</strong></p>
                      <p className="texto-tenue">{h.descripcion}</p>
                    </div>
                    <div className="book-now-div">
                      {activa
                        ? <span className="badge disponible" style={{ textAlign: "center" }}>✓ Seleccionada</span>
                        : <button className="edit-room-button" onClick={() => elegir(h)}>Seleccionar</button>}
                    </div>
                  </div>
                );
              })}
            </div>
          </section>
        )
      )}

      {/* ---------- Paso 3: huésped ---------- */}
      {elegida && (
        <div className="res-paso3" ref={pasoHuesped}>
          <form className="edit-room-form res-formulario" onSubmit={confirmar} noValidate>
            <h3>Datos del huésped</h3>
            <Campo etiqueta="Nombre completo" error={errores.nombreHuesped}>
              <input className={cls("nombreHuesped")} value={huesped.nombreHuesped} onChange={cambiar("nombreHuesped")} maxLength={120} placeholder="Ej.: Juan Carlos Pérez" />
            </Campo>
            <Campo etiqueta="Correo electrónico" error={errores.correoHuesped}>
              <input type="email" className={cls("correoHuesped")} value={huesped.correoHuesped} onChange={cambiar("correoHuesped")} maxLength={120} />
            </Campo>
            <Campo etiqueta="Teléfono" requerido={false} error={errores.telefonoHuesped} ayuda="Opcional. De 10 a 15 dígitos.">
              <input className={cls("telefonoHuesped")} value={huesped.telefonoHuesped} onChange={cambiar("telefonoHuesped")} maxLength={20} />
            </Campo>
            <Campo etiqueta="Notas" requerido={false} error={errores.notas}>
              <textarea value={huesped.notas} onChange={cambiar("notas")} maxLength={300} placeholder="Llegada tarde, cuna, etc." />
            </Campo>
            {(errores.huespedes || errores.fechaEntrada || errores.fechaSalida || errores.idHabitacion) && (
              <div className="modal-aviso-error" style={{ marginBottom: 10 }}>
                {errores.huespedes || errores.fechaEntrada || errores.fechaSalida || errores.idHabitacion}
              </div>
            )}
            <div className="form-actions">
              <button type="submit" className="update-button" disabled={guardando} style={{ width: "calc(50% - 10px)" }}>
                {guardando ? (esAdmin ? "Registrando…" : "Apartando habitación…") : esAdmin ? "Confirmar reservación" : "Reservar y pagar"}
              </button>
              <Link to="/reservaciones" className="cancel-button">Cancelar</Link>
            </div>
          </form>

          <aside className="res-resumen">
            <h3>Resumen</h3>
            <img src={urlImagen(elegida.imagenUrl) || "/images/bg.jpg"} alt="" />
            <dl>
              <dt>Hotel</dt><dd>{elegida.hotel}</dd>
              <dt>Habitación</dt><dd>{elegida.numero} · {elegida.tipo} · piso {elegida.piso}</dd>
              <dt>Entrada</dt><dd>{fechaLarga(entrada)}</dd>
              <dt>Salida</dt><dd>{fechaLarga(salida)}</dd>
              <dt>Huéspedes</dt><dd>{huespedes}</dd>
            </dl>
            <dl className="pago-desglose">
              <dt>{elegida.noches} {elegida.noches === 1 ? "noche" : "noches"} × {formatoMoneda(elegida.precioNoche)}</dt><dd>{formatoMoneda(elegida.subtotal)}</dd>
              <dt>Impuestos (IVA + ISH)</dt><dd>{formatoMoneda(elegida.impuestos)}</dd>
            </dl>
            <div className="res-total"><span>Total MXN</span><strong>{formatoMoneda(elegida.total)}</strong></div>
            {!esAdmin && <p className="pago-nota">Al continuar, la habitación queda apartada a su nombre mientras paga con tarjeta (Stripe, modo de prueba).</p>}
          </aside>
        </div>
      )}

      <Modal abierto={!!creada} titulo="¡Reservación registrada!" onCerrar={() => navegar("/reservaciones")}
        pie={
          <>
            <button className="btn-secundario" onClick={otraReservacion}>Hacer otra</button>
            <button onClick={() => navegar("/reservaciones")}>Ver reservaciones</button>
          </>
        }>
        {creada && (
          <>
            <div className="res-folio">{creada.folio}</div>
            <dl>
              <dt>Huésped</dt><dd>{creada.nombreHuesped}</dd>
              <dt>Hotel</dt><dd>{creada.hotel}</dd>
              <dt>Habitación</dt><dd>{creada.numeroHabitacion} ({creada.tipo})</dd>
              <dt>Fechas</dt><dd>{formatoFecha(creada.fechaEntrada)} → {formatoFecha(creada.fechaSalida)}</dd>
              <dt>Código</dt><dd><strong>{creada.codigoConfirmacion}</strong></dd>
              <dt>Total</dt><dd><strong>{formatoMoneda(creada.total)}</strong></dd>
            </dl>
          </>
        )}
      </Modal>
    </div>
  );
}
