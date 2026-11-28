import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { tiposApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { formatoMoneda } from "../../utils/formato";
import useCarga from "../../utils/useCarga";
import { useNotificar } from "../../components/Notificaciones";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import ConfirmarEliminar from "../../components/ConfirmarEliminar";
import Modal from "../../components/Modal";
import { useSesion } from "../../auth/Sesion";

export default function TiposPage() {
  const notificar = useNotificar();
  const { esAdmin } = useSesion();
  const navegar = useNavigate();
  const { datos: tipos, cargando, error, recargar } = useCarga(tiposApi.listar, []);
  const [detalle, setDetalle] = useState(null);
  const [porEliminar, setPorEliminar] = useState(null);
  const [errorEliminar, setErrorEliminar] = useState(null);
  const [eliminando, setEliminando] = useState(false);

  async function eliminar() {
    setEliminando(true);
    setErrorEliminar(null);
    try {
      await tiposApi.eliminar(porEliminar.id);
      notificar("exito", `Tipo «${porEliminar.nombre}» eliminado correctamente.`);
      setPorEliminar(null);
      recargar();
    } catch (e) {
      setErrorEliminar(extraerError(e).mensaje);
    } finally {
      setEliminando(false);
    }
  }

  return (
    <div className="pagina">
      <h2>Tipos de habitación</h2>
      <div className="barra-filtros">
        <span className="espacio" />
        {esAdmin && <button className="add-room-button" style={{ float: "none", margin: 0 }} onClick={() => navegar("/tipos-habitacion/nuevo")}>Agregar tipo</button>}
      </div>

      {cargando && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={recargar} />}

      {!cargando && !error && (
        tipos.length === 0 ? (
          <SinDatos icono="🛏️">Aún no hay tipos de habitación registrados.</SinDatos>
        ) : (
          <div className="pagina-contenido booking-results">
            {tipos.map((t) => (
              <div key={t.id} className="booking-result-item">
                <h3>{t.nombre}</h3>
                <p><strong>Capacidad:</strong> 👤 {t.capacidad} persona(s)</p>
                <p><strong>Precio base:</strong> {formatoMoneda(t.precioBase)} / noche</p>
                <p>{t.descripcion}</p>
                <p><span className="badge info">{t.habitacionesAsociadas} habitación(es) en uso</span></p>
                <div className="acciones-tarjeta">
                  <button className="btn-secundario" onClick={() => setDetalle(t)}>Ver detalle</button>
                  {esAdmin && <>
                    <Link className="edit-link" style={{ margin: 0 }} to={`/tipos-habitacion/${t.id}/editar`}>Editar</Link>
                    <button className="btn-peligro" onClick={() => { setErrorEliminar(null); setPorEliminar(t); }}>Eliminar</button>
                  </>}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      <Modal abierto={!!detalle} titulo={detalle ? `Tipo: ${detalle.nombre}` : ""} onCerrar={() => setDetalle(null)}
        pie={<button onClick={() => setDetalle(null)}>Cerrar</button>}>
        {detalle && (
          <dl>
            <dt>Identificador</dt><dd>{detalle.id}</dd>
            <dt>Nombre</dt><dd>{detalle.nombre}</dd>
            <dt>Capacidad</dt><dd>{detalle.capacidad} persona(s)</dd>
            <dt>Descripción</dt><dd>{detalle.descripcion}</dd>
            <dt>Precio base</dt><dd>{formatoMoneda(detalle.precioBase)}</dd>
            <dt>Habitaciones</dt><dd>{detalle.habitacionesAsociadas}</dd>
          </dl>
        )}
      </Modal>

      <ConfirmarEliminar
        abierto={!!porEliminar}
        titulo="Eliminar tipo de habitación"
        mensaje={porEliminar && `¿Está seguro de eliminar el tipo «${porEliminar.nombre}»? Esta acción no se puede deshacer.`}
        error={errorEliminar}
        cargando={eliminando}
        onConfirmar={eliminar}
        onCancelar={() => { setPorEliminar(null); setErrorEliminar(null); }}
      />
    </div>
  );
}
