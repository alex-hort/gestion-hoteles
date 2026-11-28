import { useEffect, useMemo, useRef, useState } from "react";

const ALTO = 220;
const M = { arriba: 24, derecha: 12, abajo: 30, izquierda: 56 };

function ticks(max, n = 4) {
  if (max <= 0) return [0, 1];
  const crudo = max / n;
  const pot = 10 ** Math.floor(Math.log10(crudo));
  const paso = [1, 2, 2.5, 5, 10].map((x) => x * pot).find((x) => x >= crudo);
  const lista = [];
  for (let v = 0; v <= max + paso * 0.001; v += paso) lista.push(Number(v.toFixed(6)));
  if (lista[lista.length - 1] < max) lista.push(lista[lista.length - 1] + paso);
  return lista;
}

const compacto = (v) => (Math.abs(v) >= 1e6 ? `${(v / 1e6).toLocaleString("es-MX", { maximumFractionDigits: 1 })}M`
  : Math.abs(v) >= 10000 ? `${Math.round(v / 1000).toLocaleString("es-MX")}K` : v.toLocaleString("es-MX", { maximumFractionDigits: 2 }));

/**
 * Una sola serie sobre categorías (años, meses, k…): barras o línea. Una serie → sin leyenda (el título la nombra).
 * Barras delgadas con extremo redondeado de 4 px, rejilla tenue, etiqueta solo en el máximo y en `destacar`,
 * tooltip por marca al pasar el cursor o con el teclado.
 * puntos: [{ etiqueta, valor }] · formato: valor → texto (tooltip y etiqueta) · eje: valor → texto (eje Y)
 */
export default function GraficaCategorias({ puntos, tipo = "barras", formato = String, eje, etiqueta, destacar, minimo = 0 }) {
  const caja = useRef(null);
  const [ancho, setAncho] = useState(560);
  const [activo, setActivo] = useState(null);

  useEffect(() => {
    const el = caja.current;
    if (!el || !("ResizeObserver" in window)) return;
    const obs = new ResizeObserver(([e]) => setAncho(Math.max(260, Math.round(e.contentRect.width))));
    obs.observe(el);
    return () => obs.disconnect();
  }, []);

  const datos = puntos || [];
  const tope = Math.max(0, ...datos.map((p) => Number(p.valor) || 0));
  const marcas = useMemo(() => ticks(tope), [tope]);
  const yMax = marcas[marcas.length - 1] || 1;
  const yMin = tipo === "linea" ? Math.min(minimo, ...datos.map((p) => Number(p.valor) || 0)) : 0;
  const anchoUtil = ancho - M.izquierda - M.derecha;
  const altoUtil = ALTO - M.arriba - M.abajo;
  const banda = datos.length ? anchoUtil / datos.length : anchoUtil;
  const barra = Math.max(4, Math.min(36, banda * 0.6));
  const x = (i) => M.izquierda + banda * i + banda / 2;
  const y = (v) => M.arriba + altoUtil - ((Math.max(yMin, Number(v) || 0) - yMin) / (yMax - yMin || 1)) * altoUtil;
  const iMax = datos.reduce((m, p, i) => (Number(p.valor) > Number(datos[m]?.valor ?? -Infinity) ? i : m), 0);
  const cadaCuanto = Math.max(1, Math.ceil(datos.length / Math.max(2, Math.floor(anchoUtil / 46))));
  const fmtEje = eje || compacto;

  if (datos.length === 0) return <div className="grafica-vacia">Sin datos.</div>;
  const linea = datos.map((p, i) => `${i ? "L" : "M"}${x(i).toFixed(1)},${y(p.valor).toFixed(1)}`).join(" ");

  return (
    <div className="grafica" ref={caja} onMouseLeave={() => setActivo(null)}>
      <svg width={ancho} height={ALTO} role="img" aria-label={etiqueta}>
        {marcas.map((t) => (
          <g key={t}>
            <line x1={M.izquierda} x2={ancho - M.derecha} y1={y(t)} y2={y(t)} className="grafica-rejilla" />
            <text x={M.izquierda - 8} y={y(t) + 4} textAnchor="end" className="grafica-eje">{fmtEje(t)}</text>
          </g>
        ))}
        {datos.map((p, i) => (i % cadaCuanto === 0) && (
          <text key={`e${i}`} x={x(i)} y={ALTO - 9} textAnchor="middle" className="grafica-eje">{p.etiqueta}</text>
        ))}
        {tipo === "barras" ? datos.map((p, i) => {
          const alto = y(yMin) - y(p.valor);
          if (alto <= 0) return null;
          const r = Math.min(4, alto, barra / 2);
          const x0 = x(i) - barra / 2;
          const y0 = y(p.valor);
          const d = `M${x0},${y(yMin)} V${y0 + r} Q${x0},${y0} ${x0 + r},${y0} H${x0 + barra - r} Q${x0 + barra},${y0} ${x0 + barra},${y0 + r} V${y(yMin)} Z`;
          return <path key={`b${i}`} d={d} className={`grafica-barra ${activo === i ? "activa" : ""}`} />;
        }) : (
          <>
            <path d={linea} className="grafica-linea" />
            {datos.map((p, i) => <circle key={`p${i}`} cx={x(i)} cy={y(p.valor)} r={activo === i || destacar === i ? 6 : 4} className="grafica-punto" />)}
          </>
        )}
        {/* zonas de captura más grandes que la marca (mouse y teclado) */}
        {datos.map((p, i) => (
          <rect key={`h${i}`} x={x(i) - banda / 2} y={M.arriba} width={banda} height={altoUtil} fill="transparent" tabIndex={0}
            aria-label={`${p.etiqueta}: ${formato(p.valor)}`} onMouseEnter={() => setActivo(i)} onFocus={() => setActivo(i)} onBlur={() => setActivo(null)} />
        ))}
        {[iMax, destacar].filter((v, j, a) => v !== undefined && v !== null && a.indexOf(v) === j).map((i) => Number(datos[i]?.valor) > 0 && (
          <text key={`v${i}`} x={x(i)} y={y(datos[i].valor) - 8} textAnchor="middle" className="grafica-valor">{formato(datos[i].valor)}</text>
        ))}
      </svg>
      {activo !== null && (
        <div className="grafica-tooltip" style={{ left: Math.min(Math.max(x(activo), 70), ancho - 70), top: Math.max(0, y(datos[activo].valor) - 58) }}>
          <span>{datos[activo].etiqueta}</span>
          <strong>{formato(datos[activo].valor)}</strong>
          {datos[activo].detalle && <span>{datos[activo].detalle}</span>}
        </div>
      )}
    </div>
  );
}
