import { useState } from "react";
import { abrirAsistente, SUGERENCIAS } from "./AsistenteFlotante";
import { puedeDictar } from "./voz";

/**
 * Tarjeta del asistente dentro del panel del administrador: escribir una pregunta (o dictarla) abre el panel del
 * asistente con la pregunta ya enviada. Las herramientas del admin consultan y operan ambas sucursales.
 */
export default function ConsolaIA({ sugerencias = SUGERENCIAS.ADMIN, titulo = "Pregunte al asistente de operación" }) {
  const [texto, setTexto] = useState("");
  const enviar = (t) => { if (t.trim()) { abrirAsistente(t.trim(), { enviar: true }); setTexto(""); } };
  return (
    <section className="adm-panel adm-consola">
      <div className="adm-consola-cabeza">
        <span className="ia-orbe" aria-hidden="true" />
        <div>
          <h3>{titulo}</h3>
          <p>Ocupación, llegadas y salidas de cualquier día, estado de habitaciones, cobros con Stripe, historial de clientes… y también
            puede registrar check-in, check-out o mandar una habitación a mantenimiento (siempre le pide confirmación).</p>
        </div>
      </div>
      <form className="adm-consola-caja" onSubmit={(e) => { e.preventDefault(); enviar(texto); }}>
        <input value={texto} onChange={(e) => setTexto(e.target.value)} maxLength={500}
          placeholder="Ej.: ¿Quién llega mañana al Hotel Paraíso y cuántas habitaciones quedan libres?" aria-label="Pregunta para el asistente" />
        {puedeDictar && (
          <button type="button" className="adm-consola-voz" onClick={() => abrirAsistente("", { voz: true })} title="Dictar por voz" aria-label="Dictar por voz">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><rect x="9" y="3" width="6" height="11" rx="3" /><path d="M5 11a7 7 0 0014 0M12 18v3" /></svg>
          </button>
        )}
        <button type="submit" disabled={!texto.trim()}>Preguntar</button>
      </form>
      <div className="adm-consola-chips">
        {sugerencias.map((s) => <button key={s} type="button" onClick={() => enviar(s)}>{s}</button>)}
      </div>
    </section>
  );
}
