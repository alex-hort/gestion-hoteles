import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { consultasApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import VistaToggle from "../../components/VistaToggle";
import SqlVisible from "./SqlVisible";

const SQL = `SELECT h.nombre AS hotel,
    COUNT(ha.id_habitacion) AS habitaciones_disponibles
FROM hotel h
INNER JOIN habitacion ha
    ON h.id_hotel = ha.id_hotel
WHERE ha.estado = 'Disponible'
GROUP BY h.id_hotel, h.nombre;`;

export default function DisponiblesPorHotelConsulta() {
  const [filas, setFilas] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);
  const [vista, setVista] = useState("tarjetas");

  async function ejecutar() {
    setCargando(true);
    setError(null);
    try {
      setFilas(await consultasApi.disponiblesPorHotel());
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

  const maximo = filas ? Math.max(1, ...filas.map((f) => f.habitacionesDisponibles)) : 1;
  const total = (filas || []).reduce((s, f) => s + f.habitacionesDisponibles, 0);

  return (
    <>
      <p className="texto-consulta">Cantidad de habitaciones en estado <em>Disponible</em> por hotel (JOIN + WHERE + COUNT + GROUP BY).</p>
      <div className="barra-filtros">
        <button className="btn-consulta" onClick={ejecutar} disabled={cargando}>Ejecutar consulta</button>
        <span className="espacio" />
        <VistaToggle vista={vista} onCambiar={setVista} />
      </div>
      <SqlVisible sql={SQL} />

      {cargando && <Cargando texto="Ejecutando consulta…" />}
      {error && <ErrorCarga mensaje={error} onReintentar={ejecutar} />}

      {!cargando && !error && filas && (
        filas.length === 0 ? (
          <SinDatos icono="🛏️">No existen habitaciones disponibles actualmente.</SinDatos>
        ) : vista === "tarjetas" ? (
          <>
            <div className="barra-filtros"><span className="badge disponible">Total disponibles: {total}</span></div>
            <div className="pagina-contenido booking-results">
              {filas.map((f) => (
                <div key={f.hotel} className="booking-result-item">
                  <h3>{f.hotel}</h3>
                  <div className="cifra-grande">{f.habitacionesDisponibles}</div>
                  <p>{f.habitacionesDisponibles === 1 ? "habitación disponible" : "habitaciones disponibles"}</p>
                  <div className="barra-conteo"><div style={{ width: `${(f.habitacionesDisponibles / maximo) * 100}%` }} /></div>
                  <div className="acciones-tarjeta">
                    <Link className="edit-link" style={{ margin: 0 }} to="/alojamiento">Ver disponibles</Link>
                  </div>
                </div>
              ))}
            </div>
          </>
        ) : (
          <div className="tabla-wrap">
            <table className="tabla-consulta">
              <thead><tr><th>Hotel</th><th style={{ width: "55%" }}>Habitaciones disponibles</th></tr></thead>
              <tbody>
                {filas.map((f) => (
                  <tr key={f.hotel}>
                    <td>{f.hotel}</td>
                    <td>
                      <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                        <div className="barra-conteo"><div style={{ width: `${(f.habitacionesDisponibles / maximo) * 100}%` }} /></div>
                        <strong>{f.habitacionesDisponibles}</strong>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}
    </>
  );
}
