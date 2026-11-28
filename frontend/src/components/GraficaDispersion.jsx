import { useEffect, useMemo, useRef, useState } from "react";

const ALTO = 380;
const M = { arriba: 16, derecha: 16, abajo: 34, izquierda: 44 };

/** Figura por grupo: además del color (codificación secundaria para daltonismo e impresión). */
export const FIGURAS = ["circulo", "cuadro", "rombo", "triangulo", "cruz", "circulo", "cuadro", "rombo"];

export function Figura({ figura, cx, cy, r, color, clase }) {
  const p = { fill: color, className: clase, stroke: "var(--superficie-grafica, #fcfcfb)", strokeWidth: 1 };
  switch (figura) {
    case "cuadro": return <rect x={cx - r} y={cy - r} width={r * 2} height={r * 2} rx={1} {...p} />;
    case "rombo": return <path d={`M${cx},${cy - r * 1.3} L${cx + r * 1.3},${cy} L${cx},${cy + r * 1.3} L${cx - r * 1.3},${cy} Z`} {...p} />;
    case "triangulo": return <path d={`M${cx},${cy - r * 1.3} L${cx + r * 1.2},${cy + r} L${cx - r * 1.2},${cy + r} Z`} {...p} />;
    case "cruz": return <path d={`M${cx - r},${cy - r * 0.35} H${cx - r * 0.35} V${cy - r} H${cx + r * 0.35} V${cy - r * 0.35} H${cx + r} V${cy + r * 0.35} H${cx + r * 0.35} V${cy + r} H${cx - r * 0.35} V${cy + r * 0.35} H${cx - r} Z`} {...p} />;
    default: return <circle cx={cx} cy={cy} r={r} {...p} />;
  }
}

/**
 * Mapa de clientes (PCA 2D) coloreado y con figura por segmento. Leyenda siempre visible; tooltip por punto con el
 * nombre del cliente y su segmento. Al pasar sobre la leyenda se resalta ese grupo.
 * puntos: [{ x, y, grupo, titulo, detalle }] · grupos: [{ id, nombre, color, figura }]
 */
export default function GraficaDispersion({ puntos, grupos, ejeX = "Componente 1", ejeY = "Componente 2", etiqueta }) {
  const caja = useRef(null);
  const [ancho, setAncho] = useState(640);
  const [activo, setActivo] = useState(null);
  const [resaltado, setResaltado] = useState(null);

  useEffect(() => {
    const el = caja.current;
    if (!el || !("ResizeObserver" in window)) return;
    const obs = new ResizeObserver(([e]) => setAncho(Math.max(300, Math.round(e.contentRect.width))));
    obs.observe(el);
    return () => obs.disconnect();
  }, []);

  const lim = useMemo(() => {
    const xs = puntos.map((p) => p.x);
    const ys = puntos.map((p) => p.y);
    const pad = (a, b) => (b - a) * 0.05 || 1;
    const [x0, x1, y0, y1] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)];
    return { x0: x0 - pad(x0, x1), x1: x1 + pad(x0, x1), y0: y0 - pad(y0, y1), y1: y1 + pad(y0, y1) };
  }, [puntos]);
  const porId = Object.fromEntries(grupos.map((g) => [g.id, g]));
  const sx = (v) => M.izquierda + ((v - lim.x0) / (lim.x1 - lim.x0)) * (ancho - M.izquierda - M.derecha);
  const sy = (v) => M.arriba + (1 - (v - lim.y0) / (lim.y1 - lim.y0)) * (ALTO - M.arriba - M.abajo);

  return (
    <div>
      <ul className="leyenda" aria-label="Segmentos">
        {grupos.map((g) => (
          <li key={g.id} onMouseEnter={() => setResaltado(g.id)} onMouseLeave={() => setResaltado(null)}>
            <svg width="14" height="14" aria-hidden="true"><Figura figura={g.figura} cx={7} cy={7} r={4.5} color={g.color} /></svg>
            {g.nombre}
          </li>
        ))}
      </ul>
      <div className="grafica" ref={caja} onMouseLeave={() => setActivo(null)}>
        <svg width={ancho} height={ALTO} role="img" aria-label={etiqueta}>
          <line x1={M.izquierda} x2={ancho - M.derecha} y1={sy(0)} y2={sy(0)} className="grafica-rejilla" />
          <line x1={sx(0)} x2={sx(0)} y1={M.arriba} y2={ALTO - M.abajo} className="grafica-rejilla" />
          <text x={(ancho + M.izquierda) / 2} y={ALTO - 8} textAnchor="middle" className="grafica-eje">{ejeX}</text>
          <text x={12} y={ALTO / 2} textAnchor="middle" className="grafica-eje" transform={`rotate(-90 12 ${ALTO / 2})`}>{ejeY}</text>
          {puntos.map((p, i) => {
            const g = porId[p.grupo];
            const tenue = resaltado !== null && resaltado !== p.grupo;
            return (
              <g key={i} onMouseEnter={() => setActivo(i)} style={{ opacity: tenue ? 0.12 : 0.85 }}>
                <circle cx={sx(p.x)} cy={sy(p.y)} r={9} fill="transparent" />
                <Figura figura={g?.figura} cx={sx(p.x)} cy={sy(p.y)} r={activo === i ? 6 : 4} color={g?.color || "#888"} />
              </g>
            );
          })}
        </svg>
        {activo !== null && (
          <div className="grafica-tooltip" style={{ left: Math.min(Math.max(sx(puntos[activo].x), 90), ancho - 90), top: Math.max(0, sy(puntos[activo].y) - 70) }}>
            <span>{porId[puntos[activo].grupo]?.nombre}</span>
            <strong>{puntos[activo].titulo}</strong>
            {puntos[activo].detalle && <span>{puntos[activo].detalle}</span>}
          </div>
        )}
      </div>
    </div>
  );
}
