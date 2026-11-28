import { useEffect, useMemo, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { loadStripe } from "@stripe/stripe-js";
import { Elements, PaymentElement, useElements, useStripe } from "@stripe/react-stripe-js";
import { pagosApi, reservacionesApi, urlImagen } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaLarga, formatoMoneda } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import { useNotificar } from "../../components/Notificaciones";

/** Misma línea visual del sitio (azul petróleo, sin bordes redondeados exagerados) dentro del formulario de Stripe. */
const APARIENCIA = {
  theme: "stripe",
  variables: {
    colorPrimary: "#007F86", colorText: "#333333", colorDanger: "#b10505", colorBackground: "#ffffff",
    fontFamily: "Arial, sans-serif", fontSizeBase: "15px", borderRadius: "5px", spacingUnit: "4px",
  },
  rules: { ".Input": { border: "1px solid #ccc", boxShadow: "none" }, ".Input:focus": { borderColor: "#007F86", boxShadow: "0 0 0 3px rgba(0,127,134,.12)" } },
};

const cacheStripe = {};
const obtenerStripe = (pk) => (cacheStripe[pk] ||= loadStripe(pk, { locale: "es-419" }));

/** "2026-11-03T19:40:00" (hora local del hotel) → milisegundos restantes */
const restante = (iso) => (iso ? new Date(iso).getTime() - Date.now() : 0);

function Cuenta({ expira, onVencer }) {
  const [ms, setMs] = useState(restante(expira));
  useEffect(() => {
    const t = setInterval(() => {
      const r = restante(expira);
      setMs(r);
      if (r <= 0) { clearInterval(t); onVencer(); }
    }, 1000);
    return () => clearInterval(t);
  }, [expira, onVencer]);
  const s = Math.max(0, Math.floor(ms / 1000));
  return (
    <div className={`pago-cuenta ${s < 120 ? "urgente" : ""}`} role="timer" aria-live="off">
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true"><circle cx="12" cy="13" r="8" /><path d="M12 9v4l2 2M9 2h6" /></svg>
      Habitación apartada para usted: <strong>{String(Math.floor(s / 60)).padStart(2, "0")}:{String(s % 60).padStart(2, "0")}</strong>
    </div>
  );
}

/** Formulario seguro de Stripe (Stripe Elements). La tarjeta nunca pasa por nuestro servidor. */
function FormularioStripe({ total, onResultado, deshabilitado }) {
  const stripe = useStripe();
  const elements = useElements();
  const [enviando, setEnviando] = useState(false);
  const [aviso, setAviso] = useState(null);
  const [listo, setListo] = useState(false);

  async function pagar(e) {
    e.preventDefault();
    if (!stripe || !elements) return;
    setEnviando(true);
    setAviso(null);
    const { error, paymentIntent } = await stripe.confirmPayment({
      elements, redirect: "if_required", confirmParams: { return_url: window.location.href },
    });
    if (error && error.type === "validation_error") {
      setAviso(error.message); // datos incompletos: no se libera nada, se corrige y se reintenta
      setEnviando(false);
      return;
    }
    // aprobado, rechazado o en proceso: el SERVIDOR consulta a Stripe y decide
    await onResultado(paymentIntent?.id, error?.message);
    setEnviando(false);
  }

  return (
    <form onSubmit={pagar} className="pago-stripe">
      <PaymentElement onReady={() => setListo(true)} options={{ layout: "tabs" }} />
      {!listo && <p className="texto-tenue">Cargando el formulario seguro de Stripe…</p>}
      {aviso && <div className="campo-error" role="alert">{aviso}</div>}
      <button type="submit" className="update-button pago-boton" disabled={!stripe || enviando || deshabilitado}>
        {enviando ? "Procesando pago…" : `Pagar ${formatoMoneda(total)}`}
      </button>
    </form>
  );
}

const formatearTarjeta = (v) => v.replace(/\D/g, "").slice(0, 16).replace(/(\d{4})(?=\d)/g, "$1 ");

