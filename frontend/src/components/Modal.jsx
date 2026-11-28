/** Ventana emergente sencilla con el estilo del sistema. */
export default function Modal({ abierto, titulo, onCerrar, children, pie, ancho = false }) {
  if (!abierto) return null;
  return (
    <div className="modal-fondo" onClick={onCerrar}>
      <div className={`modal-caja${ancho ? " modal-ancha" : ""}`} onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
        <h3>{titulo}</h3>
        <div>{children}</div>
        {pie && <div className="modal-pie">{pie}</div>}
      </div>
    </div>
  );
}
