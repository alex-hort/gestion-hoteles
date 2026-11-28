import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { hotelesApi, llegadasApi, tiposApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_TELEFONO, duracion, fechaCorta, fechaHora, formatoMoneda } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import { HuespedBadge } from "../../components/EstadoBadge";
import { useNotificar } from "../../components/Notificaciones";
import { useSesion } from "../../auth/Sesion";
import Campo from "../../components/Campo";

const ACTIVOS = ["Pendiente de pago", "Pagado", "Hospedado"];

/** Qué tiene que hacer el huésped según el estado de su registro. */
function siguientePaso(r) {
  if (r.estado === "Pendiente de pago" && !r.numeroHabitacion) return "Pase a recepción y muestre este código: le asignarán una habitación disponible y lista.";
  if (r.estado === "Pendiente de pago") return `Ya tiene la habitación ${r.numeroHabitacion}. Pague en recepción (o en línea) para recibir su llave.`;
  if (r.estado === "Pagado") return "Pago registrado. Recepción hará su check-in y le entregará la llave.";
  if (r.estado === "Hospedado") return `¡Bienvenido! Está hospedado en la habitación ${r.numeroHabitacion}. Salida: ${fechaCorta(r.salidaPrevista)}.`;
  return null;
}

/**
 * Registro de llegada del huésped (desde su celular o un kiosco): captura personas, noches y sucursal; el registro queda
 * «Pendiente de pago», recibe un código LLG-… y el tiempo de estancia empieza a contar. Después pasa a recepción.
 */
