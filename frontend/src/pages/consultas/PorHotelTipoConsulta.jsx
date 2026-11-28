import { useEffect, useMemo, useState } from "react";
import { consultasApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { ESTADOS, formatoMoneda } from "../../utils/formato";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import EstadoBadge from "../../components/EstadoBadge";
import VistaToggle from "../../components/VistaToggle";
import SqlVisible from "./SqlVisible";

const IMAGENES = ["/images/parrall.jpg", "/images/background.jpg", "/images/bg.jpg"];

const SQL = `SELECT
    h.nombre AS hotel,
    ha.numero AS habitacion,
    ha.piso,
    ha.estado,
    t.nombre AS tipo,
    t.capacidad,
    t.precio_base
FROM habitacion ha
INNER JOIN hotel h
    ON ha.id_hotel = h.id_hotel
INNER JOIN tipo_habitacion t
    ON ha.id_tipo = t.id_tipo
ORDER BY h.nombre, ha.numero;`;

export default function PorHotelTipoConsulta() {
  const [filas, setFilas] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);
  const [vista, setVista] = useState("tarjetas");
  const [hotel, setHotel] = useState("");
  const [tipo, setTipo] = useState("");
  const [estado, setEstado] = useState("");

  async function ejecutar() {
    setCargando(true);
    setError(null);
    try {
      setFilas(await consultasApi.porHotelYTipo());
    } catch (e) {
      setFilas(null);
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
  }

  useEffect(() => {
    ejecutar();
  }, []);

  const hoteles = useMemo(() => [...new Set((filas || []).map((f) => f.hotel))], [filas]);
  const tipos = useMemo(() => [...new Set((filas || []).map((f) => f.tipo))].sort(), [filas]);
  const visibles = (filas || []).filter((f) => (!hotel || f.hotel === hotel) && (!tipo || f.tipo === tipo) && (!estado || f.estado === estado));
  const conteo = visibles.reduce((c, f) => ({ ...c, [f.estado]: (c[f.estado] || 0) + 1 }), {});
  const grupos = visibles.reduce((m, f) => { (m[f.hotel] = m[f.hotel] || []).push(f); return m; }, {});
  let indice = 0;

  return (
    <>
      <p className="texto-consulta">
        Como <strong>gerente de la cadena</strong>, consulte las habitaciones de cada hotel junto con su tipo y capacidad para conocer
        cómo está distribuida la oferta. Relación: HOTEL 1:N HABITACION N:1 TIPO_HABITACION.
      </p>

      <div className="barra-filtros">
        <label>Hotel:</label>
        <select value={hotel} onChange={(e) => setHotel(e.target.value)}>
          <option value="">Todos</option>
          {hoteles.map((h) => <option key={h} value={h}>{h}</option>)}
        </select>
        <label>Tipo:</label>
        <select value={tipo} onChange={(e) => setTipo(e.target.value)}>
          <option value="">Todos</option>
          {tipos.map((t) => <option key={t} value={t}>{t}</option>)}
        </select>
        <label>Estado:</label>
        <select value={estado} onChange={(e) => setEstado(e.target.value)}>
          <option value="">Todos</option>
          {ESTADOS.map((s) => <option key={s} value={s}>{s}</option>)}
        </select>
        <button className="btn-consulta" onClick={ejecutar} disabled={cargando}>Ejecutar consulta</button>
        <span className="espacio" />
        <VistaToggle vista={vista} onCambiar={setVista} />
      </div>
      <SqlVisible sql={SQL} />

      {cargando && <Cargando texto="Ejecutando consulta…" />}
      {error && <ErrorCarga mensaje={error} onReintentar={ejecutar} />}

      {!cargando && !error && filas && (
        visibles.length === 0 ? (
          <SinDatos icono="🛏️">{filas.length === 0 ? "No existen habitaciones registradas." : "Ninguna habitación coincide con los filtros."}</SinDatos>
        ) : (
          <>
            <div className="barra-filtros">
              <span className="badge disponible">Disponibles: {conteo.Disponible || 0}</span>
              <span className="badge ocupada">Ocupadas: {conteo.Ocupada || 0}</span>
              <span className="badge mantenimiento">En mantenimiento: {conteo.Mantenimiento || 0}</span>
            </div>

            {vista === "tarjetas" ? (
              Object.entries(grupos).map(([nombreHotel, lista]) => (
                <section className="room-results" key={nombreHotel}>
                  <h3 className="grupo-titulo">{nombreHotel} <span>({lista.length})</span></h3>
                  <div className="room-list">
                    {lista.map((f) => {
                      const i = indice++;
                      return (
                        <div className="room-list-item" key={`${f.hotel}-${f.habitacion}`}>
                          <img className="room-list-item-image" src={IMAGENES[i % IMAGENES.length]} alt={`Habitación ${f.habitacion}`} />
                          <div className="room-details">
                            <h3>Habitación {f.habitacion} · {f.tipo}</h3>
                            <p><strong>Hotel:</strong> {f.hotel}</p>
                            <p><strong>Piso:</strong> {f.piso} · <strong>Capacidad:</strong> 👤 {f.capacidad}</p>
                            <p><strong>Precio base:</strong> {formatoMoneda(f.precioBase)} / noche</p>
                            <p><EstadoBadge estado={f.estado} /></p>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </section>
              ))
            ) : (
              <div className="tabla-wrap">
                <table className="tabla-consulta">
                  <thead>
                    <tr><th>Hotel</th><th>Habitación</th><th className="centro">Piso</th><th>Estado</th><th>Tipo</th><th className="centro">Capacidad</th><th className="derecha">Precio base</th></tr>
                  </thead>
                  <tbody>
                    {visibles.map((f, i) => (
                      <tr key={i}>
                        <td>{f.hotel}</td><td><strong>{f.habitacion}</strong></td><td className="centro">{f.piso}</td>
                        <td><EstadoBadge estado={f.estado} /></td><td>{f.tipo}</td>
                        <td className="centro">👤 {f.capacidad}</td><td className="derecha">{formatoMoneda(f.precioBase)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            <div className="pie-tabla">{visibles.length} de {filas.length} habitación(es)</div>
          </>
        )
      )}
    </>
  );
}
