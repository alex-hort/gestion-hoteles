/** Cambia entre ver los resultados como tarjetas (diseño del sistema) o como tabla (útil para el reporte). */
export default function VistaToggle({ vista, onCambiar }) {
  return (
    <div className="vista-toggle" role="group" aria-label="Tipo de vista">
      <button type="button" className={vista === "tarjetas" ? "on" : ""} onClick={() => onCambiar("tarjetas")}>▦ Tarjetas</button>
      <button type="button" className={vista === "tabla" ? "on" : ""} onClick={() => onCambiar("tabla")}>☰ Tabla</button>
    </div>
  );
}