export default function LlegadaPage() {
  const notificar = useNotificar();
  const { usuario, esPersonal } = useSesion();
  const [registros, setRegistros] = useState(null);
  const [hoteles, setHoteles] = useState([]);
  const [tipos, setTipos] = useState([]);
  const [form, setForm] = useState({ idHotel: "", huespedes: 2, noches: 1, tipoSolicitado: "", telefonoHuesped: usuario?.telefono || "", empresa: "", notas: "" });
  const [errores, setErrores] = useState({});
  const [error, setError] = useState(null);
  const [enviando, setEnviando] = useState(false);

  async function cargar() {
    try {
      setRegistros(await llegadasApi.mias());
      setError(null);
    } catch (e) {
      setError(extraerError(e).mensaje);
    }
  }

  useEffect(() => {
    cargar();
    hotelesApi.listar().then((h) => {
      const activos = h.filter((x) => x.activo);
      setHoteles(activos);
      setForm((f) => ({ ...f, idHotel: f.idHotel || activos[0]?.id || "" }));
    }).catch(() => {});
    tiposApi.listar().then(setTipos).catch(() => {});
    const t = setInterval(cargar, 30000);
    return () => clearInterval(t);
  }, []);

  async function registrar(e) {
    e.preventDefault();
    const err = {};
    if (!form.idHotel) err.idHotel = "Seleccione la sucursal";
    if (!(form.huespedes >= 1 && form.huespedes <= 10)) err.huespedes = "De 1 a 10 personas";
    if (!(form.noches >= 1 && form.noches <= 30)) err.noches = "De 1 a 30 noches";
    if (form.telefonoHuesped && !REGEX_TELEFONO.test(form.telefonoHuesped)) err.telefonoHuesped = "Use de 10 a 15 dígitos";
    setErrores(err);
    if (Object.keys(err).length) return;
    setEnviando(true);
    try {
      const r = await llegadasApi.registrar({ ...form, idHotel: Number(form.idHotel), huespedes: Number(form.huespedes), noches: Number(form.noches) });
      notificar("exito", `Registro listo. Su código es ${r.codigo}: muéstrelo en recepción.`);
      cargar();
    } catch (ex) {
      const { mensaje, errores: e2 } = extraerError(ex);
      setErrores({ ...e2, general: Object.keys(e2).length ? null : mensaje });
    } finally {
      setEnviando(false);
    }
  }

  async function cancelar(r) {
    try {
      await llegadasApi.cancelar(r.id, "Cancelado por el huésped");
      notificar("exito", `Registro ${r.codigo} cancelado.`);
      cargar();
    } catch (ex) {
      notificar("error", extraerError(ex).mensaje);
    }
  }

  const campo = (k) => ({ value: form[k] ?? "", className: errores[k] ? "input-error" : "", onChange: (e) => setForm((f) => ({ ...f, [k]: e.target.value })) });
  const activo = registros?.find((r) => ACTIVOS.includes(r.estado));
  const anteriores = (registros || []).filter((r) => r !== activo);

  if (esPersonal) {
    return (
      <div className="pagina"><h2>Mi llegada</h2>
        <p className="texto-consulta">Esta sección es para huéspedes. Para registrar la llegada de un huésped use <Link to="/recepcion">Recepción</Link>.</p>
      </div>
    );
  }

  return (
    <div className="pagina llegada">
      <h2>Mi llegada</h2>
      {error && <ErrorCarga mensaje={error} onReintentar={cargar} />}
      {!registros && !error && <Cargando />}

      {activo && (
        <section className="llegada-pase">
          <span className="llegada-etiqueta">Muestre este código en recepción</span>
          <div className="res-folio llegada-codigo" aria-label={`Código ${activo.codigo}`}>{activo.codigo}</div>
          <HuespedBadge estado={activo.estado} />
          <p className="llegada-paso">{siguientePaso(activo)}</p>
          <dl>
            <dt>Sucursal</dt><dd>{activo.hotel}</dd>
            <dt>Personas · noches</dt><dd>{activo.huespedes} · {activo.noches}</dd>
            <dt>Registro</dt><dd>{fechaHora(activo.fechaRegistro)} ({duracion(activo.minutosDesdeRegistro)})</dd>
            <dt>Salida prevista</dt><dd>{fechaCorta(activo.salidaPrevista)}</dd>
            {activo.numeroHabitacion && <><dt>Habitación</dt><dd>{activo.numeroHabitacion} · {activo.tipoHabitacion}</dd></>}
            {activo.total && <><dt>Total</dt><dd>{formatoMoneda(activo.total)}</dd></>}
            {activo.estado === "Pendiente de pago" && <><dt>Pagar antes de</dt><dd>{fechaHora(activo.limitePago)}</dd></>}
          </dl>
          <div className="rec-acciones">
            {activo.acciones.includes("pagarEnLinea") && <Link className="update-button res-pagar" to={`/pago/${activo.idReservacion}`}>Pagar en línea</Link>}
            {activo.acciones.includes("cancelar") && <button className="btn-peligro" onClick={() => cancelar(activo)}>Cancelar registro</button>}
          </div>
        </section>
      )}

      {registros && !activo && (
        <form className="res-formulario llegada-form" onSubmit={registrar} noValidate>
          <h3>Registro de llegada</h3>
          <p className="texto-tenue">¿Llegó sin reservación? Regístrese aquí y pase a recepción con su código. Su registro queda
            «Pendiente de pago» y el tiempo de su estancia empieza a contar desde ahora.</p>
          {errores.general && <div className="modal-aviso-error">{errores.general}</div>}
          <Campo etiqueta="Sucursal" error={errores.idHotel}>
            <select {...campo("idHotel")}><option value="">Seleccione…</option>{hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre} · {h.ciudad}</option>)}</select>
          </Campo>
          <div className="hab-fila">
            <Campo etiqueta="Personas" error={errores.huespedes}><input type="number" min={1} max={10} {...campo("huespedes")} /></Campo>
            <Campo etiqueta="Noches" error={errores.noches}><input type="number" min={1} max={30} {...campo("noches")} /></Campo>
          </div>
          <Campo etiqueta="Tipo de habitación" requerido={false} error={errores.tipoSolicitado}>
            <select {...campo("tipoSolicitado")}><option value="">Sin preferencia</option>{tipos.map((x) => <option key={x.id} value={x.nombre}>{x.nombre} (hasta {x.capacidad} personas)</option>)}</select>
          </Campo>
          <div className="hab-fila">
            <Campo etiqueta="Teléfono" requerido={false} error={errores.telefonoHuesped}><input {...campo("telefonoHuesped")} maxLength={20} /></Campo>
            <Campo etiqueta="Empresa (si viaja por trabajo)" requerido={false} error={errores.empresa}><input {...campo("empresa")} maxLength={120} /></Campo>
          </div>
          <Campo etiqueta="Notas para recepción" requerido={false} error={errores.notas}><input {...campo("notas")} maxLength={300} /></Campo>
          <p className="texto-tenue">Se registrará a nombre de <strong>{usuario?.nombreCompleto || usuario?.nombre}</strong> ({usuario?.correo}).</p>
          <button type="submit" disabled={enviando}>{enviando ? "Registrando…" : "Obtener mi código"}</button>
        </form>
      )}

      {anteriores.length > 0 && (
        <section className="adm-panel llegada-historial">
          <h3>Registros anteriores</h3>
          <ul>
            {anteriores.map((r) => (
              <li key={r.id}><span className="res-codigo">{r.codigo}</span> · {r.hotel} · {fechaCorta(r.fechaRegistro)} · {r.noches} noche(s) <HuespedBadge estado={r.estado} /></li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