/** Simulación local (sin llaves de Stripe): mismo flujo, solo acepta las tarjetas de prueba oficiales de Stripe. */
function FormularioSimulado({ total, tarjetas, onPagar, deshabilitado }) {
  const [numero, setNumero] = useState("");
  const [vence, setVence] = useState("12/34");
  const [cvc, setCvc] = useState("123");
  const [nombre, setNombre] = useState("");
  const [errores, setErrores] = useState({});
  const [enviando, setEnviando] = useState(false);

  async function pagar(e) {
    e.preventDefault();
    const err = {};
    if (numero.replace(/\D/g, "").length < 15) err.numero = "Escriba el número de la tarjeta.";
    const [mm, aa] = vence.split("/").map(Number);
    if (!mm || mm > 12 || aa === undefined || Number.isNaN(aa)) err.vence = "Use el formato MM/AA.";
    if (!/^\d{3,4}$/.test(cvc)) err.cvc = "De 3 o 4 dígitos.";
    if (!nombre.trim()) err.nombre = "Escriba el nombre del titular.";
    setErrores(err);
    if (Object.keys(err).length) return;
    setEnviando(true);
    const fallo = await onPagar(numero);
    if (fallo) setErrores({ numero: fallo });
    setEnviando(false);
  }

  return (
    <form onSubmit={pagar} className="pago-simulado" noValidate>
      <div className="form-group">
        <label htmlFor="t-numero">Número de tarjeta</label>
        <input id="t-numero" inputMode="numeric" autoComplete="off" placeholder="4242 4242 4242 4242" value={numero}
          className={errores.numero ? "input-error" : ""} onChange={(e) => setNumero(formatearTarjeta(e.target.value))} />
        {errores.numero && <div className="campo-error">{errores.numero}</div>}
      </div>
      <div className="pago-fila">
        <div className="form-group">
          <label htmlFor="t-vence">Vencimiento</label>
          <input id="t-vence" placeholder="MM/AA" value={vence} maxLength={5} className={errores.vence ? "input-error" : ""}
            onChange={(e) => setVence(e.target.value.replace(/[^\d/]/g, ""))} />
          {errores.vence && <div className="campo-error">{errores.vence}</div>}
        </div>
        <div className="form-group">
          <label htmlFor="t-cvc">CVC</label>
          <input id="t-cvc" inputMode="numeric" value={cvc} maxLength={4} className={errores.cvc ? "input-error" : ""}
            onChange={(e) => setCvc(e.target.value.replace(/\D/g, ""))} />
          {errores.cvc && <div className="campo-error">{errores.cvc}</div>}
        </div>
      </div>
      <div className="form-group">
        <label htmlFor="t-nombre">Titular</label>
        <input id="t-nombre" value={nombre} className={errores.nombre ? "input-error" : ""} onChange={(e) => setNombre(e.target.value)} placeholder="Como aparece en la tarjeta" />
        {errores.nombre && <div className="campo-error">{errores.nombre}</div>}
      </div>
      <button type="submit" className="update-button pago-boton" disabled={enviando || deshabilitado}>
        {enviando ? "Procesando pago…" : `Pagar ${formatoMoneda(total)}`}
      </button>
      <details className="pago-tarjetas">
        <summary>Tarjetas de prueba de Stripe</summary>
        <ul>
          {tarjetas.map((t) => (
            <li key={t.numero}>
              <button type="button" onClick={() => setNumero(formatearTarjeta(t.numero))}>{formatearTarjeta(t.numero)}</button>
              <span className={t.resultado === "aprobada" ? "pago-ok" : "pago-no"}>{t.descripcion}</span>
            </li>
          ))}
        </ul>
      </details>
    </form>
  );
}

/**
 * Checkout de una reservación retenida ("Pendiente de pago"): cotización, cuenta regresiva de la retención y pago con
 * Stripe en modo de prueba (o la simulación local). El servidor confirma con Stripe antes de dar la reservación por pagada.
 */
