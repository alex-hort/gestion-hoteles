import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { consultasApi, hotelesApi, tiposApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { formatoMoneda } from "../../utils/formato";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import VistaToggle from "../../components/VistaToggle";
import SqlVisible from "./SqlVisible";
import { useSesion } from "../../auth/Sesion";

const IMAGENES = ["/images/parrall.jpg", "/images/background.jpg", "/images/bg.jpg"];

const SQL = `SELECT
    h.nombre AS hotel,
    ha.numero AS habitacion,
    ha.piso,
    t.nombre AS tipo,
    t.capacidad,
    t.precio_base
FROM habitacion ha
INNER JOIN hotel h
    ON ha.id_hotel = h.id_hotel
INNER JOIN tipo_habitacion t
    ON ha.id_tipo = t.id_tipo
WHERE ha.estado = 'Disponible'
  AND h.activo = TRUE;`;

export default function DisponiblesConsulta() {
  const [hoteles, setHoteles] = useState([]);
  const [tipos, setTipos] = useState([]);
  const [params] = useSearchParams();
  const [filtros, setFiltros] = useState({ idHotel: params.get("hotel") || "", idTipo: "", capacidad: "" });
  const [filas, setFilas] = useState(null);
  const [cargando, setCargando] = useState(false);
  const [error, setError] = useState(null);
  const [vista, setVista] = useState("tarjetas");
  const { esAdmin } = useSesion();

  async function ejecutar(f = filtros) {
    setCargando(true);
    setError(null);
    try {
      setFilas(await consultasApi.disponibles(f));
    } catch (e) {
      setFilas(null);
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
  }

  useEffect(() => {
    hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {});
    tiposApi.listar().then(setTipos).catch(() => {});
    ejecutar();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const cambiar = (campo) => (e) => setFiltros((f) => ({ ...f, [campo]: e.target.value }));

  function limpiar() {
    const vacios = { idHotel: "", idTipo: "", capacidad: "" };
    setFiltros(vacios);
    ejecutar(vacios);
  }

  const porHotel = (filas || []).reduce((m, f) => ({ ...m, [f.hotel]: (m[f.hotel] || 0) + 1 }), {});
  const enlaceReservar = (f) => `/reservaciones/nueva?habitacion=${f.idHabitacion}&huespedes=${filtros.capacidad || 1}`;

  return (
    <>
      <p className="texto-consulta">
        Como <strong>encargado de reservaciones</strong>, consulte qué habitaciones pueden ofrecerse a los huéspedes. Solo se muestran
        habitaciones en estado <em>Disponible</em> de hoteles activos. Desde cada tarjeta puede iniciar la reservación.
      </p>

      <form className="barra-filtros" onSubmit={(e) => { e.preventDefault(); ejecutar(); }}>
        <label>Hotel:</label>
        <select value={filtros.idHotel} onChange={cambiar("idHotel")}>
          <option value="">Todos</option>
          {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
        </select>
        <label>Tipo:</label>
        <select value={filtros.idTipo} onChange={cambiar("idTipo")}>
          <option value="">Todos</option>
          {tipos.map((t) => <option key={t.id} value={t.id}>{t.nombre}</option>)}
        </select>
        <label>Capacidad:</label>
        <input type="number" min="1" style={{ width: 110 }} value={filtros.capacidad} onChange={cambiar("capacidad")} placeholder="Cualquiera" />
        <button type="submit" className="btn-consulta" disabled={cargando}>Ejecutar consulta</button>
        <button type="button" className="btn-secundario btn-consulta" onClick={limpiar}>Limpiar</button>
        <span className="espacio" />
        <VistaToggle vista={vista} onCambiar={setVista} />
      </form>
      <SqlVisible sql={SQL} />

      {cargando && <Cargando texto="Ejecutando consulta…" />}
      {error && <ErrorCarga mensaje={error} onReintentar={() => ejecutar()} />}

      {!cargando && !error && filas && (
        filas.length === 0 ? (
          <SinDatos icono="🛏️">No existen habitaciones disponibles actualmente.</SinDatos>
        ) : (
          <>
            <div className="barra-filtros">
              <span className="badge disponible">Disponibles: {filas.length}</span>
              {Object.entries(porHotel).map(([h, n]) => <span key={h} className="badge info">{h}: {n}</span>)}
            </div>

            {vista === "tarjetas" ? (
              <section className="room-results">
                <div className="room-list">
                  {filas.map((f, i) => (
                    <div className="room-list-item" key={f.idHabitacion ?? i}>
                      <img className="room-list-item-image" src={IMAGENES[i % IMAGENES.length]} alt={`Habitación ${f.habitacion}`} />
                      <div className="room-details">
                        <h3>Habitación {f.habitacion} · {f.tipo}</h3>
                        <p><strong>Hotel:</strong> {f.hotel}</p>
                        <p><strong>Piso:</strong> {f.piso} · <strong>Capacidad:</strong> 👤 {f.capacidad}</p>
                        <p><strong>Precio base:</strong> {formatoMoneda(f.precioBase)} / noche</p>
                        <p><span className="badge disponible">Disponible</span></p>
                      </div>
                      <div className="book-now-div">
                        {f.idHabitacion && <Link className="edit-room-button" to={enlaceReservar(f)}>Reservar</Link>}
                        {esAdmin && f.idHabitacion && <Link className="btn-secundario boton-enlace" to={`/habitaciones/${f.idHabitacion}/editar`}>Ver habitación</Link>}
                      </div>
                    </div>
                  ))}
                </div>
              </section>
            ) : (
              <div className="tabla-wrap">
                <table className="tabla-consulta">
                  <thead>
                    <tr><th>Hotel</th><th>Habitación</th><th className="centro">Piso</th><th>Tipo</th><th className="centro">Capacidad</th><th className="derecha">Precio base</th></tr>
                  </thead>
                  <tbody>
                    {filas.map((f, i) => (
                      <tr key={i}>
                        <td>{f.hotel}</td><td><strong>{f.habitacion}</strong></td><td className="centro">{f.piso}</td>
                        <td>{f.tipo}</td><td className="centro">👤 {f.capacidad}</td><td className="derecha">{formatoMoneda(f.precioBase)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            <div className="pie-tabla">{filas.length} habitación(es) disponible(s)</div>
          </>
        )
      )}
    </>
  );
}
