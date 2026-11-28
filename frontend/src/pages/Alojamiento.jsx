import { useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { hotelesApi, reservacionesApi, tiposApi } from "../api/servicios";
import { extraerError } from "../api/cliente";
import { formatoMoneda } from "../utils/formato";
import { aISO, deISO } from "../components/Calendario";
import BarraReserva, { manana } from "../components/BarraReserva";
import { Cargando, ErrorCarga } from "../components/Estados";

const IMAGENES = ["/images/parrall.jpg", "/images/background.jpg", "/images/bg.jpg"];

function Tarjeta({ fila, indice, noches, enlaceReservar }) {
  const [foto, setFoto] = useState(0);
  const fotos = [IMAGENES[indice % IMAGENES.length], IMAGENES[(indice + 1) % IMAGENES.length]];
  return (
    <article className="al-tarjeta">
      <div className="al-foto">
        <img src={fotos[foto]} alt={`Habitación ${fila.numero}`} />
        <div className="al-carrusel">
          <button type="button" onClick={() => setFoto((foto + 1) % 2)} aria-label="Foto anterior">‹</button>
          <span>{foto + 1} / 2</span>
          <button type="button" onClick={() => setFoto((foto + 1) % 2)} aria-label="Foto siguiente">›</button>
        </div>
      </div>
      <div className="al-info">
        <h4>Habitación {fila.numero} <span>→</span></h4>
        <ul>
          <li><b>Hotel</b> {fila.hotel}</li>
          <li><b>Piso</b> {fila.piso}</li>
          <li><b>Capacidad</b> {fila.capacidad} {fila.capacidad === 1 ? "persona" : "personas"}</li>
          <li><b>Precio</b> {formatoMoneda(fila.precioNoche)} por noche</li>
          {noches > 1 && <li><b>{noches} noches</b> {formatoMoneda(fila.total)}</li>}
        </ul>
        <Link className="al-reservar" to={enlaceReservar}>Reservar</Link>
      </div>
    </article>
  );
}

/** Pantalla de alojamiento: barra de búsqueda con calendario + habitaciones disponibles agrupadas por tipo. */
export default function Alojamiento() {
  const [params, setParams] = useSearchParams();
  const hoy = aISO(new Date());
  // La búsqueda llega desde la portada (o un enlace compartido) en la URL
  const [busqueda, setBusqueda] = useState(() => {
    const e = params.get("entrada") >= hoy ? params.get("entrada") : hoy;
    const s = params.get("salida") > e ? params.get("salida") : manana(e);
    return { entrada: e, salida: s, adultos: Number(params.get("adultos")) || 2, ninos: Number(params.get("ninos")) || 0, idHotel: params.get("hotel") || "" };
  });
  const { entrada, salida, adultos, ninos } = busqueda;

  const [hoteles, setHoteles] = useState([]);
  const [tipos, setTipos] = useState([]);
  const [filas, setFilas] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);
  const [pestana, setPestana] = useState("todas");
  const [vista, setVista] = useState("columnas");

  const noches = Math.max(1, Math.round((deISO(salida) - deISO(entrada)) / 86400000));

  async function buscar(b = busqueda) {
    setBusqueda(b);
    setParams({ entrada: b.entrada, salida: b.salida, adultos: b.adultos, ninos: b.ninos, ...(b.idHotel ? { hotel: b.idHotel } : {}) }, { replace: true });
    setCargando(true); setError(null);
    try {
      // disponibilidad real por fechas: excluye habitaciones con reservaciones que se cruzan con la estancia
      setFilas(await reservacionesApi.disponibilidad({ entrada: b.entrada, salida: b.salida, huespedes: b.adultos + b.ninos, idHotel: b.idHotel }));
    } catch (e) {
      setFilas(null); setError(extraerError(e).mensaje);
    } finally { setCargando(false); }
  }

  useEffect(() => {
    hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {});
    tiposApi.listar().then((ts) => {
      setTipos(ts);
      const t = ts.find((x) => String(x.id) === params.get("tipo"));
      if (t) setPestana(t.nombre);
    }).catch(() => {});
    buscar();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const grupos = useMemo(() => {
    const m = new Map();
    (filas || []).forEach((f) => { if (!m.has(f.tipo)) m.set(f.tipo, []); m.get(f.tipo).push(f); });
    return [...m.entries()];
  }, [filas]);

  const descripcion = (nombre) => tipos.find((t) => t.nombre === nombre)?.descripcion;
  const visibles = pestana === "todas" ? grupos : grupos.filter(([t]) => t === pestana);
  let contador = 0;

  return (
    <div className="aloj aloj-pagina">
      <header className="al-encabezado">
        <span>Hotel Paraíso</span>
        <h1>Habitaciones y suites</h1>
        <p>Elija sus fechas y encuentre el espacio ideal para su estancia. Las tarifas mostradas corresponden al total de noches seleccionadas.</p>
      </header>
      <BarraReserva inicial={busqueda} hoteles={hoteles} textoBoton="Ver disponibles" cargando={cargando} onBuscar={buscar} />

      <section className="al-cuerpo">
        {cargando && <Cargando texto="Buscando habitaciones…" />}
        {error && <ErrorCarga mensaje={error} onReintentar={() => buscar()} />}

        {!cargando && !error && filas && (
          <>
            <div className="al-pestanas">
              <div className="al-pestanas-lista">
                <button type="button" className={pestana === "todas" ? "on" : ""} onClick={() => setPestana("todas")}>Ver todas ({filas.length})</button>
                {grupos.map(([t, lista]) => (
                  <button type="button" key={t} className={pestana === t ? "on" : ""} onClick={() => setPestana(t)}>{t} ({lista.length})</button>
                ))}
              </div>
              <div className="al-vistas">
                <button type="button" className={vista === "columnas" ? "on" : ""} onClick={() => setVista("columnas")}>▦<small>Columnas</small></button>
                <button type="button" className={vista === "lista" ? "on" : ""} onClick={() => setVista("lista")}>☰<small>Lista</small></button>
              </div>
            </div>

            {filas.length === 0 ? (
              <p className="al-vacio">No existen habitaciones disponibles para esa búsqueda.</p>
            ) : visibles.map(([tipo, lista]) => (
              <div key={tipo} className="al-grupo">
                <h3>{tipo} ({lista.length})</h3>
                {descripcion(tipo) && <p className="al-desc">{descripcion(tipo)}</p>}
                <div className={`al-rejilla ${vista}`}>
                  {lista.map((f) => (
                    <Tarjeta key={f.idHabitacion} fila={f} indice={contador++} noches={noches}
                      enlaceReservar={`/reservaciones/nueva?habitacion=${f.idHabitacion}&hotel=${f.idHotel}&entrada=${entrada}&salida=${salida}&huespedes=${adultos + ninos}`} />
                  ))}
                </div>
              </div>
            ))}
            <p className="al-nota">Se muestran las habitaciones sin reservaciones en las fechas elegidas (hoteles activos, sin mantenimiento). <Link to="/reservaciones">Ver reservaciones</Link></p>
          </>
        )}
      </section>
    </div>
  );
}
