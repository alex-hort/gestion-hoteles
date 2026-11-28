import { useState } from "react";
import DisponiblesConsulta from "./DisponiblesConsulta";
import PorHotelTipoConsulta from "./PorHotelTipoConsulta";
import DisponiblesPorHotelConsulta from "./DisponiblesPorHotelConsulta";
import ReservacionesPorHotelConsulta from "./ReservacionesPorHotelConsulta";

const PESTANAS = [
  { id: "disponibles", titulo: "Habitaciones disponibles", etiqueta: "Historia 4", Componente: DisponiblesConsulta },
  { id: "porHotelTipo", titulo: "Habitaciones por hotel y tipo", etiqueta: "Historia 5", Componente: PorHotelTipoConsulta },
  { id: "conteo", titulo: "Disponibles por hotel", etiqueta: "Opcional", Componente: DisponiblesPorHotelConsulta },
  { id: "reservaciones", titulo: "Reservaciones por hotel", etiqueta: "Nueva", Componente: ReservacionesPorHotelConsulta },
];

/** Consultas con el mismo diseño de Hoteles / Tipos / Habitaciones: título, pestañas, filtros y tarjetas. */
export default function ConsultasPage() {
  const [activa, setActiva] = useState("disponibles");
  const { Componente } = PESTANAS.find((p) => p.id === activa);
  return (
    <div className="pagina">
      <h2>Consultas</h2>
      <div className="pestanas">
        {PESTANAS.map((p) => (
          <button key={p.id} className={activa === p.id ? "activa" : ""} onClick={() => setActiva(p.id)}>
            <small className="pestana-etiqueta">{p.etiqueta}</small>{p.titulo}
          </button>
        ))}
      </div>
      <Componente key={activa} />
    </div>
  );
}
