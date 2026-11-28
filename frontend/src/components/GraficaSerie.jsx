import { useEffect, useMemo, useRef, useState } from "react";
import { fechaCorta } from "../utils/formato";

const ALTO = 220;
const M = { arriba: 22, derecha: 12, abajo: 28, izquierda: 56 };

/** Ticks "limpios" (0, 1,000, 2,000…) para el eje Y. */
function ticks(max, n = 4) {
  if (max <= 0) return [0, 1];
  const crudo = max / n;
  const pot = 10 ** Math.floor(Math.log10(crudo));
  const paso = [1, 2, 2.5, 5, 10].map((x) => x * pot).find((x) => x >= crudo);
  const lista = [];
  for (let v = 0; v <= max + paso * 0.001; v += paso) lista.push(v);
  if (lista[lista.length - 1] < max) lista.push(lista[lista.length - 1] + paso);
  return lista;
}

/**
 * Serie diaria de un solo indicador (una sola serie → sin leyenda; el título la nombra).
 * tipo="barras" (ingresos) o "linea" (ocupación %). Tooltip al pasar el cursor y etiqueta solo en el máximo.
 * puntos: [{ fecha, valor }] · formato: (valor) => texto
 */
export default function GraficaSerie({ puntos, tipo = "barras", formato = String, maximo, etiqueta }) {
  const caja = useRef(null);
  const [ancho, setAncho] = useState(640);
  const [activo, setActivo] = useState(null);

  useEffect(() => {
    const el = caja.current;
    if (!el || !("ResizeObserver" in window)) return;
    const obs = new ResizeObserver(([e]) => setAncho(Math.max(280, Math.round(e.contentRect.width))));
    obs.observe(el);
    return () => obs.disconnect();
  }, []);

  const datos = puntos || [];
  const tope = maximo ?? Math.max(0, ...datos.map((p) => Number(p.valor) || 0));
  const marcas = useMemo(() => ticks(tope), [tope]);
  const yMax = marcas[marcas.length - 1] || 1;
  const anchoUtil = ancho - M.izquierda - M.derecha;
  const altoUtil = ALTO - M.arriba - M.abajo;
  const banda = datos.length ? anchoUtil / datos.length : anchoUtil;
  const barra = Math.max(2, Math.min(24, banda - 2));
  const x = (i) => M.izquierda + banda * i + banda / 2;
  const y = (v) => M.arriba + altoUtil - (Math.max(0, Number(v) || 0) / yMax) * altoUtil;
  const iMax = datos.reduce((m, p, i) => (Number(p.valor) > Number(datos[m]?.valor ?? -1) ? i : m), 0);
  const cadaCuanto = Math.max(1, Math.ceil(datos.length / Math.max(2, Math.floor(anchoUtil / 70))));
  const compacto = (v) => (v >= 10000 ? `${Math.round(v / 1000).toLocaleString("es-MX")}K` : v.toLocaleString("es-MX"));

  function alMover(e) {
    const r = caja.current.getBoundingClientRect();
    const i = Math.floor((e.clientX - r.left - M.izquierda) / banda);
    setActivo(i >= 0 && i < datos.length ? i : null);
  }

  if (datos.length === 0) return <div className="grafica-vacia">Sin datos en el periodo.</div>;

  const linea = datos.map((p, i) => `${i ? "L" : "M"}${x(i).toFixed(1)},${y(p.valor).toFixed(1)}`).join(" ");
  const area = `${linea} L${x(datos.length - 1).toFixed(1)},${y(0)} L${x(0).toFixed(1)},${y(0)} Z`;

  return (
    <div className="grafica" ref={caja} onMouseMove={alMover} onMouseLeave={() => setActivo(null)}>
      <svg width={ancho} height={ALTO} role="img" aria-label={etiqueta}>
        {marcas.map((t) => (
          <g key={t}>
            <line x1={M.izquierda} x2={ancho - M.derecha} y1={y(t)} y2={y(t)} className="grafica-rejilla" />
            <text x={M.izquierda - 8} y={y(t) + 4} textAnchor="end" className="grafica-eje">{tipo === "linea" ? `${t}%` : compacto(t)}</text>
          </g>
        ))}
        {datos.map((p, i) => (i % cadaCuanto === 0) && (
          <text key={p.fecha} x={x(i)} y={ALTO - 8} textAnchor="middle" className="grafica-eje">{fechaCorta(p.fecha).slice(0, 5)}</text>
        ))}

        {tipo === "barras" ? datos.map((p, i) => {
          const alto = y(0) - y(p.valor);
          if (alto <= 0) return null;
          const r = Math.min(4, alto, barra / 2);
          const x0 = x(i) - barra / 2;
          const y0 = y(p.valor);
          // esquinas superiores redondeadas (4 px), base recta
          const d = `M${x0},${y(0)} V${y0 + r} Q${x0},${y0} ${x0 + r},${y0} H${x0 + barra - r} Q${x0 + barra},${y0} ${x0 + barra},${y0 + r} V${y(0)} Z`;
          return <path key={p.fecha} d={d} className={`grafica-barra ${activo === i ? "activa" : ""}`} />;
        }) : (
          <>
            <path d={area} className="grafica-area" />
            <path d={linea} className="grafica-linea" />
            {activo !== null && <circle cx={x(activo)} cy={y(datos[activo].valor)} r="5" className="grafica-punto" />}
          </>
        )}
        {activo !== null && tipo === "linea" && (
          <line x1={x(activo)} x2={x(activo)} y1={M.arriba} y2={y(0)} className="grafica-guia" />
        )}
        {Number(datos[iMax]?.valor) > 0 && (
          <text x={x(iMax)} y={y(datos[iMax].valor) - 7} textAnchor="middle" className="grafica-valor">{formato(datos[iMax].valor)}</text>
        )}
      </svg>
      {activo !== null && (
        <div className="grafica-tooltip" style={{ left: Math.min(Math.max(x(activo), 70), ancho - 70), top: Math.max(0, y(datos[activo].valor) - 56) }}>
          <span>{fechaCorta(datos[activo].fecha)}</span>
          <strong>{formato(datos[activo].valor)}</strong>
        </div>
      )}
    </div>
  );
}