export default function CheckoutPage() {
  const { id } = useParams();
  const navegar = useNavigate();
  const notificar = useNotificar();
  const [config, setConfig] = useState(null);
  const [intento, setIntento] = useState(null);
  const [reservacion, setReservacion] = useState(null);
  const [error, setError] = useState(null);
  const [rechazo, setRechazo] = useState(null);
  const [vencida, setVencida] = useState(false);
  const iniciado = useRef(false);

  useEffect(() => {
    if (iniciado.current) return; // StrictMode monta dos veces: un solo PaymentIntent
    iniciado.current = true;
    (async () => {
      try {
        const [cfg, r] = await Promise.all([pagosApi.config(), reservacionesApi.obtener(id)]);
        setConfig(cfg);
        setReservacion(r);
        if (r.estadoPago === "Pagado") { navegar(`/reservaciones/${id}/recibo`, { replace: true }); return; }
        if (r.estado !== "Pendiente de pago") { setError(`La reservación ${r.folio} está «${r.estado}» y ya no puede pagarse.`); return; }
        setIntento(await pagosApi.iniciar(id));
      } catch (e) {
        setError(extraerError(e).mensaje);
      }
    })();
  }, [id, navegar]);

  const stripePromise = useMemo(() => (intento?.modo === "stripe" && intento.publishableKey ? obtenerStripe(intento.publishableKey) : null), [intento]);

  /** Aplica la respuesta del servidor. Devuelve un texto si hay que corregir algo en el formulario. */
  function aplicar(res) {
    setReservacion(res.reservacion);
    if (res.resultado === "aprobado") {
      notificar("exito", `¡Pago aprobado! Código de confirmación ${res.reservacion.codigoConfirmacion}.`);
      navegar(`/reservaciones/${id}/recibo?nuevo=1`, { replace: true });
    } else if (res.resultado === "rechazado") {
      setRechazo(res.mensaje);
    } else {
      notificar("error", res.mensaje);
    }
    return null;
  }

  async function confirmarStripe(paymentIntentId, mensajeStripe) {
    try {
      let res = await pagosApi.confirmar(id, paymentIntentId || intento.referencia);
      for (let i = 0; i < 4 && res.resultado === "pendiente"; i++) { // tarjetas que tardan unos segundos
        await new Promise((ok) => setTimeout(ok, 2000));
        res = await pagosApi.confirmar(id, intento.referencia);
      }
      if (res.resultado === "pendiente" && mensajeStripe) res = { ...res, mensaje: mensajeStripe };
      aplicar(res);
    } catch (e) {
      notificar("error", extraerError(e).mensaje);
    }
  }

  async function pagarSimulado(numero) {
    try {
      return aplicar(await pagosApi.confirmar(id, intento.referencia, numero));
    } catch (e) {
      const { mensaje, errores } = extraerError(e);
      return errores.tarjeta || mensaje;
    }
  }

  async function abandonar() {
    try { await pagosApi.liberar(id); } catch { /* si ya venció, no pasa nada */ }
    notificar("exito", "Se canceló el pago y la habitación quedó libre.");
    navegar("/reservaciones");
  }

  const r = reservacion;
  const nuevaBusqueda = r ? `/reservaciones/nueva?entrada=${r.fechaEntrada}&salida=${r.fechaSalida}&huespedes=${r.huespedes}&hotel=${r.idHotel}` : "/reservaciones/nueva";

  return (
    <div className="pagina flujo-reserva">
      <h2>Pago seguro</h2>
      <ol className="res-pasos">
        <li className="hecho">Fechas y huéspedes</li>
        <li className="hecho">Habitación</li>
        <li className="hecho">Datos del huésped</li>
        <li className="actual">Pago</li>
      </ol>

      {error && <ErrorCarga mensaje={error} />}
      {!error && !intento && !rechazo && <Cargando texto="Preparando el pago seguro…" />}

      {r && intento && (
        <div className="res-paso3">
          <section className="edit-room-form res-formulario pago-caja">
            <h3>Datos de pago</h3>
            {!rechazo && !vencida && <Cuenta expira={intento.retencionExpira} onVencer={() => setVencida(true)} />}

            {rechazo ? (
              <div className="pago-resultado">
                <div className="modal-aviso-error" role="alert"><strong>Pago rechazado.</strong> {rechazo}</div>
                <p>No se hizo ningún cargo. Puede volver a elegir la habitación (si sigue libre) y pagar con otra tarjeta.</p>
                <div className="form-actions">
                  <Link to={nuevaBusqueda} className="update-button pago-enlace">Intentar de nuevo</Link>
                  <Link to="/reservaciones" className="cancel-button">Mis reservaciones</Link>
                </div>
              </div>
            ) : vencida ? (
              <div className="pago-resultado">
                <div className="modal-aviso-error" role="alert">El tiempo para pagar terminó y la habitación se liberó.</div>
                <div className="form-actions">
                  <Link to={nuevaBusqueda} className="update-button pago-enlace">Buscar de nuevo</Link>
                  <Link to="/reservaciones" className="cancel-button">Mis reservaciones</Link>
                </div>
              </div>
            ) : intento.modo === "stripe" && stripePromise ? (
              <Elements stripe={stripePromise} options={{ clientSecret: intento.clientSecret, appearance: APARIENCIA, locale: "es-419" }}>
                <FormularioStripe total={intento.monto} onResultado={confirmarStripe} />
              </Elements>
            ) : (
              <>
                <p className="pago-modo">Modo de simulación de Stripe: no hay llaves configuradas, se aceptan solo tarjetas de prueba.</p>
                <FormularioSimulado total={intento.monto} tarjetas={config?.tarjetasPrueba || []} onPagar={pagarSimulado} />
              </>
            )}

            {!rechazo && !vencida && (
              <>
                <p className="pago-seguro">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true"><rect x="5" y="11" width="14" height="10" rx="2" /><path d="M8 11V7a4 4 0 018 0v4" /></svg>
                  {intento.modo === "stripe" ? "Pago procesado por Stripe en modo de prueba. Use la tarjeta 4242 4242 4242 4242, cualquier fecha futura y cualquier CVC." : "Ningún dato de tarjeta se guarda: solo la marca y los últimos 4 dígitos."}
                </p>
                <button type="button" className="enlace-cancelar" onClick={abandonar}>Cancelar y liberar la habitación</button>
              </>
            )}
          </section>

          <aside className="res-resumen">
            <h3>Su reservación</h3>
            <img src={urlImagen(r.imagenUrl) || "/images/bg.jpg"} alt="" onError={(e) => { e.currentTarget.src = "/images/bg.jpg"; }} />
            <dl>
              <dt>Folio</dt><dd><strong>{r.folio}</strong></dd>
              <dt>Hotel</dt><dd>{r.hotel}</dd>
              <dt>Habitación</dt><dd>{r.numeroHabitacion} · {r.tipo}</dd>
              <dt>Entrada</dt><dd>{fechaLarga(r.fechaEntrada)}</dd>
              <dt>Salida</dt><dd>{fechaLarga(r.fechaSalida)}</dd>
              <dt>Huéspedes</dt><dd>{r.huespedes}</dd>
            </dl>
            <dl className="pago-desglose">
              <dt>{r.noches} {r.noches === 1 ? "noche" : "noches"} × {formatoMoneda(r.precioNoche)}</dt><dd>{formatoMoneda(r.subtotal)}</dd>
              <dt>Impuestos (IVA {config?.tasaIva ?? 16} % + ISH {config?.tasaIsh ?? 3} %)</dt><dd>{formatoMoneda(r.impuestos)}</dd>
            </dl>
            <div className="res-total"><span>Total MXN</span><strong>{formatoMoneda(r.total)}</strong></div>
          </aside>
        </div>
      )}
    </div>
  );
}
