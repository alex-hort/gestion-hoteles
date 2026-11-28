import { useCallback, useEffect, useRef, useState } from "react";
import { vozApi } from "../../api/servicios";

/**
 * Voz del asistente con la Web Speech API del navegador:
 *  - Entrada (speech-to-text): SpeechRecognition en es-MX con resultados parciales (transcripción en tiempo real).
 *  - Salida (text-to-speech): speechSynthesis con una voz FEMENINA en español de México; si el servidor tiene
 *    AZURE_SPEECH_KEY se usa la voz neuronal es-MX-DaliaNeural (MP3 generado en el backend).
 */

const IDIOMA = "es-MX";
// Voces femeninas conocidas por plataforma (Windows/Edge, macOS/iOS, Android/Chrome)
const FEMENINAS = ["dalia", "sabina", "paulina", "renata", "marisol", "hilda", "beatriz", "larissa", "candela", "nuria", "yolanda",
  "google español de estados unidos", "female", "mujer", "mónica", "monica", "paloma", "elvira", "lupe", "valeria"];
const MASCULINAS = ["jorge", "juan", "raul", "raúl", "pablo", "diego", "carlos", "gerardo", "liberto", "cecilio", "male", "hombre", "eddy", "reed", "rocko", "grandpa"];

export const ReconocimientoVoz = typeof window !== "undefined" ? (window.SpeechRecognition || window.webkitSpeechRecognition) : null;
export const puedeDictar = Boolean(ReconocimientoVoz);
export const puedeHablar = typeof window !== "undefined" && "speechSynthesis" in window;

/** Elige la mejor voz femenina en español de México disponible en este navegador. */
export function elegirVoz() {
  if (!puedeHablar) return null;
  const voces = window.speechSynthesis.getVoices().filter((v) => v.lang?.toLowerCase().startsWith("es"));
  const nombre = (v) => v.name.toLowerCase();
  const esFemenina = (v) => FEMENINAS.some((f) => nombre(v).includes(f));
  const esMasculina = (v) => MASCULINAS.some((m) => nombre(v).includes(m));
  const puntos = (v) => {
    const lang = v.lang.toLowerCase().replace("_", "-");
    let p = 0;
    if (lang === "es-mx") p += 40; else if (lang === "es-us" || lang === "es-419") p += 25; else p += 5;
    if (esFemenina(v)) p += 30;
    if (esMasculina(v)) p -= 60;
    if (/natural|neural|online/i.test(v.name)) p += 8; // voces neuronales de Edge
    return p;
  };
  return voces.sort((a, b) => puntos(b) - puntos(a))[0] || null;
}

const MESES = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"];
const deletrear = (codigo) => codigo.replace(/-/g, " ").split(" ").map((parte) => parte.split("").join(" ")).join(", ");

/**
 * Prepara el texto para leerlo en voz alta sin ambigüedades: quita markdown, emojis y URLs; fechas a "5 de noviembre
 * de 2026"; montos a "4,462.50 pesos"; folios y códigos (RES-AB12CD, HP-7KQ2M9XA) deletreados.
 */
