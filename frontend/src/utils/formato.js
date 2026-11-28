const moneda = new Intl.NumberFormat("es-MX", { style: "currency", currency: "MXN" });

export function formatoMoneda(valor) {
  if (valor === null || valor === undefined || valor === "" || Number.isNaN(Number(valor))) return "—";
  return moneda.format(Number(valor));
}

export const ESTADOS = ["Disponible", "Reservada", "Ocupada", "Limpieza", "Mantenimiento"];

/** Estados del huésped en su registro de llegada (flujo de recepción). */
export const ESTADOS_HUESPED = ["Pendiente de pago", "Pagado", "Hospedado", "Finalizado", "Cancelado", "Expirado"];

/** 95 → "1 h 35 min" */
export function duracion(minutos) {
  if (minutos === null || minutos === undefined) return "—";
  const m = Math.max(0, Math.round(Number(minutos)));
  if (m < 60) return `${m} min`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h} h ${String(m % 60).padStart(2, "0")} min`;
  return `${Math.floor(h / 24)} d ${h % 24} h`;
}

export const REGEX_TELEFONO = /^(?=(?:\D*\d){10,15}\D*$)\+?[0-9\s\-()]+$/;
export const REGEX_CORREO = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+$/;

export const ESTADOS_RESERVACION = ["Pendiente de pago", "Confirmada", "Hospedada", "Finalizada", "Cancelada", "Pago rechazado", "Expirada"];

/** "Pago rechazado" → "pago-rechazado" (para clases CSS). */
export const slug = (t) => String(t || "").normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/(^-|-$)/g, "");

/** "2026-10-26T14:05:00" → "26/10/2026 14:05" */
export function fechaHora(iso) {
  if (!iso) return "—";
  return `${fechaCorta(iso)} ${String(iso).slice(11, 16)}`;
}

/** Porcentaje con un decimal: 72.5 → "72.5 %" */
export function porcentaje(v) {
  if (v === null || v === undefined || Number.isNaN(Number(v))) return "—";
  return `${Number(v).toLocaleString("es-MX", { minimumFractionDigits: 1, maximumFractionDigits: 1 })} %`;
}

/** Fecha local de hoy en formato AAAA-MM-DD. */
export function hoyISO() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

/** "2026-10-26" → "26/10/2026" */
export function fechaCorta(iso) {
  if (!iso) return "—";
  const [y, m, d] = String(iso).slice(0, 10).split("-");
  return `${d}/${m}/${y}`;
}

const LARGA = new Intl.DateTimeFormat("es-MX", { weekday: "short", day: "numeric", month: "short", year: "numeric" });
/** "2026-10-26" → "lun, 26 oct 2026" */
export function fechaLarga(iso) {
  if (!iso) return "—";
  const [y, m, d] = String(iso).slice(0, 10).split("-").map(Number);
  return LARGA.format(new Date(y, m - 1, d));
}

/** Nombre amigable de cada proveedor de IA. */
export function nombreProveedor(p) {
  return { groq: "Groq (rápido)", gemini: "Gemini (Google)", claude: "Claude (Anthropic)", ollama: "Ollama (local)" }[p] || p;
}
