import { useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { habitacionesApi, hotelesApi, tiposApi, urlImagen } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { ESTADOS, formatoMoneda } from "../../utils/formato";
import useCarga from "../../utils/useCarga";
import { useNotificar } from "../../components/Notificaciones";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import EstadoBadge from "../../components/EstadoBadge";
import ConfirmarEliminar from "../../components/ConfirmarEliminar";
import Modal from "../../components/Modal";
import Pagination from "../../components/Pagination";
import { useSesion } from "../../auth/Sesion";

const POR_PAGINA = 8;

export default function HabitacionesPage() {
  const notificar = useNotificar();
  const { esAdmin } = useSesion();
  const navegar = useNavigate();
  const { datos, cargando, error, recargar } = useCarga(async () => {
    const [habitaciones, hoteles, tipos] = await Promise.all([habitacionesApi.listar(), hotelesApi.listar(), tiposApi.listar()]);
    return { habitaciones, hoteles, tipos };
  }, { habitaciones: [], hoteles: [], tipos: [] });
  const { habitaciones, hoteles, tipos } = datos;

  const [filtroHotel, setFiltroHotel] = useState("");
  const [filtroEstado, setFiltroEstado] = useState("");
  const [filtroTipo, setFiltroTipo] = useState("");
  const [pagina, setPagina] = useState(1);
  const [detalle, setDetalle] = useState(null);
  const [porEliminar, setPorEliminar] = useState(null);
  const [errorEliminar, setErrorEliminar] = useState(null);
  const [eliminando, setEliminando] = useState(false);

  const filtradas = useMemo(
    () => habitaciones.filter((h) => (!filtroHotel || String(h.idHotel) === filtroHotel) && (!filtroEstado || h.estado === filtroEstado)
      && (!filtroTipo || String(h.idTipo) === filtroTipo)),
    [habitaciones, filtroHotel, filtroEstado, filtroTipo]
  );
  const visibles = filtradas.slice((pagina - 1) * POR_PAGINA, pagina * POR_PAGINA);

  const conteo = useMemo(() => {
    const c = { Disponible: 0, Ocupada: 0, Mantenimiento: 0 };
    habitaciones.forEach((h) => { c[h.estado] = (c[h.estado] || 0) + 1; });
    return c;
  }, [habitaciones]);

  async function eliminar() {
    setEliminando(true);
    setErrorEliminar(null);
    try {
      await habitacionesApi.eliminar(porEliminar.id);
      notificar("exito", `Habitación ${porEliminar.numero} de «${porEliminar.hotel}» eliminada correctamente.`);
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
      <h2>Habitaciones</h2>

      <div className="barra-filtros">
        <span className="badge disponible">Disponibles: {conteo.Disponible}</span>
        <span className="badge ocupada">Ocupadas: {conteo.Ocupada}</span>
        <span className="badge mantenimiento">En mantenimiento: {conteo.Mantenimiento}</span>
      </div>

      <div className="barra-filtros">
        <label>Hotel:</label>
        <select value={filtroHotel} onChange={(e) => { setFiltroHotel(e.target.value); setPagina(1); }}>
          <option value="">Todos</option>
          {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
        </select>
        <label>Categoría:</label>
        <select value={filtroTipo} onChange={(e) => { setFiltroTipo(e.target.value); setPagina(1); }}>
          <option value="">Todas</option>
          {tipos.map((t) => <option key={t.id} value={t.id}>{t.nombre}</option>)}
        </select>
        <label>Estado:</label>
        <select value={filtroEstado} onChange={(e) => { setFiltroEstado(e.target.value); setPagina(1); }}>
          <option value="">Todos</option>
          {ESTADOS.map((s) => <option key={s} value={s}>{s}</option>)}
        </select>
        <span className="espacio" />
        {esAdmin && <button className="add-room-button" style={{ float: "none", margin: 0 }} onClick={() => navegar("/habitaciones/nueva")}>Agregar habitación</button>}
      </div>

      {cargando && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={recargar} />}

      {!cargando && !error && (
        filtradas.length === 0 ? (
          <SinDatos icono="🚪">{habitaciones.length === 0 ? "Aún no hay habitaciones registradas." : "Ninguna habitación coincide con los filtros."}</SinDatos>
        ) : (
          <>
            <section className="room-results">
              <div className="room-list">
                {visibles.map((h) => (
                  <div className="room-list-item" key={h.id}>
                    <img className="room-list-item-image" src={urlImagen(h.imagenUrl) || "/images/parrall.jpg"} alt={`Habitación ${h.numero}`} />
                    <div className="room-details">
                      <h3>Habitación {h.numero} · {h.tipo}</h3>
                      <p><strong>Hotel:</strong> {h.hotel} {!h.hotelActivo && <span className="badge inactivo">inactivo</span>}</p>
                      <p><strong>Piso:</strong> {h.piso} · <strong>Capacidad:</strong> 👤 {h.capacidad}</p>
                      <p><strong>Tarifa:</strong> {formatoMoneda(h.precioBase)} / noche {h.precioPersonalizado != null && <span className="badge-origen">propia</span>}</p>
                      <p className="texto-tenue hab-desc">{h.descripcion}</p>
                      <p><EstadoBadge estado={h.estado} /></p>
                    </div>
                    <div className="book-now-div">
                      <button className="btn-secundario" onClick={() => setDetalle(h)}>Ver detalle</button>
                      {esAdmin && <>
                        <Link className="edit-room-button" style={{ textDecoration: "none" }} to={`/habitaciones/${h.id}/editar`}>Editar</Link>
                        <button className="btn-peligro" onClick={() => { setErrorEliminar(null); setPorEliminar(h); }}>Eliminar</button>
                      </>}
                    </div>
                  </div>
                ))}
              </div>
            </section>
            <Pagination porPagina={POR_PAGINA} total={filtradas.length} paginaActual={pagina} cambiarPagina={setPagina} />
          </>
        )
      )}

      <Modal abierto={!!detalle} titulo={detalle ? `Habitación ${detalle.numero} · ${detalle.hotel}` : ""} onCerrar={() => setDetalle(null)}
        pie={<button onClick={() => setDetalle(null)}>Cerrar</button>}>
        {detalle && (
          <dl>
            <dt>Identificador</dt><dd>{detalle.id}</dd>
            <dt>Hotel</dt><dd>{detalle.hotel}</dd>
            <dt>Número</dt><dd>{detalle.numero}</dd>
            <dt>Piso</dt><dd>{detalle.piso}</dd>
            <dt>Tipo</dt><dd>{detalle.tipo}</dd>
            <dt>Capacidad</dt><dd>{detalle.capacidad} persona(s)</dd>
            <dt>Tarifa por noche</dt><dd>{formatoMoneda(detalle.precioBase)} {detalle.precioPersonalizado != null && <small className="texto-tenue">(tipo: {formatoMoneda(detalle.precioTipo)})</small>}</dd>
            <dt>Descripción</dt><dd>{detalle.descripcion}</dd>
            <dt>Fotografía</dt><dd>{detalle.imagenUrl ? <img className="hab-foto-detalle" src={urlImagen(detalle.imagenUrl)} alt="" /> : "Genérica"}</dd>
            <dt>Estado</dt><dd><EstadoBadge estado={detalle.estado} /></dd>
          </dl>
        )}
      </Modal>

      <ConfirmarEliminar
        abierto={!!porEliminar}
        titulo="Eliminar habitación"
        mensaje={porEliminar && `¿Está seguro de eliminar la habitación ${porEliminar.numero} del hotel «${porEliminar.hotel}»?`}
        error={errorEliminar}
        cargando={eliminando}
        onConfirmar={eliminar}
        onCancelar={() => { setPorEliminar(null); setErrorEliminar(null); }}
      />
    </div>
  );
}
