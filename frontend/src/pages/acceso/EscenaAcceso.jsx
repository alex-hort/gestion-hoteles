import { Link } from "react-router-dom";

/**
 * Escenario de las pantallas de cuenta (estilo hotel de lujo): fotografía oscurecida a todo lo ancho,
 * titular editorial a la izquierda y una tarjeta blanca centrada con botón para cerrar.
 */
export default function EscenaAcceso({ titular = ["Su estancia", "comienza", "aquí"], ancho, children }) {
  return (
    <section className="acceso-escena">
      <div className="acceso-titular" aria-hidden="true">
        {titular.map((t, i) => <span key={i} className={i === titular.length - 1 ? "cursiva" : ""}>{t}</span>)}
      </div>
      <div className="acceso-marca-agua" aria-hidden="true">PARAÍSO</div>
      <div className="acceso-tarjeta" style={ancho ? { width: ancho } : undefined} role="dialog" aria-modal="false">
        <Link to="/" className="acceso-cerrar" aria-label="Cerrar y volver al inicio">×</Link>
        {children}
      </div>
      <ul className="acceso-pie" aria-hidden="true">
        <li><span>◇</span>Acapulco</li>
        <li><span>◇</span>Ciudad de México</li>
        <li><span>◇</span>Monterrey</li>
        <li><span>◇</span>Reservaciones 24/7</li>
      </ul>
    </section>
  );
}

/** Campo con etiqueta flotante y línea inferior (como el formulario de la imagen de referencia). */
export function CampoLujo({ etiqueta, error, ayuda, requerido = true, children, accion }) {
  return (
    <div className={`lujo-campo ${error ? "con-error" : ""}`}>
      <label>
        <span className="lujo-etiqueta">{etiqueta}{requerido ? "*" : ""}</span>
        {children}
        {accion}
      </label>
      {error ? <div className="lujo-error">{error}</div> : ayuda ? <div className="lujo-ayuda">{ayuda}</div> : null}
    </div>
  );
}
