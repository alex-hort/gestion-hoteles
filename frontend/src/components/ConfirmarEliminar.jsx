import Modal from "./Modal";

/**
 * Confirmación previa a eliminar. Si el backend rechaza la eliminación, el motivo se muestra
 * dentro del mismo cuadro y, opcionalmente, una acción alterna (por ejemplo "Marcar como inactivo").
 */
export default function ConfirmarEliminar({ abierto, titulo, mensaje, error, cargando, onConfirmar, onCancelar, accionAlterna }) {
  return (
    <Modal
      abierto={abierto}
      titulo={titulo}
      onCerrar={onCancelar}
      pie={
        <>
          <button className="btn-secundario" onClick={onCancelar} disabled={cargando}>Cancelar</button>
          {error && accionAlterna && (
            <button className="btn-aviso" onClick={accionAlterna.onClick} disabled={cargando}>{accionAlterna.texto}</button>
          )}
          {!error && (
            <button className="btn-peligro" onClick={onConfirmar} disabled={cargando}>
              {cargando ? "Eliminando…" : "Sí, eliminar"}
            </button>
          )}
        </>
      }
    >
      {error ? <div className="modal-aviso-error">{error}</div> : <p>{mensaje}</p>}
    </Modal>
  );
}
