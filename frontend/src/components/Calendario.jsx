import { useState } from "react";

const MESES = ["Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"];
const DIAS = ["D", "L", "M", "M", "J", "V", "S"];

export const aISO = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
export const deISO = (s) => { const [y, m, d] = s.split("-").map(Number); return new Date(y, m - 1, d); };
export const formatoFecha = (s) => { const d = deISO(s); return `${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}/${d.getFullYear()}`; };

function Mes({ anio, mes, entrada, salida, hoy, onElegir }) {
  const primero = new Date(anio, mes, 1).getDay();
  const total = new Date(anio, mes + 1, 0).getDate();
  const celdas = [...Array(primero).fill(null), ...Array.from({ length: total }, (_, i) => i + 1)];
  return (
    <div className="cal-mes">
      <div className="cal-mes-titulo">{MESES[mes]} {anio}</div>
      <div className="cal-rejilla">
        {DIAS.map((d, i) => <span key={i} className="cal-dia-semana">{d}</span>)}
        {celdas.map((n, i) => {
          if (!n) return <span key={i} />;
          const iso = aISO(new Date(anio, mes, n));
          const pasado = iso < aISO(hoy);
          const esEntrada = iso === entrada;
          const esSalida = iso === salida;
          const enRango = entrada && salida && iso > entrada && iso < salida;
          return (
            <button key={i} type="button" disabled={pasado}
              className={`cal-celda ${esEntrada || esSalida ? "extremo" : ""} ${enRango ? "rango" : ""}`}
              onClick={() => onElegir(iso)}>{n}</button>
          );
        })}
      </div>
    </div>
  );
}

/** Calendario de dos meses para elegir un rango (entrada – salida). */
export default function Calendario({ entrada, salida, onAplicar }) {
  const hoy = new Date();
  const [base, setBase] = useState(new Date(hoy.getFullYear(), hoy.getMonth(), 1));
  const [ent, setEnt] = useState(entrada);
  const [sal, setSal] = useState(salida);

  function elegir(iso) {
    if (!ent || (ent && sal)) { setEnt(iso); setSal(""); }
    else if (iso <= ent) { setEnt(iso); }
    else setSal(iso);
  }
  const mover = (n) => setBase(new Date(base.getFullYear(), base.getMonth() + n, 1));
  const sig = new Date(base.getFullYear(), base.getMonth() + 1, 1);
  const hayPrevio = base > new Date(hoy.getFullYear(), hoy.getMonth(), 1);

  return (
    <div className="cal-popover">
      <div className="cal-meses">
        {hayPrevio && <button type="button" className="cal-flecha izq" onClick={() => mover(-1)} aria-label="Mes anterior">‹</button>}
        <Mes anio={base.getFullYear()} mes={base.getMonth()} entrada={ent} salida={sal} hoy={hoy} onElegir={elegir} />
        <Mes anio={sig.getFullYear()} mes={sig.getMonth()} entrada={ent} salida={sal} hoy={hoy} onElegir={elegir} />
        <button type="button" className="cal-flecha der" onClick={() => mover(1)} aria-label="Mes siguiente">›</button>
      </div>
      <div className="cal-pie">
        <span className="cal-rango">{ent ? formatoFecha(ent) : "—"} - {sal ? formatoFecha(sal) : "—"}</span>
        <button type="button" className="cal-aplicar" disabled={!ent || !sal} onClick={() => onAplicar(ent, sal)}>Aplicar</button>
      </div>
    </div>
  );
}
