import { useEffect, useState } from "react";
import { recepcionApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { duracion, fechaCorta, fechaHora, formatoMoneda } from "../../utils/formato";
import { HuespedBadge, Semaforo } from "../../components/EstadoBadge";
import Modal from "../../components/Modal";

const METODOS = ["Efectivo", "Tarjeta en terminal", "Transferencia"];

/** Pasos del flujo de llegada: dónde está el huésped ahora. */
function Pasos({ r }) {
  const pasos = [
    { t: "Registro", hecho: true },
    { t: "Habitación", hecho: Boolean(r.idHabitacion) },
    { t: "Pago", hecho: ["Pagado", "Hospedado", "Finalizado"].includes(r.estado) },
    { t: "Check-in", hecho: ["Hospedado", "Finalizado"].includes(r.estado) },
    { t: "Check-out", hecho: r.estado === "Finalizado" },
  ];
  const actual = pasos.findIndex((p) => !p.hecho);
  return (
    <ol className="rec-pasos" aria-label="Avance del registro">
      {pasos.map((p, i) => (
        <li key={p.t} className={p.hecho ? "hecho" : i === actual && !["Cancelado", "Expirado"].includes(r.estado) ? "actual" : ""}>{p.t}</li>
      ))}
    </ol>
  );
}

/**
 * Detalle de un registro de llegada con las acciones que permite la máquina de estados del servidor
 * (el backend envía `acciones`: asignar, liberar, pagar, checkIn, checkOut, cancelar).
 */
export default function RegistroDetalle({ registro, onCerrar, onCambio }) {
  const [r, setR] = useState(registro);
  const [modo, setModo] = useState(null); // asignar | pagar | cancelar
  const [opciones, setOpciones] = useState(null);
  const [metodo, setMetodo] = useState(METODOS[0]);
  const [referencia, setReferencia] = useState("");
  const [motivo, setMotivo] = useState("");
  const [error, setError] = useState(null);
  const [procesando, setProcesando] = useState(false);

  useEffect(() => { setR(registro); setModo(null); setError(null); }, [registro]);

  async function ejecutar(promesa, mensaje) {
    setProcesando(true);
    setError(null);
    try {
      const nuevo = await promesa;
      setR(nuevo);
      setModo(null);
      onCambio?.(nuevo, mensaje);
    } catch (e) {
      setError(extraerError(e).mensaje);
    } finally {
      setProcesando(false);
    }
  }

  async function abrirAsignar() {
    setModo("asignar");
    setOpciones(null);
    setError(null);
    try {
      setOpciones(await recepcionApi.opciones(r.id));
    } catch (e) {
      setError(extraerError(e).mensaje);
    }
  }

  if (!r) return null;
  const puede = (a) => r.acciones?.includes(a);

  return (
    <Modal abierto={!!registro} ancho titulo={`Registro de llegada ${r.codigo}`} onCerrar={onCerrar}
      pie={<button className="btn-secundario" onClick={onCerrar} disabled={procesando}>Cerrar</button>}>
      <div className="rec-detalle">
        <div className="rec-detalle-cabeza">
          <div>
            <strong className="rec-codigo">{r.codigo}</strong>
            <p>{r.nombreHuesped} · {r.huespedes} {r.huespedes === 1 ? "persona" : "personas"} · {r.noches} {r.noches === 1 ? "noche" : "noches"}</p>
          </div>
          <div className="rec-detalle-estado">
            <HuespedBadge estado={r.estado} />
            <Semaforo valor={r.semaforo} />
          </div>
        </div>
        <Pasos r={r} />
        {r.alerta && <div className="rec-alerta" role="status">⚠ {r.alerta}</div>}
        {error && <div className="modal-aviso-error">{error}</div>}

        <dl className="rec-datos">
          <dt>Correo</dt><dd>{r.correoHuesped}</dd>
          <dt>Teléfono</dt><dd>{r.telefonoHuesped || "—"}</dd>
          {r.empresa && <><dt>Empresa</dt><dd>{r.empresa}</dd></>}
          {r.segmentoCliente && <><dt>Perfil (ML)</dt><dd><span className="badge info">{r.segmentoCliente}</span></dd></>}
          <dt>Sucursal</dt><dd>{r.hotel}</dd>
          <dt>Pidió</dt><dd>{r.tipoSolicitado || "Sin preferencia"}</dd>
          <dt>Registro</dt><dd>{fechaHora(r.fechaRegistro)} · <strong>{duracion(r.minutosDesdeRegistro)}</strong> de estancia contada</dd>
          <dt>Salida prevista</dt><dd>{fechaCorta(r.salidaPrevista)}</dd>
          {r.estado === "Pendiente de pago" && <><dt>Límite de pago</dt><dd>{fechaHora(r.limitePago)}</dd></>}
          <dt>Habitación</dt><dd>{r.numeroHabitacion ? `${r.numeroHabitacion} · piso ${r.piso} · ${r.tipoHabitacion}` : "Sin asignar"}</dd>
          {r.folio && <><dt>Reservación</dt><dd>{r.folio}{r.codigoConfirmacion && <> · <span className="res-codigo">{r.codigoConfirmacion}</span></>}</dd></>}
          {r.total && <><dt>Total</dt><dd><strong>{formatoMoneda(r.total)}</strong> (IVA e ISH incluidos)</dd></>}
          {r.fechaPago && <><dt>Pago</dt><dd>{r.metodoPago} · {formatoMoneda(r.montoPagado)} · {fechaHora(r.fechaPago)}</dd></>}
          {r.fechaCheckIn && <><dt>Check-in</dt><dd>{fechaHora(r.fechaCheckIn)} · espera en recepción {duracion(r.minutosEsperaRecepcion)}</dd></>}
          {r.fechaCheckOut && <><dt>Check-out</dt><dd>{fechaHora(r.fechaCheckOut)}</dd></>}
          {r.atendidoPor && <><dt>Atendió</dt><dd>{r.atendidoPor}</dd></>}
          {r.notas && <><dt>Notas</dt><dd>{r.notas}</dd></>}
        </dl>

        {/* ---- acciones */}
        {!modo && (
          <div className="rec-acciones">
            {puede("asignar") && <button onClick={abrirAsignar} disabled={procesando}>Asignar habitación</button>}
            {puede("pagar") && <button className="btn-confirmar" onClick={() => setModo("pagar")} disabled={procesando}>Registrar pago</button>}
            {puede("checkIn") && <button className="btn-confirmar" disabled={procesando}
              onClick={() => ejecutar(recepcionApi.checkIn(r.id), `Check-in de ${r.nombreHuesped}: habitación ${r.numeroHabitacion} ocupada.`)}>Check-in</button>}
            {puede("checkOut") && <button disabled={procesando}
              onClick={() => ejecutar(recepcionApi.checkOut(r.id), `Check-out de ${r.nombreHuesped}: la habitación ${r.numeroHabitacion} pasa a limpieza.`)}>Check-out</button>}
            {puede("liberar") && <button className="btn-secundario" disabled={procesando}
              onClick={() => ejecutar(recepcionApi.liberar(r.id), `Habitación ${r.numeroHabitacion} liberada.`)}>Cambiar habitación</button>}
            {puede("cancelar") && <button className="btn-peligro" onClick={() => setModo("cancelar")} disabled={procesando}>Cancelar registro</button>}
            {r.acciones?.length === 0 && <p className="texto-tenue">Este registro ya no tiene acciones pendientes.</p>}
          </div>
        )}

        {modo === "asignar" && (
          <div className="rec-subpanel">
            <h4>Habitaciones disponibles y listas · {opciones ? `${opciones.hotel}, ${opciones.noches} ${opciones.noches === 1 ? "noche" : "noches"}` : "…"}</h4>
            {!opciones && !error && <p className="texto-tenue">Buscando habitaciones…</p>}
            {opciones && opciones.listas.length === 0 && <p className="texto-tenue">No hay habitaciones listas para {r.huespedes} persona(s) en esas fechas.</p>}
            {opciones && (
              <div className="rec-opciones">
                {opciones.listas.map((o) => (
                  <button key={o.idHabitacion} className="rec-opcion" disabled={procesando}
                    onClick={() => ejecutar(recepcionApi.asignar(r.id, o.idHabitacion), `Habitación ${o.numero} asignada a ${r.nombreHuesped}.`)}>
                    <strong>{o.numero}</strong>
                    <span>{o.tipo} · piso {o.piso} · hasta {o.capacidad}</span>
                    <span>{formatoMoneda(o.precioNoche)}/noche · total {formatoMoneda(o.total)}</span>
                    {o.coincideTipo && <em>Lo que pidió</em>}
                  </button>
                ))}
              </div>
            )}
            {opciones?.enLimpieza.length > 0 && (
              <p className="texto-tenue rec-limpieza">En limpieza (aún no se pueden asignar): {opciones.enLimpieza.map((o) => `${o.numero} (${o.tipo})`).join(", ")}</p>
            )}
            <button className="btn-secundario" onClick={() => setModo(null)}>Volver</button>
          </div>
        )}

        {modo === "pagar" && (
          <form className="rec-subpanel" onSubmit={(e) => { e.preventDefault(); ejecutar(recepcionApi.pagar(r.id, metodo, referencia), `Pago de ${formatoMoneda(r.total)} registrado (${metodo}).`); }}>
            <h4>Cobro en mostrador · {formatoMoneda(r.total)}</h4>
            <label>Método
              <select value={metodo} onChange={(e) => setMetodo(e.target.value)}>{METODOS.map((m) => <option key={m}>{m}</option>)}</select>
            </label>
            {metodo !== "Efectivo" && (
              <label>Referencia / autorización
                <input value={referencia} onChange={(e) => setReferencia(e.target.value)} maxLength={60} placeholder="Opcional" />
              </label>
            )}
            <div className="rec-acciones">
              <button type="submit" className="btn-confirmar" disabled={procesando}>{procesando ? "Registrando…" : "Confirmar pago"}</button>
              <button type="button" className="btn-secundario" onClick={() => setModo(null)}>Volver</button>
            </div>
          </form>
        )}

        {modo === "cancelar" && (
          <form className="rec-subpanel" onSubmit={(e) => { e.preventDefault(); ejecutar(recepcionApi.cancelar(r.id, motivo), `Registro ${r.codigo} cancelado.`); }}>
            <h4>Cancelar el registro {r.codigo}</h4>
            <p className="texto-tenue">Si tiene habitación asignada, se libera; si ya pagó, la reservación se cancela.</p>
            <label>Motivo (opcional)<input value={motivo} onChange={(e) => setMotivo(e.target.value)} maxLength={200} /></label>
            <div className="rec-acciones">
              <button type="submit" className="btn-peligro" disabled={procesando}>Cancelar registro</button>
              <button type="button" className="btn-secundario" onClick={() => setModo(null)}>Volver</button>
            </div>
          </form>
        )}
      </div>
    </Modal>
  );
}
