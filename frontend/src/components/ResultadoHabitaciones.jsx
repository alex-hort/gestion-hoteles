import { formatoMoneda } from "../utils/formato";

/** Tarjetas de habitaciones disponibles (equivale a RoomResult del diseño original). */
export default function ResultadoHabitaciones({ filas }) {
  if (!filas || filas.length === 0) return null;
  return (
    <section className="room-results">
      <div className="room-list">
        {filas.map((f, i) => (
          <div className="room-list-item" key={i}>
            <img className="room-list-item-image" src="/images/parrall.jpg" alt={`Habitación ${f.habitacion}`} />
            <div className="room-details">
              <h3>{f.tipo} · Habitación {f.habitacion}</h3>
              <p><strong>Hotel:</strong> {f.hotel} · Piso {f.piso}</p>
              <p><strong>Capacidad:</strong> {f.capacidad} persona(s)</p>
              <p><strong>Precio base:</strong> {formatoMoneda(f.precioBase)} / noche</p>
            </div>
          </div>
        ))}
      </div>
    </section>
  );
}
