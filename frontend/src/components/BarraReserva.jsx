import { useState } from "react";
import Calendario, { aISO, deISO, formatoFecha } from "./Calendario";

export const manana = (iso) => { const d = deISO(iso); d.setDate(d.getDate() + 1); return aISO(d); };

function Contador({ etiqueta, nota, valor, min, max, onCambiar }) {
  return (
    <div className="al-contador">
      <div><div>{etiqueta}</div>{nota && <small>{nota}</small>}</div>
      <div className="al-pasos">
        <button type="button" disabled={valor <= min} onClick={() => onCambiar(valor - 1)} aria-label={`Menos ${etiqueta}`}>−</button>
        <span>{valor}</span>
        <button type="button" disabled={valor >= max} onClick={() => onCambiar(valor + 1)} aria-label={`Más ${etiqueta}`}>+</button>
      </div>
    </div>
  );
}

/**
 * Barra de reservación estilo hotel de lujo (fechas con calendario, huéspedes y hotel).
 * Se usa en la portada y en "Ver disponibles". onBuscar recibe { entrada, salida, adultos, ninos, idHotel }.
 */
export default function BarraReserva({ inicial = {}, hoteles = [], textoBoton = "Ver tarifas", cargando = false, onBuscar, flotante = false }) {
  const hoy = aISO(new Date());
  const entradaInicial = inicial.entrada && inicial.entrada >= hoy ? inicial.entrada : hoy;
  const [entrada, setEntrada] = useState(entradaInicial);
  const [salida, setSalida] = useState(inicial.salida && inicial.salida > entradaInicial ? inicial.salida : manana(entradaInicial));
  const [adultos, setAdultos] = useState(Math.min(8, Math.max(1, Number(inicial.adultos) || 2)));
  const [ninos, setNinos] = useState(Math.min(6, Math.max(0, Number(inicial.ninos) || 0)));
  const [idHotel, setIdHotel] = useState(inicial.idHotel || "");
  const [calAbierto, setCalAbierto] = useState(false);
  const [huespAbierto, setHuespAbierto] = useState(false);
  const noches = Math.max(1, Math.round((deISO(salida) - deISO(entrada)) / 86400000));

  function buscar() {
    setCalAbierto(false); setHuespAbierto(false);
    onBuscar({ entrada, salida, adultos, ninos, idHotel });
  }

  return (
    <div className={`aloj barra-reserva ${flotante ? "flotante" : ""}`}>
      <section className="al-barra">
        <div className="al-campo">
          <label>Entrada — Salida</label>
          <button type="button" className="al-select" onClick={() => { setCalAbierto(!calAbierto); setHuespAbierto(false); }}>
            {formatoFecha(entrada)} - {formatoFecha(salida)} <i>⌄</i>
          </button>
          {calAbierto && (
            <Calendario entrada={entrada} salida={salida}
              onAplicar={(e, s) => { setEntrada(e); setSalida(s); setCalAbierto(false); }} />
          )}
        </div>

        <div className="al-campo">
          <label>Huéspedes</label>
          <button type="button" className="al-select" onClick={() => { setHuespAbierto(!huespAbierto); setCalAbierto(false); }}>
            1 Habitación - {adultos} {adultos === 1 ? "Adulto" : "Adultos"}{ninos > 0 ? `, ${ninos} ${ninos === 1 ? "Niño" : "Niños"}` : ""} <i>⌄</i>
          </button>
          {huespAbierto && (
            <div className="al-popover">
              <div className="al-pop-titulo">Habitación 1</div>
              <Contador etiqueta="Adultos" nota="18+ años" valor={adultos} min={1} max={8} onCambiar={setAdultos} />
              <Contador etiqueta="Niños" valor={ninos} min={0} max={6} onCambiar={setNinos} />
              <button type="button" className="al-aplicar-chico" onClick={() => setHuespAbierto(false)}>Listo</button>
            </div>
          )}
        </div>

        <div className="al-campo">
          <label>Hotel</label>
          <select className="al-select" value={idHotel} onChange={(e) => setIdHotel(e.target.value)}>
            <option value="">Todos los hoteles</option>
            {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
          </select>
        </div>

        <button type="button" className="al-buscar" disabled={cargando} onClick={buscar}>{textoBoton}</button>
        <span className="barra-noches">{noches} {noches === 1 ? "noche" : "noches"}</span>
      </section>
    </div>
  );
}
