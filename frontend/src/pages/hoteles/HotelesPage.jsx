import { useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { hotelesApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import useCarga from "../../utils/useCarga";
import { useNotificar } from "../../components/Notificaciones";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import { ActivoBadge } from "../../components/EstadoBadge";
import ConfirmarEliminar from "../../components/ConfirmarEliminar";
import Modal from "../../components/Modal";
import Pagination from "../../components/Pagination";
import { useSesion } from "../../auth/Sesion";

const POR_PAGINA = 6;

export default function HotelesPage() {
  const notificar = useNotificar();
  const { esAdmin } = useSesion();
  const navegar = useNavigate();
  const { datos: hoteles, cargando, error, recargar } = useCarga(hotelesApi.listar, []);
  const [busqueda, setBusqueda] = useState("");
  const [pagina, setPagina] = useState(1);
  const [detalle, setDetalle] = useState(null);
  const [porEliminar, setPorEliminar] = useState(null);
  const [errorEliminar, setErrorEliminar] = useState(null);
  const [eliminando, setEliminando] = useState(false);

  const filtrados = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    if (!q) return hoteles;
    return hoteles.filter((h) => [h.nombre, h.ciudad, h.direccion, h.correo].some((x) => x.toLowerCase().includes(q)));
  }, [hoteles, busqueda]);

  const visibles = filtrados.slice((pagina - 1) * POR_PAGINA, pagina * POR_PAGINA);

  async function cambiarActivo(h, valor) {
    try {
      await hotelesApi.cambiarActivo(h.id, valor);
      notificar("exito", `Hotel «${h.nombre}» ${valor ? "activado" : "marcado como inactivo"} correctamente.`);
      setPorEliminar(null);
      setErrorEliminar(null);
      recargar();
    } catch (e) {
      notificar("error", extraerError(e).mensaje);
    }
  }

  async function eliminar() {
    setEliminando(true);
    setErrorEliminar(null);
    try {
      await hotelesApi.eliminar(porEliminar.id);
      notificar("exito", `Hotel «${porEliminar.nombre}» eliminado correctamente.`);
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
      <h2>Hoteles</h2>

      <div className="barra-filtros">
        <label>Buscar:</label>
        <input type="text" placeholder="Nombre, ciudad, dirección o correo…" value={busqueda}
          onChange={(e) => { setBusqueda(e.target.value); setPagina(1); }} style={{ width: 320 }} />
        <span className="espacio" />
        {esAdmin && <button className="add-room-button" style={{ float: "none", margin: 0 }} onClick={() => navegar("/hoteles/nuevo")}>Agregar hotel</button>}
      </div>

      {cargando && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={recargar} />}

      {!cargando && !error && (
        filtrados.length === 0 ? (
          <SinDatos icono="🏨">{hoteles.length === 0 ? "Aún no hay hoteles registrados." : "Ningún hotel coincide con la búsqueda."}</SinDatos>
        ) : (
          <>
            <div className="pagina-contenido booking-results">
              {visibles.map((h) => (
                <div key={h.id} className={`booking-result-item ${h.activo ? "" : "inactivo-tarjeta"}`}>
                  <h3>{h.nombre}</h3>
                  <p><ActivoBadge activo={h.activo} /></p>
                  <p><strong>Ciudad:</strong> {h.ciudad}</p>
                  <p><strong>Dirección:</strong> {h.direccion}</p>
                  <p><strong>Teléfono:</strong> {h.telefono}</p>
                  <p><strong>Correo:</strong> {h.correo}</p>
                  <p><strong>Habitaciones:</strong> {h.totalHabitaciones}</p>
                  <div className="acciones-tarjeta">
                    <button className="btn-secundario" onClick={() => setDetalle(h)}>Ver detalle</button>
                    {esAdmin && <>
                      <Link className="edit-link" style={{ margin: 0 }} to={`/hoteles/${h.id}/editar`}>Editar</Link>
                      <button className="btn-aviso" onClick={() => cambiarActivo(h, !h.activo)}>{h.activo ? "Desactivar" : "Activar"}</button>
                      <button className="btn-peligro" onClick={() => { setErrorEliminar(null); setPorEliminar(h); }}>Eliminar</button>
                    </>}
                  </div>
                </div>
              ))}
            </div>
            <Pagination porPagina={POR_PAGINA} total={filtrados.length} paginaActual={pagina} cambiarPagina={setPagina} />
          </>
        )
      )}

      <Modal abierto={!!detalle} titulo={detalle ? `Detalle de ${detalle.nombre}` : ""} onCerrar={() => setDetalle(null)}
        pie={<button onClick={() => setDetalle(null)}>Cerrar</button>}>
        {detalle && (
          <dl>
            <dt>Identificador</dt><dd>{detalle.id}</dd>
            <dt>Nombre</dt><dd>{detalle.nombre}</dd>
            <dt>Dirección</dt><dd>{detalle.direccion}</dd>
            <dt>Ciudad</dt><dd>{detalle.ciudad}</dd>
            <dt>Teléfono</dt><dd>{detalle.telefono}</dd>
            <dt>Correo</dt><dd>{detalle.correo}</dd>
            <dt>Estado</dt><dd><ActivoBadge activo={detalle.activo} /></dd>
            <dt>Habitaciones</dt><dd>{detalle.totalHabitaciones}</dd>
          </dl>
        )}
      </Modal>

      <ConfirmarEliminar
        abierto={!!porEliminar}
        titulo="Eliminar hotel"
        mensaje={porEliminar && `¿Está seguro de eliminar el hotel «${porEliminar.nombre}»? Esta acción no se puede deshacer.`}
        error={errorEliminar}
        cargando={eliminando}
        onConfirmar={eliminar}
        onCancelar={() => { setPorEliminar(null); setErrorEliminar(null); }}
        accionAlterna={porEliminar && porEliminar.activo ? { texto: "Marcar como inactivo", onClick: () => cambiarActivo(porEliminar, false) } : null}
      />
    </div>
  );
}
