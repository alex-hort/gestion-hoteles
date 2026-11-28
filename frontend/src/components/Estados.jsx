export function Cargando({ texto = "Cargando…" }) {
  return <div className="room-detail-loading">{texto}</div>;
}

export function ErrorCarga({ mensaje, onReintentar }) {
  return (
    <div className="alerta-error">
      <span>⚠️ {mensaje}</span>
      {onReintentar && <button onClick={onReintentar}>Reintentar</button>}
    </div>
  );
}

export function SinDatos({ icono = "📭", children }) {
  return (
    <div className="estado-vacio">
      <span className="icono">{icono}</span>
      {children}
    </div>
  );
}
