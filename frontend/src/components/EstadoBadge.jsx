import { slug } from "../utils/formato";

export default function EstadoBadge({ estado }) {
  return <span className={`badge ${String(estado).toLowerCase()}`}>{estado}</span>;
}

export function ActivoBadge({ activo }) {
  return <span className={`badge ${activo ? "activo" : "inactivo"}`}>{activo ? "Activo" : "Inactivo"}</span>;
}

/**
 * Pendiente de pago (coral) · Confirmada (verde) · Hospedada (azul noche) · Finalizada (azul petróleo)
 * · Cancelada / Expirada (gris) · Pago rechazado (rojo)
 */
export function ReservacionBadge({ estado }) {
  return <span className={`badge res-${slug(estado)}`}>{estado}</span>;
}

/** Estado del cobro: Pagado · Pendiente · Rechazado · Reembolsado · En recepción */
export function PagoBadge({ estado }) {
  if (!estado) return null;
  return <span className={`badge-pago pago-${slug(estado)}`}>{estado === "Pagado" ? "✓ Pagado" : estado}</span>;
}

export function OrigenBadge({ origen }) {
  const ia = origen === "Asistente IA";
  if (origen === "Recepción") return <span className="badge-origen recepcion">Recepción</span>;
  return <span className={`badge-origen ${ia ? "ia" : ""}`}>{ia ? "✦ Asistente IA" : "Manual"}</span>;
}

/** Estado del huésped en su registro de llegada: Pendiente de pago · Pagado · Hospedado · Finalizado · Cancelado · Expirado */
export function HuespedBadge({ estado }) {
  return <span className={`badge hue-${slug(estado)}`}>{estado}</span>;
}

/** Semáforo del tiempo en recepción. Siempre con texto (nunca solo color). */
export function Semaforo({ valor, minutos }) {
  if (!valor || valor === "NINGUNO") return null;
  const texto = { VERDE: "A tiempo", AMARILLO: "Atención", ROJO: "Demorado" }[valor];
  return <span className={`semaforo semaforo-${valor.toLowerCase()}`}><i aria-hidden="true" />{texto}{minutos !== undefined ? ` · ${minutos} min` : ""}</span>;
}
