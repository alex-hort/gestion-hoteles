import { useState } from "react";
import { Link } from "react-router-dom";
import Modal from "./Modal";
import { ActivoBadge } from "./EstadoBadge";
import { useSesion } from "../auth/Sesion";

const IMAGENES = ["/images/parrall.jpg", "/images/background.jpg", "/images/bg.jpg"];

/**
 * Hoteles disponibles (activos) en forma de carrusel: la tarjeta central se muestra ampliada
 * con su información y las laterales solo con foto y nombre. Los datos vienen del backend.
 */
export default function HotelesDisponibles({ hoteles, habitaciones }) {
  const [seleccion, setSeleccion] = useState(0);
  const [detalle, setDetalle] = useState(null);
  const { esAdmin } = useSesion();

  if (!hoteles || hoteles.length === 0) {
    return (
      <section className="hoteles-disponibles">
        <div className="hd-encabezado"><span className="lux-etiqueta">Destinos</span><h2 className="hd-titulo">Nuestros hoteles</h2></div>
        <p className="estado-vacio">No hay hoteles disponibles actualmente.</p>
      </section>
    );
  }

  const n = hoteles.length;
  const actual = Math.min(seleccion, n - 1);
  // ventana de hasta 5 tarjetas alrededor de la seleccionada
  const inicio = Math.max(0, Math.min(actual - 2, n - 5));
  const visibles = hoteles.slice(inicio, inicio + 5);

  const disponiblesDe = (id) => habitaciones.filter((h) => h.idHotel === id && h.estado === "Disponible").length;
  const imagen = (indice) => IMAGENES[indice % IMAGENES.length];

  return (
    <section className="hoteles-disponibles">
      <div className="hd-encabezado"><span className="lux-etiqueta">Destinos</span><h2 className="hd-titulo">Nuestros hoteles</h2></div>

      <div className="hd-carrusel">
        {n > 1 && (
          <button className="hd-flecha izq" aria-label="Hotel anterior" onClick={() => setSeleccion((actual - 1 + n) % n)}>‹</button>
        )}

        <div className="hd-fila">
          {visibles.map((h, i) => {
            const indice = inicio + i;
            const activa = indice === actual;
            const libres = disponiblesDe(h.id);
            return (
              <article
                key={h.id}
                className={`hd-tarjeta ${activa ? "activa" : ""}`}
                onClick={() => !activa && setSeleccion(indice)}
                role={activa ? undefined : "button"}
                tabIndex={activa ? undefined : 0}
                onKeyDown={(e) => { if (!activa && (e.key === "Enter" || e.key === " ")) setSeleccion(indice); }}
              >
                <img src={imagen(indice)} alt={h.nombre} />
                {activa ? (
                  <div className="hd-cuerpo">
                    <h3>{h.nombre}</h3>
                    <hr />
                    <p className="hd-texto">
                      Ubicado en {h.direccion}, {h.ciudad}. Cuenta con {h.totalHabitaciones} {h.totalHabitaciones === 1 ? "habitación registrada" : "habitaciones registradas"},
                      de las cuales {libres} {libres === 1 ? "está disponible" : "están disponibles"} actualmente. Teléfono {h.telefono}.
                    </p>
                    <div className="hd-botones">
                      <Link to={`/alojamiento?hotel=${h.id}`} className="hd-boton lleno">Ver disponibles</Link>
                      <button className="hd-boton vacio" onClick={() => setDetalle({ ...h, libres })}>Detalles</button>
                    </div>
                  </div>
                ) : (
                  <div className="hd-pie">
                    <h3>{h.nombre}</h3>
                  </div>
                )}
              </article>
            );
          })}
        </div>

        {n > 1 && (
          <button className="hd-flecha der" aria-label="Hotel siguiente" onClick={() => setSeleccion((actual + 1) % n)}>›</button>
        )}
      </div>

      <Modal abierto={!!detalle} titulo={detalle ? detalle.nombre : ""} onCerrar={() => setDetalle(null)}
        pie={
          <>
            {esAdmin && <Link to={`/hoteles/${detalle?.id}/editar`} className="edit-link" style={{ margin: 0 }}>Editar hotel</Link>}
            <button onClick={() => setDetalle(null)}>Cerrar</button>
          </>
        }>
        {detalle && (
          <dl>
            <dt>Dirección</dt><dd>{detalle.direccion}</dd>
            <dt>Ciudad</dt><dd>{detalle.ciudad}</dd>
            <dt>Teléfono</dt><dd>{detalle.telefono}</dd>
            <dt>Correo</dt><dd>{detalle.correo}</dd>
            <dt>Estado</dt><dd><ActivoBadge activo={detalle.activo} /></dd>
            <dt>Habitaciones</dt><dd>{detalle.totalHabitaciones} ({detalle.libres} disponibles)</dd>
          </dl>
        )}
      </Modal>
    </section>
  );
}
