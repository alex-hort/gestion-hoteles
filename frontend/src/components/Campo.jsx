/** Etiqueta + control + mensaje de validación (usa las clases form-group del diseño original). */
export default function Campo({ etiqueta, error, ayuda, children, requerido = true }) {
  return (
    <div className="form-group">
      <label>{etiqueta}{requerido && " *"}</label>
      {children}
      {error && <div className="campo-error">{error}</div>}
      {!error && ayuda && <div className="campo-ayuda">{ayuda}</div>}
    </div>
  );
}
