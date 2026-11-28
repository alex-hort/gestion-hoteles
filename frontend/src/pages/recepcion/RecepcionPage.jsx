import { useCallback, useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { hotelesApi, recepcionApi, reservacionesApi, tiposApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_CORREO, REGEX_TELEFONO, duracion, fechaCorta, formatoMoneda, hoyISO } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import { HuespedBadge, ReservacionBadge, Semaforo } from "../../components/EstadoBadge";
import { useNotificar } from "../../components/Notificaciones";
import Modal from "../../components/Modal";
import Campo from "../../components/Campo";
import RegistroDetalle from "./RegistroDetalle";

const REFRESCO_MS = 30000;
const VACIO = { idHotel: "", nombreHuesped: "", correoHuesped: "", telefonoHuesped: "", huespedes: 1, noches: 1, tipoSolicitado: "", empresa: "", notas: "" };

/** Tarjeta de la cola: código, huésped, tiempo transcurrido (vivo) y semáforo. */
function TarjetaCola({ r, extra, onAbrir }) {
  return (
    <button type="button" className={`rec-tarjeta semaforo-borde-${(r.semaforo || "NINGUNO").toLowerCase()}`} onClick={() => onAbrir(r)}>
      <div className="rec-tarjeta-cabeza">
        <span className="rec-codigo">{r.codigo}</span>
        <Semaforo valor={r.semaforo} />
      </div>
      <strong>{r.nombreHuesped}</strong>
      <span>{r.huespedes} pers. · {r.noches} {r.noches === 1 ? "noche" : "noches"} · {r.hotel}</span>
      <span>{r.numeroHabitacion ? `Habitación ${r.numeroHabitacion} (${r.tipoHabitacion})` : `Pidió: ${r.tipoSolicitado || "sin preferencia"}`}</span>
      <span className="rec-tiempo">⏱ {duracion(r.minutosVivos)} desde el registro{extra ? ` · ${extra}` : ""}</span>
      {r.segmentoCliente && <span className="badge info rec-perfil">{r.segmentoCliente}</span>}
      {r.alerta && <span className="rec-alerta-mini">{r.alerta}</span>}
    </button>
  );
}

/**
 * Recepción: el recepcionista ve la cola de llegadas con control de tiempos (semáforo según la tolerancia de pago),
 * busca el código que muestra el huésped (LLG-… o una reservación en línea HP-… / RES-…), asigna una habitación
 * disponible y lista, cobra en mostrador, hace el check-in y el check-out.
 */
export default function RecepcionPage() {
  const notificar = useNotificar();
  const [hoteles, setHoteles] = useState([]);
  const [tipos, setTipos] = useState([]);
  const [idHotel, setIdHotel] = useState("");
  const [tablero, setTablero] = useState(null);
  const [cargadoEn, setCargadoEn] = useState(Date.now());
  const [ahora, setAhora] = useState(Date.now());
  const [error, setError] = useState(null);
  const [codigo, setCodigo] = useState("");
  const [buscando, setBuscando] = useState(false);
  const [reservacion, setReservacion] = useState(null);
  const [detalle, setDetalle] = useState(null);
  const [alta, setAlta] = useState(null);
  const [erroresAlta, setErroresAlta] = useState({});
  const [guardando, setGuardando] = useState(false);
  const campoCodigo = useRef(null);

  const cargar = useCallback(async () => {
    try {
      setTablero(await recepcionApi.tablero(idHotel || null));
      setCargadoEn(Date.now());
      setError(null);
    } catch (e) {
      setError(extraerError(e).mensaje);
    }
  }, [idHotel]);

  useEffect(() => {
    hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {});
    tiposApi.listar().then(setTipos).catch(() => {});
    campoCodigo.current?.focus();
  }, []);
  useEffect(() => {
    cargar();
    const t = setInterval(cargar, REFRESCO_MS);
    return () => clearInterval(t);
  }, [cargar]);
  useEffect(() => {
    const t = setInterval(() => setAhora(Date.now()), 15000);
    return () => clearInterval(t);
  }, []);

  // minutos "vivos": lo que dijo el servidor + lo transcurrido desde la última carga
  const vivo = (r) => ({ ...r, minutosVivos: r.minutosDesdeRegistro + Math.max(0, Math.floor((ahora - cargadoEn) / 60000)) });

  async function buscar(e) {
    e.preventDefault();
    if (!codigo.trim()) return;
    setBuscando(true);
    setReservacion(null);
    try {
      const r = await recepcionApi.buscar(codigo.trim());
      if (r.tipo === "REGISTRO") setDetalle(r.registro);
      else setReservacion(r.reservacion);
    } catch (ex) {
      notificar("error", extraerError(ex).mensaje);
    } finally {
      setBuscando(false);
    }
  }

  async function moverReservacion(r, accion) {
    try {
      const hecho = await reservacionesApi[accion](r.id);
      setReservacion(hecho);
      notificar("exito", `Reservación ${r.folio}: ${hecho.estado}.`);
      cargar();
    } catch (ex) {
      notificar("error", extraerError(ex).mensaje);
    }
  }

  function alCambiar(nuevo, mensaje) {
    notificar("exito", mensaje);
    setDetalle(nuevo);
    cargar();
  }

  async function registrarMostrador(e) {
    e.preventDefault();
    const err = {};
    if (!alta.idHotel) err.idHotel = "Seleccione la sucursal";
    if (!alta.nombreHuesped.trim()) err.nombreHuesped = "El nombre es obligatorio";
    if (!REGEX_CORREO.test(alta.correoHuesped.trim())) err.correoHuesped = "Correo con formato incorrecto";
    if (alta.telefonoHuesped.trim() && !REGEX_TELEFONO.test(alta.telefonoHuesped.trim())) err.telefonoHuesped = "Use de 10 a 15 dígitos";
    if (!(alta.huespedes >= 1 && alta.huespedes <= 10)) err.huespedes = "De 1 a 10 personas";
    if (!(alta.noches >= 1 && alta.noches <= 30)) err.noches = "De 1 a 30 noches";
    setErroresAlta(err);
    if (Object.keys(err).length) return;
    setGuardando(true);
    try {
      const r = await recepcionApi.registrar({ ...alta, idHotel: Number(alta.idHotel), huespedes: Number(alta.huespedes), noches: Number(alta.noches) });
      notificar("exito", `Llegada de ${r.nombreHuesped} registrada con el código ${r.codigo} (Pendiente de pago).`);
      setAlta(null);
      setDetalle(r);
      cargar();
    } catch (ex) {
      const { mensaje, errores } = extraerError(ex);
      setErroresAlta({ ...errores, general: Object.keys(errores).length ? null : mensaje });
    } finally {
      setGuardando(false);
    }
  }

  const campo = (k) => ({ value: alta?.[k] ?? "", className: erroresAlta[k] ? "input-error" : "", onChange: (e) => setAlta((a) => ({ ...a, [k]: e.target.value })) });
  const t = tablero;
  const i = t?.indicadores;

  return (
    <div className="pagina adm">
      <h2>Llegadas y recepción</h2>
      <p className="adm-subtitulo">Cola en tiempo real · se actualiza cada 30 segundos · tolerancia de pago {i ? `${i.toleranciaMinutos} min` : "…"}</p>

      <form className="barra-filtros rec-buscador" onSubmit={buscar}>
        <label htmlFor="rec-codigo">Código del huésped:</label>
        <input id="rec-codigo" ref={campoCodigo} type="text" placeholder="LLG-7K2M9, HP-… o RES-…" value={codigo}
          onChange={(e) => setCodigo(e.target.value.toUpperCase())} style={{ width: 260 }} autoComplete="off" />
        <button type="submit" disabled={buscando}>{buscando ? "Buscando…" : "Verificar"}</button>
        <select value={idHotel} onChange={(e) => setIdHotel(e.target.value)} aria-label="Sucursal">
          <option value="">Ambas sucursales</option>
          {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
        </select>
        <span className="espacio" />
        <Link className="adm-enlace" to="/recepcion/habitaciones">Estado de habitaciones →</Link>
        <button type="button" className="add-room-button" style={{ float: "none", margin: 0 }}
          onClick={() => { setErroresAlta({}); setAlta({ ...VACIO, idHotel: idHotel || (hoteles[0]?.id ?? "") }); }}>Registrar llegada en mostrador</button>
      </form>

      {error && <ErrorCarga mensaje={error} onReintentar={cargar} />}
      {!t && !error && <Cargando />}

      {reservacion && (
        <section className="adm-panel rec-reservacion">
          <h3>Reservación en línea {reservacion.folio} <small>{reservacion.codigoConfirmacion}</small></h3>
          <p><strong>{reservacion.nombreHuesped}</strong> · {reservacion.hotel} · habitación {reservacion.numeroHabitacion} ({reservacion.tipo}) ·
            {" "}{fechaCorta(reservacion.fechaEntrada)} → {fechaCorta(reservacion.fechaSalida)} · {formatoMoneda(reservacion.total)}</p>
          <p className="res-insignias"><ReservacionBadge estado={reservacion.estado} /></p>
          <div className="rec-acciones">
            {reservacion.estado === "Pendiente de pago" && <button className="btn-confirmar" onClick={() => moverReservacion(reservacion, "confirmar")}>Confirmar (cobro en mostrador)</button>}
            {reservacion.estado === "Confirmada" && reservacion.fechaEntrada <= hoyISO() && <button className="btn-confirmar" onClick={() => moverReservacion(reservacion, "checkIn")}>Check-in</button>}
            {reservacion.estado === "Hospedada" && <button onClick={() => moverReservacion(reservacion, "finalizar")}>Check-out</button>}
            <button className="btn-secundario" onClick={() => setReservacion(null)}>Cerrar</button>
          </div>
        </section>
      )}

      {t && (
        <>
          <div className="kpi-rejilla">
            <div className="kpi"><span className="kpi-etiqueta">Pendientes de pago</span><strong>{i.pendientesPago}</strong><small>{i.enAlerta} fuera de tolerancia</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Pagados por ingresar</span><strong>{i.pagadosSinCheckIn}</strong><small>esperando check-in</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Hospedados</span><strong>{i.hospedados}</strong><small>{i.salidasVencidas} con salida vencida</small></div>
            <div className="kpi"><span className="kpi-etiqueta">Check-ins hoy</span><strong>{i.checkInsHoy}</strong><small>registros de llegada</small></div>
            <div className="kpi destacado"><span className="kpi-etiqueta">Espera promedio hoy</span><strong>{i.esperaPromedioHoyMin === null ? "—" : duracion(i.esperaPromedioHoyMin)}</strong>
              <small>30 días: {i.esperaPromedio30DiasMin === null ? "—" : duracion(i.esperaPromedio30DiasMin)}</small></div>
          </div>

          <div className="rec-columnas">
            <section className="rec-columna">
              <h3>Pendientes de pago <small>{t.pendientesPago.length}</small></h3>
              <p className="rec-ayuda">Asigne una habitación lista y registre el pago. Expiran solos a las {i.horasExpiracion} h.</p>
              {t.pendientesPago.length === 0 && <p className="texto-tenue">Nadie esperando.</p>}
              {t.pendientesPago.map((r) => <TarjetaCola key={r.id} r={vivo(r)} onAbrir={setDetalle} />)}
            </section>
            <section className="rec-columna">
              <h3>Pagados · por ingresar <small>{t.porIngresar.length}</small></h3>
              <p className="rec-ayuda">Entregue la llave y registre el check-in.</p>
              {t.porIngresar.length === 0 && <p className="texto-tenue">Sin huéspedes por ingresar.</p>}
              {t.porIngresar.map((r) => <TarjetaCola key={r.id} r={vivo(r)} onAbrir={setDetalle} />)}
            </section>
            <section className="rec-columna">
              <h3>Hospedados <small>{t.hospedados.length}</small></h3>
              <p className="rec-ayuda">Ordenados por salida prevista.</p>
              {t.hospedados.length === 0 && <p className="texto-tenue">Sin huéspedes de mostrador hospedados.</p>}
              {t.hospedados.map((r) => <TarjetaCola key={r.id} r={vivo(r)} extra={`sale ${fechaCorta(r.salidaPrevista)}`} onAbrir={setDetalle} />)}
            </section>
          </div>

          <section className="adm-panel">
            <h3>Habitaciones ahora</h3>
            <ul className="rec-resumen-hab">
              {Object.entries(t.habitacionesPorEstado).map(([estado, n]) => (
                <li key={estado}><span className={`badge ${estado.toLowerCase()}`}>{estado}</span><b>{n}</b></li>
              ))}
            </ul>
          </section>
        </>
      )}

      <RegistroDetalle registro={detalle} onCerrar={() => setDetalle(null)} onCambio={alCambiar} />

      <Modal abierto={!!alta} ancho titulo="Registrar llegada en mostrador" onCerrar={() => !guardando && setAlta(null)}
        pie={<>
          <button className="btn-secundario" onClick={() => setAlta(null)} disabled={guardando}>Cancelar</button>
          <button form="form-llegada" type="submit" disabled={guardando}>{guardando ? "Registrando…" : "Registrar (Pendiente de pago)"}</button>
        </>}>
        {alta && (
          <form id="form-llegada" className="edit-room-form" onSubmit={registrarMostrador} noValidate>
            {erroresAlta.general && <div className="modal-aviso-error">{erroresAlta.general}</div>}
            <Campo etiqueta="Sucursal" error={erroresAlta.idHotel}>
              <select {...campo("idHotel")}><option value="">Seleccione…</option>{hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}</select>
            </Campo>
            <div className="hab-fila">
              <Campo etiqueta="Nombre completo" error={erroresAlta.nombreHuesped}><input {...campo("nombreHuesped")} maxLength={120} /></Campo>
              <Campo etiqueta="Correo" error={erroresAlta.correoHuesped}><input type="email" {...campo("correoHuesped")} maxLength={120} /></Campo>
            </div>
            <div className="hab-fila">
              <Campo etiqueta="Teléfono" requerido={false} error={erroresAlta.telefonoHuesped}><input {...campo("telefonoHuesped")} maxLength={20} /></Campo>
              <Campo etiqueta="Empresa" requerido={false} error={erroresAlta.empresa}><input {...campo("empresa")} maxLength={120} /></Campo>
            </div>
            <div className="hab-fila">
              <Campo etiqueta="Personas" error={erroresAlta.huespedes}><input type="number" min={1} max={10} {...campo("huespedes")} /></Campo>
              <Campo etiqueta="Noches" error={erroresAlta.noches}><input type="number" min={1} max={30} {...campo("noches")} /></Campo>
              <Campo etiqueta="Tipo preferido" requerido={false} error={erroresAlta.tipoSolicitado}>
                <select {...campo("tipoSolicitado")}><option value="">Sin preferencia</option>{tipos.map((x) => <option key={x.id} value={x.nombre}>{x.nombre} (hasta {x.capacidad})</option>)}</select>
              </Campo>
            </div>
            <Campo etiqueta="Notas" requerido={false} error={erroresAlta.notas}><input {...campo("notas")} maxLength={300} /></Campo>
            <p className="texto-tenue" style={{ fontSize: 13 }}>El registro nace «Pendiente de pago» y el tiempo de estancia empieza a contar ahora.</p>
          </form>
        )}
      </Modal>

      {detalle === null && t && t.pendientesPago.length + t.porIngresar.length + t.hospedados.length === 0 && (
        <p className="texto-tenue" style={{ textAlign: "center" }}>
          Tip: el huésped puede registrarse desde su celular en <strong>Mi llegada</strong>; aquí aparecerá con su código. <HuespedBadge estado="Pendiente de pago" />
        </p>
      )}
    </div>
  );
}
