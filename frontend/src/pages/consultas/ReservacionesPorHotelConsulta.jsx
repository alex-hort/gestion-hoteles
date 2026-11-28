import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { consultasApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { formatoMoneda } from "../../utils/formato";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import VistaToggle from "../../components/VistaToggle";
import SqlVisible from "./SqlVisible";

const SQL = `SELECT h.nombre AS hotel,
    COUNT(r.id_reservacion) AS reservaciones,
    SUM(r.noches) AS noches,
    SUM(r.total) AS ingresos
FROM reservacion r
INNER JOIN habitacion ha
    ON r.id_habitacion = ha.id_habitacion
INNER JOIN hotel h
    ON ha.id_hotel = h.id_hotel
WHERE r.estado IN ('Confirmada', 'Hospedada', 'Finalizada')
GROUP BY h.id_hotel, h.nombre
ORDER BY h.nombre;`;

/** Consulta nueva: reservaciones vigentes (confirmadas y finalizadas) por hotel, con noches e ingresos. */
export default function ReservacionesPorHotelConsulta() {
  const [filas, setFilas] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);
  const [vista, setVista] = useState("tarjetas");

  async function ejecutar() {
    setCargando(true);
    setError(null);
    try {
      setFilas(await consultasApi.reservacionesPorHotel());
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

  const totales = (filas || []).reduce((t, f) => ({
    reservaciones: t.reservaciones + f.reservaciones, noches: t.noches + f.noches, ingresos: t.ingresos + Number(f.ingresos),
  }), { reservaciones: 0, noches: 0, ingresos: 0 });
  const maximo = filas ? Math.max(1, ...filas.map((f) => Number(f.ingresos))) : 1;

  return (
    <>
      <p className="texto-consulta">
        Como <strong>administrador</strong>, vea cuántas reservaciones vigentes tiene cada hotel, cuántas noches se han vendido y el ingreso estimado
        (confirmadas, hospedadas y finalizadas; con impuestos). JOIN de RESERVACION, HABITACION y HOTEL con COUNT, SUM y GROUP BY.
      </p>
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
          <SinDatos icono="📅">Aún no hay reservaciones vigentes. <Link to="/reservaciones/nueva">Registrar una</Link></SinDatos>
        ) : (
          <>
            <div className="barra-filtros">
              <span className="badge info">Reservaciones: {totales.reservaciones}</span>
              <span className="badge disponible">Noches vendidas: {totales.noches}</span>
              <span className="badge mantenimiento">Ingreso estimado: {formatoMoneda(totales.ingresos)}</span>
            </div>
            {vista === "tarjetas" ? (
              <div className="pagina-contenido booking-results">
                {filas.map((f) => (
                  <div key={f.hotel} className="booking-result-item">
                    <h3>{f.hotel}</h3>
                    <p><strong>Reservaciones:</strong> {f.reservaciones}</p>
                    <p><strong>Noches vendidas:</strong> {f.noches}</p>
                    <p><strong>Ingreso estimado:</strong> {formatoMoneda(f.ingresos)}</p>
                    <div className="barra-conteo"><div style={{ width: `${(Number(f.ingresos) / maximo) * 100}%` }} /></div>
                    <div className="acciones-tarjeta">
                      <Link className="edit-link" style={{ margin: 0 }} to="/reservaciones">Ver reservaciones</Link>
                    </div>
                  </div>
                ))}
              </div>
            ) : (
              <div className="tabla-wrap">
                <table className="tabla-consulta">
                  <thead><tr><th>Hotel</th><th className="centro">Reservaciones</th><th className="centro">Noches</th><th className="derecha">Ingresos</th></tr></thead>
                  <tbody>
                    {filas.map((f) => (
                      <tr key={f.hotel}>
                        <td>{f.hotel}</td><td className="centro">{f.reservaciones}</td><td className="centro">{f.noches}</td>
                        <td className="derecha">{formatoMoneda(f.ingresos)}</td>
                      </tr>
                    ))}
                    <tr className="fila-total">
                      <td>Total</td><td className="centro">{totales.reservaciones}</td><td className="centro">{totales.noches}</td>
                      <td className="derecha">{formatoMoneda(totales.ingresos)}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            )}
          </>
        )
      )}
    </>
  );
}