export function textoParaVoz(texto) {
  return String(texto || "")
    .replace(/https?:\/\/\S+/g, "")
    .replace(/[*_`#>|]/g, "")
    .replace(/^\s*[-•]\s+/gm, "")
    .replace(/[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}✦✓]/gu, "")
    .replace(/\b(\d{4})-(\d{2})-(\d{2})\b/g, (_, y, m, d) => `${Number(d)} de ${MESES[Number(m) - 1]} de ${y}`)
    .replace(/\b(\d{1,2})\/(\d{1,2})\/(\d{4})\b/g, (_, d, m, y) => `${Number(d)} de ${MESES[Number(m) - 1] || m} de ${y}`)
    .replace(/\$\s?([\d,]+(?:\.\d{1,2})?)\s*(MXN|pesos)?/gi, (_, n) => `${n.replace(/\.00$/, "")} pesos`)
    .replace(/([\d,]+(?:\.\d{1,2})?)\s*MXN\b/g, (_, n) => `${n.replace(/\.00$/, "")} pesos`)
    .replace(/\b(RES|HP|REC)-([A-Z0-9-]{4,})\b/g, (c) => deletrear(c))
    .replace(/→/g, " al ")
    .replace(/·/g, ", ")
    .replace(/\s{2,}/g, " ")
    .trim();
}

/** Parte el texto en frases (Chrome corta los enunciados muy largos). */
function frases(t) {
  return t.match(/[^.!?¿¡\n]+[.!?]*|\n/g)?.map((s) => s.trim()).filter(Boolean) || [t];
}

let audioActual = null;

/** Detiene cualquier lectura en curso. */
export function callar() {
  if (puedeHablar) window.speechSynthesis.cancel();
  if (audioActual) { audioActual.pause(); audioActual = null; }
}

/**
 * Lee el texto con la voz femenina es-MX. Devuelve una promesa que se resuelve al terminar.
 * servidor = true usa el MP3 de Azure (es-MX-DaliaNeural); si falla, cae a la voz del navegador.
 */
export async function hablar(texto, { servidor = false, alIniciar, alTerminar } = {}) {
  const limpio = textoParaVoz(texto);
  callar();
  if (!limpio) return;
  if (servidor) {
    try {
      const blob = await vozApi.sintetizar(limpio);
      const url = URL.createObjectURL(blob);
      audioActual = new Audio(url);
      alIniciar?.();
      await new Promise((ok) => {
        audioActual.onended = ok;
        audioActual.onerror = ok;
        audioActual.play().catch(ok);
      });
      URL.revokeObjectURL(url);
      alTerminar?.();
      return;
    } catch {
      /* sin servicio de voz en el servidor: se usa el navegador */
    }
  }
  if (!puedeHablar) return;
  const voz = elegirVoz();
  const partes = frases(limpio);
  alIniciar?.();
  await new Promise((ok) => {
    partes.forEach((p, i) => {
      const u = new SpeechSynthesisUtterance(p);
      u.lang = voz?.lang || IDIOMA;
      if (voz) u.voice = voz;
      u.rate = 1;
      u.pitch = 1.05;
      if (i === partes.length - 1) { u.onend = ok; u.onerror = ok; }
      window.speechSynthesis.speak(u);
    });
  });
  alTerminar?.();
}

/** Las voces del navegador se cargan de forma asíncrona: este hook avisa cuando ya están. */
export function useVozDisponible() {
  const [voz, setVoz] = useState(() => elegirVoz());
  const [servidor, setServidor] = useState(false);
  useEffect(() => {
    if (puedeHablar) {
      const actualizar = () => setVoz(elegirVoz());
      window.speechSynthesis.addEventListener?.("voiceschanged", actualizar);
      actualizar();
      return () => window.speechSynthesis.removeEventListener?.("voiceschanged", actualizar);
    }
    return undefined;
  }, []);
  useEffect(() => { vozApi.config().then((c) => setServidor(Boolean(c.sintesisServidor))).catch(() => {}); }, []);
  return { voz, servidor };
}

/**
 * Dictado por micrófono en es-MX con transcripción en tiempo real.
 * onParcial(texto) se llama mientras la persona habla; onFinal(texto) al terminar la frase.
 */
export function useDictado({ onParcial, onFinal }) {
  const [escuchando, setEscuchando] = useState(false);
  const [error, setError] = useState(null);
  const rec = useRef(null);
  const textoFinal = useRef("");
  const cb = useRef({ onParcial, onFinal });
  cb.current = { onParcial, onFinal };

  const detener = useCallback(() => { rec.current?.stop(); }, []);

  const iniciar = useCallback(() => {
    if (!ReconocimientoVoz) { setError("Su navegador no permite dictar por voz. Use Chrome, Edge o Safari."); return; }
    callar(); // si la asistente está hablando, se calla para escuchar
    setError(null);
    textoFinal.current = "";
    const r = new ReconocimientoVoz();
    r.lang = IDIOMA;
    r.interimResults = true;
    r.continuous = false;
    r.maxAlternatives = 1;
    r.onresult = (e) => {
      let parcial = "";
      for (let i = e.resultIndex; i < e.results.length; i++) {
        const t = e.results[i][0].transcript;
        if (e.results[i].isFinal) textoFinal.current += t;
        else parcial += t;
      }
      cb.current.onParcial?.((textoFinal.current + " " + parcial).trim());
    };
    r.onerror = (e) => {
      const mensajes = {
        "not-allowed": "Permita el acceso al micrófono para hablar con la asistente.",
        "service-not-allowed": "Permita el acceso al micrófono para hablar con la asistente.",
        "no-speech": "No escuché nada. Toque el micrófono e intente de nuevo.",
        "audio-capture": "No se encontró un micrófono.",
        network: "El reconocimiento de voz necesita conexión a internet.",
      };
      if (e.error !== "aborted") setError(mensajes[e.error] || "No se pudo usar el micrófono.");
    };
    r.onend = () => {
      setEscuchando(false);
      rec.current = null;
      const t = textoFinal.current.trim();
      if (t) cb.current.onFinal?.(t);
    };
    rec.current = r;
    try {
      r.start();
      setEscuchando(true);
    } catch {
      setError("No se pudo iniciar el micrófono.");
    }
  }, []);

  useEffect(() => () => rec.current?.abort(), []);
  return { escuchando, iniciar, detener, error, limpiarError: () => setError(null) };
}
