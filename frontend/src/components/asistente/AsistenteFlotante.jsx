import { Fragment, useEffect, useRef, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { iaApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaCorta, formatoMoneda, nombreProveedor } from "../../utils/formato";
import { useSesion } from "../../auth/Sesion";
import { callar, hablar, puedeDictar, puedeHablar, useDictado, useVozDisponible } from "./voz";

const MAX_HISTORIAL = 12;
const FASES = ["Leyendo su mensaje…", "Consultando el sistema del hotel…", "Revisando disponibilidad y tarifas…", "Preparando la respuesta…"];
const EVENTO = "abrir-asistente";

/**
 * Abre el panel del asistente desde cualquier parte de la app (opcionalmente con un mensaje ya escrito).
 * Con { voz: true } empieza a escuchar el micrófono en cuanto se abre.
 */
export function abrirAsistente(texto = "", opciones = {}) {
  window.dispatchEvent(new CustomEvent(EVENTO, { detail: { texto, ...opciones } }));
}

// ---------------------------------------------------------------- íconos
const Icono = {
  cerrar: <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"><path d="M6 6l12 12M18 6L6 18" /></svg>,
  nueva: <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M12 20h9" /><path d="M16.5 3.5a2.1 2.1 0 013 3L7 19l-4 1 1-4z" /></svg>,
  menu: <svg width="17" height="17" viewBox="0 0 24 24" fill="currentColor"><circle cx="5" cy="5" r="1.7" /><circle cx="12" cy="5" r="1.7" /><circle cx="19" cy="5" r="1.7" /><circle cx="5" cy="12" r="1.7" /><circle cx="12" cy="12" r="1.7" /><circle cx="19" cy="12" r="1.7" /><circle cx="5" cy="19" r="1.7" /><circle cx="12" cy="19" r="1.7" /><circle cx="19" cy="19" r="1.7" /></svg>,
  enviar: <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round"><path d="M12 19V5M5 12l7-7 7 7" /></svg>,
  chispa: <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinejoin="round"><path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z" /><path d="M19 15l.8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8z" /></svg>,
  copiar: <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"><rect x="9" y="9" width="11" height="11" rx="2" /><path d="M5 15V6a2 2 0 012-2h9" /></svg>,
  calendario: <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#fff" strokeWidth="1.8" strokeLinecap="round"><rect x="3" y="5" width="18" height="16" rx="2" /><path d="M3 10h18M8 3v4M16 3v4" /></svg>,
  abrir: <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M7 17L17 7M9 7h8v8" /></svg>,
  microfono: <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round"><rect x="9" y="3" width="6" height="11" rx="3" /><path d="M5 11a7 7 0 0014 0M12 18v3" /></svg>,
  detener: <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="6" width="12" height="12" rx="2" /></svg>,
  bocina: <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M4 9v6h4l5 4V5L8 9z" /><path d="M16 9a4 4 0 010 6M18.5 6.5a8 8 0 010 11" /></svg>,
  silencio: <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M4 9v6h4l5 4V5L8 9z" /><path d="M17 9l5 6M22 9l-5 6" /></svg>,
  escuchar: <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round"><path d="M4 9v6h4l5 4V5L8 9z" /><path d="M16 9a4 4 0 010 6" /></svg>,
};

/** Formato ligero para las respuestas del modelo: párrafos, viñetas, tablas markdown y **negritas** (sin HTML inseguro). */
function TextoIA({ texto }) {
  const negritas = (linea) => linea.split(/(\*\*[^*]+\*\*)/g).map((p, i) =>
    p.startsWith("**") && p.endsWith("**") ? <strong key={i}>{p.slice(2, -2)}</strong> : <Fragment key={i}>{p}</Fragment>);
  const celdas = (linea) => linea.replace(/^\|/, "").replace(/\|$/, "").split("|").map((c) => c.trim());
  const bloques = [];
  let lista = null;
  let tabla = null;
  texto.split("\n").forEach((cruda, i) => {
    const linea = cruda.trim();
    if (/^\|.*\|$/.test(linea)) {
      lista = null;
      if (/^\|[\s:|-]+\|$/.test(linea)) return; // separador |---|---|
      if (!tabla) { tabla = { tipo: "tabla", cabecera: celdas(linea), filas: [] }; bloques.push(tabla); }
      else tabla.filas.push(celdas(linea));
      return;
    }
    tabla = null;
    const viñeta = linea.match(/^([-*•]|\d+[.)])\s+(.*)$/);
    if (viñeta) {
      if (!lista) { lista = []; bloques.push({ tipo: "lista", items: lista }); }
      lista.push(viñeta[2]);
    } else {
      lista = null;
      if (linea) bloques.push({ tipo: "p", texto: linea.replace(/^#+\s*/, ""), titulo: /^#+\s/.test(linea) });
    }
  });
  return bloques.map((b, i) => {
    if (b.tipo === "lista") return <ul key={i}>{b.items.map((t, j) => <li key={j}>{negritas(t)}</li>)}</ul>;
    if (b.tipo === "tabla") return (
      <div key={i} className="ia-tabla-wrap">
        <table className="ia-tabla">
          <thead><tr>{b.cabecera.map((c, j) => <th key={j}>{negritas(c)}</th>)}</tr></thead>
          <tbody>{b.filas.map((f, j) => <tr key={j}>{f.map((c, k) => <td key={k}>{negritas(c)}</td>)}</tr>)}</tbody>
        </table>
      </div>
    );
    return <p key={i} className={b.titulo ? "ia-subtitulo" : undefined}>{negritas(b.texto)}</p>;
  });
}

/** Preguntas sugeridas cuando la conversación está vacía (según el rol). */
export const SUGERENCIAS = {
  ADMIN: [
    "¿Cómo va la operación de hoy?",
    "¿Quién llega mañana y quién sale?",
    "¿Qué habitaciones están en mantenimiento?",
    "Compara las sucursales de los últimos 30 días: ocupación, ADR y RevPAR",
    "¿Hubo pagos rechazados esta semana?",
    "Busca las reservaciones de María López",
  ],
  RECEPCIONISTA: [
    "¿Quién llega hoy y quién sale?",
    "¿Qué habitaciones están en limpieza?",
    "¿Qué huéspedes están hospedados ahora?",
    "Busca la reservación de Jorge Castillo",
  ],
  GERENTE: [
    "Compara las sucursales de los últimos 30 días: ocupación, ADR y RevPAR",
    "¿Cuál es la tasa de cancelación de este mes?",
    "¿Cuánto llevamos de ingresos este mes?",
    "¿Cómo va la ocupación de hoy?",
  ],
  HUESPED: [
    "Quiero una habitación doble este fin de semana para 2 personas",
    "¿Qué tipos de habitación tienen y cuánto cuestan?",
    "Muéstrame mis reservaciones",
    "¿Ya se registró mi pago?",
  ],
};

/** Tarjeta oscura con la reservación que hizo la IA. Si quedó retenida, lleva directo al pago con Stripe. */
function TarjetaReservacion({ r, onIr }) {
  const cancelada = ["Cancelada", "Expirada", "Pago rechazado"].includes(r.estado);
  const pendiente = r.estado === "Pendiente de pago";
  return (
    <Link to={pendiente ? `/pago/${r.id}` : "/reservaciones"} className={`ia-chip ${cancelada ? "cancelada" : ""} ${pendiente ? "pendiente" : ""}`} onClick={onIr}>
      <span className="ia-chip-icono">{Icono.calendario}</span>
      <span className="ia-chip-texto">
        <strong>{r.folio} · {pendiente ? "Pendiente de pago — Pagar ahora" : r.estado}</strong>
        <small>{r.hotel} · Hab. {r.numeroHabitacion} · {fechaCorta(r.fechaEntrada)} → {fechaCorta(r.fechaSalida)} · {formatoMoneda(r.total)}</small>
      </span>
      <span className="ia-chip-accion" aria-hidden="true">{Icono.abrir}</span>
    </Link>
  );
}

/**
 * Asistente de IA como botón flotante + panel lateral (disponible en todas las páginas).
 * Envía el historial para que la IA recuerde la conversación y pueda completar reservaciones en varios mensajes.
 */
export default function AsistenteFlotante() {
  const { autenticado, usuario, esHuesped } = useSesion();
  const ubicacion = useLocation();
  const [abierto, setAbierto] = useState(false);
  const [mensajes, setMensajes] = useState([]);
  const [texto, setTexto] = useState("");
  const [cargando, setCargando] = useState(false);
  const [menu, setMenu] = useState(false);
  const [proveedores, setProveedores] = useState({ disponibles: [], porDefecto: "" });
  const [proveedor, setProveedor] = useState("");
  const [copiado, setCopiado] = useState(null);
  const [aviso, setAviso] = useState(false);
  const [fase, setFase] = useState(0);
  const fin = useRef(null);
  const entrada = useRef(null);
  const clave = usuario ? `hp.chat.${usuario.id}` : null;

  // ---- voz: dictado es-MX en tiempo real y respuesta hablada con voz femenina mexicana
  const { voz: vozNavegador, servidor: vozServidor } = useVozDisponible();
  const [respuestaHablada, setRespuestaHablada] = useState(() => {
    try { return localStorage.getItem("hp.voz.respuesta") !== "0"; } catch { return true; }
  });
  const [hablando, setHablando] = useState(null); // índice del mensaje que se está leyendo
  const [amplio, setAmplio] = useState(false); // panel ancho (tablas del administrador)
  const enviarRef = useRef(null);
  const dictado = useDictado({
    onParcial: (t) => setTexto(t),
    onFinal: (t) => { setTexto(t); enviarRef.current?.(t, true); },
  });
  useEffect(() => {
    try { localStorage.setItem("hp.voz.respuesta", respuestaHablada ? "1" : "0"); } catch { /* sin almacenamiento */ }
    if (!respuestaHablada) { callar(); setHablando(null); }
  }, [respuestaHablada]);

  async function leer(t, i) {
    if (hablando === i) { callar(); setHablando(null); return; }
    await hablar(t, { servidor: vozServidor, alIniciar: () => setHablando(i), alTerminar: () => setHablando((h) => (h === i ? null : h)) });
  }

  // Conversación guardada por usuario durante la sesión del navegador
  useEffect(() => {
    if (!clave) { setMensajes([]); return; }
    try { setMensajes(JSON.parse(sessionStorage.getItem(clave) || "[]")); } catch { setMensajes([]); }
  }, [clave]);
  useEffect(() => {
    if (!clave) return;
    try { sessionStorage.setItem(clave, JSON.stringify(mensajes.slice(-40))); } catch { /* sin almacenamiento */ }
  }, [mensajes, clave]);

  useEffect(() => {
    if (!autenticado) return;
    iaApi.proveedores().then((i) => { setProveedores(i); setProveedor(i.porDefecto); }).catch(() => {});
  }, [autenticado]);

  // Abrir desde otros botones de la app
  useEffect(() => {
    const alAbrir = (e) => {
      const d = typeof e.detail === "string" ? { texto: e.detail } : e.detail || {};
      setAbierto(true);
      if (d.texto && d.enviar) setTimeout(() => enviarRef.current?.(d.texto), 200);
      else if (d.texto) setTexto(d.texto);
      if (d.voz) setTimeout(() => dictado.iniciar(), 350);
    };
    window.addEventListener(EVENTO, alAbrir);
    return () => window.removeEventListener(EVENTO, alAbrir);
  }, []);

  // Escape cierra; al abrir se enfoca la caja de texto
  useEffect(() => {
    if (!abierto) return;
    setAviso(false);
    setTimeout(() => entrada.current?.focus(), 250);
    const alTeclear = (e) => { if (e.key === "Escape") { setMenu(false); setAbierto(false); callar(); } };
    window.addEventListener("keydown", alTeclear);
    return () => window.removeEventListener("keydown", alTeclear);
  }, [abierto]);

  // Mientras la IA trabaja se muestra qué está haciendo (la espera se percibe más corta)
  useEffect(() => {
    if (!cargando) { setFase(0); return; }
    const t = setInterval(() => setFase((f) => Math.min(f + 1, FASES.length - 1)), 1600);
    return () => clearInterval(t);
  }, [cargando]);

  useEffect(() => { fin.current?.scrollIntoView({ behavior: "smooth", block: "end" }); }, [mensajes, cargando, abierto]);

  // Saludo discreto una vez por sesión del navegador
  useEffect(() => {
    let visto = false;
    try { visto = sessionStorage.getItem("hp.chat.saludo") === "1"; } catch { /* nada */ }
    if (visto) return;
    const t = setTimeout(() => { setAviso(true); try { sessionStorage.setItem("hp.chat.saludo", "1"); } catch { /* nada */ } }, 2500);
    return () => clearTimeout(t);
  }, []);

  // Ajusta la altura del cuadro de texto (1 a 5 líneas)
  useEffect(() => {
    const el = entrada.current;
    if (!el) return;
    el.style.height = "auto";
    el.style.height = Math.min(el.scrollHeight, 120) + "px";
  }, [texto, abierto]);

  if (["/acceso", "/registro", "/verificar", "/verificacion-pendiente", "/seguridad/cerrar-sesiones"].includes(ubicacion.pathname)) return null;

  async function enviar(dictadoTexto, porVoz = false) {
    const t = (typeof dictadoTexto === "string" ? dictadoTexto : texto).trim();
    if (!t || cargando) return;
    const historial = mensajes.filter((m) => m.rol !== "error").slice(-MAX_HISTORIAL).map((m) => ({ rol: m.rol, texto: m.texto.slice(0, 4000) }));
    setMensajes((m) => [...m, { rol: "usuario", texto: t, voz: porVoz }]);
    setTexto("");
    setCargando(true);
    try {
      const r = await iaApi.preguntar(t, proveedor, historial, porVoz);
      const respuesta = r.respuesta || "No obtuve una respuesta. ¿Puede reformular su pregunta?";
      const indice = mensajes.length + 1; // [..., pregunta, respuesta]
      setMensajes((m) => [...m, {
        rol: "asistente",
        texto: respuesta,
        reservaciones: r.reservaciones || [],
        herramientas: (r.herramientas || []).map((h) => h.herramienta),
        segundos: (r.milisegundos / 1000).toFixed(1),
      }]);
      // si la pregunta se hizo por voz, la asistente responde en voz alta (voz femenina es-MX)
      if (porVoz && respuestaHablada) setTimeout(() => leer(respuesta, indice), 0);
    } catch (e) {
      setMensajes((m) => [...m, { rol: "error", texto: extraerError(e).mensaje }]);
    } finally {
      setCargando(false);
    }
  }

  enviarRef.current = enviar;

  function copiar(t, i) {
    navigator.clipboard?.writeText(t).then(() => { setCopiado(i); setTimeout(() => setCopiado(null), 1500); }).catch(() => {});
  }

  const nombreModelo = nombreProveedor;

  return (
    <>
      {/* ---------- botón flotante ---------- */}
      <div className={`ia-lanzador-zona ${abierto ? "oculto" : ""}`}>
        {aviso && !abierto && (
          <div className="ia-burbuja-aviso" role="status">
            <button type="button" aria-label="Cerrar aviso" onClick={() => setAviso(false)}>×</button>
            ¿Le ayudo a encontrar habitación o a reservar?
          </div>
        )}
        {puedeDictar && autenticado && (
          <button type="button" className="ia-lanzador-voz" onClick={() => abrirAsistente("", { voz: true })} aria-label="Hablar con la asistente por voz" title="Hablar por voz">
            {Icono.microfono}
          </button>
        )}
        <button type="button" className="ia-lanzador" onClick={() => setAbierto(true)} aria-label="Abrir el asistente de IA" title="Asistente de IA">
          <span className="ia-orbe" aria-hidden="true" />
          <span className="ia-lanzador-chispa" aria-hidden="true">{Icono.chispa}</span>
        </button>
      </div>

      {/* ---------- panel ---------- */}
      <div className={`ia-velo ${abierto ? "visible" : ""}`} onClick={() => setAbierto(false)} aria-hidden="true" />
      <aside className={`ia-panel ${abierto ? "abierto" : ""} ${amplio ? "amplio" : ""}`} role="dialog" aria-modal="false" aria-label="Asistente de IA" aria-hidden={!abierto}>
        <header className="ia-panel-cabecera">
          <span className="ia-orbe grande" aria-hidden="true" />
          <div className="ia-panel-titulo">
            <strong>{esHuesped ? "Asistente Paraíso" : "Asistente de operación"}</strong>
            <span><i className="ia-punto" />{dictado.escuchando ? "Escuchando…" : hablando !== null ? "Hablando…" : "En línea · texto y voz"}</span>
          </div>
          <div className="ia-panel-acciones">
            <button type="button" className="ia-solo-escritorio" title={amplio ? "Reducir panel" : "Ampliar panel"} aria-label={amplio ? "Reducir panel" : "Ampliar panel"}
              aria-pressed={amplio} onClick={() => setAmplio((v) => !v)}>
              {amplio
                ? <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M4 14h6v6M20 10h-6V4M14 10l7-7M3 21l7-7" /></svg>
                : <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M15 3h6v6M9 21H3v-6M21 3l-7 7M3 21l7-7" /></svg>}
            </button>
            {autenticado && (puedeHablar || vozServidor) && (
              <button type="button" className={respuestaHablada ? "on" : ""} aria-pressed={respuestaHablada}
                title={respuestaHablada ? "Respuestas por voz activadas (voz femenina, español de México)" : "Respuestas por voz desactivadas"}
                aria-label="Respuestas por voz" onClick={() => setRespuestaHablada((v) => !v)}>
                {respuestaHablada ? Icono.bocina : Icono.silencio}
              </button>
            )}
            {autenticado && (
              <>
                <button type="button" title="Nueva conversación" aria-label="Nueva conversación" disabled={cargando || mensajes.length === 0}
                  onClick={() => { setMensajes([]); setMenu(false); }}>{Icono.nueva}</button>
                <div className="ia-menu-zona">
                  <button type="button" title="Opciones" aria-label="Opciones" aria-expanded={menu} onClick={() => setMenu(!menu)}>{Icono.menu}</button>
                  {menu && (
                    <div className="ia-menu">
                      <div className="ia-menu-titulo">Modelo de IA</div>
                      {proveedores.disponibles.map((p) => (
                        <button key={p} type="button" className={p === proveedor ? "on" : ""} onClick={() => { setProveedor(p); setMenu(false); }}>
                          {nombreModelo(p)} {p === proveedor && "✓"}
                        </button>
                      ))}
                      <Link to="/reservaciones" onClick={() => { setMenu(false); setAbierto(false); }}>Ver mis reservaciones</Link>
                    </div>
                  )}
                </div>
              </>
            )}
            <button type="button" title="Cerrar" aria-label="Cerrar asistente" onClick={() => setAbierto(false)}>{Icono.cerrar}</button>
          </div>
        </header>

        <div className="ia-panel-mensajes" aria-live="polite">
          <div className="ia-msj asistente">
            <div className="ia-burbuja">
              <p><strong>¡Hola{usuario ? `, ${usuario.nombre}` : ""}!</strong></p>
              {!autenticado ? (
                <p>Inicie sesión para que pueda consultar disponibilidad y hacer su reservación.</p>
              ) : esHuesped ? (
                <p>¿Busca habitación? Escriba o toque el micrófono y dígame las fechas y cuántas personas. Puedo apartar la habitación para que la pague en línea, y consultar o cancelar <strong>sus</strong> reservaciones.</p>
              ) : (
                <p>Pregúnteme por la operación de ambas sucursales: llegadas y salidas de hoy, ocupación, ingresos, ADR, RevPAR, cancelaciones, cobros con Stripe o el historial de un cliente.</p>
              )}
            </div>
            {!autenticado && (
              <Link className="ia-boton-acceso" to={`/acceso?siguiente=${encodeURIComponent(ubicacion.pathname)}`} onClick={() => setAbierto(false)}>
                Iniciar sesión
              </Link>
            )}
          </div>

          {autenticado && mensajes.length === 0 && !cargando && (
            <div className="ia-sugerencias" aria-label="Preguntas sugeridas">
              {(SUGERENCIAS[usuario?.rol] || SUGERENCIAS.HUESPED).map((t) => (
                <button key={t} type="button" onClick={() => enviar(t)}>{t}</button>
              ))}
            </div>
          )}

          {mensajes.map((m, i) => (
            m.rol === "usuario" ? (
              <div key={i} className="ia-msj usuario"><div className="ia-burbuja">{m.voz && <span className="ia-dictado" title="Dictado por voz">{Icono.microfono}</span>}{m.texto}</div></div>
            ) : m.rol === "error" ? (
              <div key={i} className="ia-msj asistente"><div className="ia-burbuja error">{m.texto}</div></div>
            ) : (
              <div key={i} className="ia-msj asistente">
                <div className="ia-burbuja">
                  <TextoIA texto={m.texto} />
                  <div className="ia-burbuja-acciones">
                    <button type="button" onClick={() => copiar(m.texto, i)} title="Copiar respuesta" aria-label="Copiar respuesta">
                      {Icono.copiar}{copiado === i && <span>Copiado</span>}
                    </button>
                    {(puedeHablar || vozServidor) && (
                      <button type="button" onClick={() => leer(m.texto, i)} title={hablando === i ? "Detener" : "Escuchar respuesta"}
                        aria-label={hablando === i ? "Detener lectura" : "Escuchar respuesta"} className={hablando === i ? "hablando" : ""}>
                        {hablando === i ? Icono.detener : Icono.escuchar}{hablando === i && <span>Leyendo…</span>}
                      </button>
                    )}
                  </div>
                </div>
                {m.reservaciones?.map((r) => <TarjetaReservacion key={r.folio + r.estado} r={r} onIr={() => setAbierto(false)} />)}
                {m.herramientas?.length > 0 && (
                  <div className="ia-fuente" title={m.herramientas.join(", ")}>Consultado en el sistema · {m.segundos} s</div>
                )}
              </div>
            )
          ))}

          {cargando && (
            <div className="ia-msj asistente">
              <div className="ia-escribiendo"><span /><span /><span /><em key={fase}>{FASES[fase]}</em></div>
            </div>
          )}
          <div ref={fin} />
        </div>

        <form className="ia-panel-entrada" onSubmit={(e) => { e.preventDefault(); enviar(); }}>
          <div className={`ia-caja ${!autenticado ? "deshabilitada" : ""}`}>
            <span className="ia-caja-icono" aria-hidden="true">{Icono.chispa}</span>
            <textarea ref={entrada} rows={1} maxLength={500} value={texto} disabled={!autenticado}
              readOnly={dictado.escuchando}
              placeholder={!autenticado ? "Inicie sesión para escribir" : dictado.escuchando ? "Hable ahora… (español de México)" : "Escriba o toque el micrófono…"}
              onChange={(e) => setTexto(e.target.value)}
              onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); enviar(); } }} />
            {puedeDictar && (
              <button type="button" className={`ia-microfono ${dictado.escuchando ? "escuchando" : ""}`} disabled={!autenticado || cargando}
                onClick={() => (dictado.escuchando ? dictado.detener() : dictado.iniciar())}
                aria-label={dictado.escuchando ? "Dejar de escuchar" : "Hablar con la asistente"} aria-pressed={dictado.escuchando}
                title={dictado.escuchando ? "Dejar de escuchar" : "Hablar (español de México)"}>
                {dictado.escuchando ? Icono.detener : Icono.microfono}
              </button>
            )}
            <button type="submit" className="ia-enviar" disabled={!autenticado || cargando || !texto.trim() || dictado.escuchando} aria-label="Enviar">{Icono.enviar}</button>
          </div>
          {dictado.escuchando && <div className="ia-onda" aria-hidden="true"><i /><i /><i /><i /><i /></div>}
          {dictado.error && <p className="ia-voz-error" role="alert">{dictado.error} <button type="button" onClick={dictado.limpiarError}>×</button></p>}
          <p className="ia-legal">
            La IA consulta los datos reales del hotel y puede equivocarse; revise su folio en «Reservaciones».
            {(puedeHablar || vozServidor) && <> Voz: {vozServidor ? "es-MX Dalia (neuronal)" : vozNavegador ? vozNavegador.name : "español de México"}.</>}
          </p>
        </form>
      </aside>
    </>
  );
}
