import { useCallback, useEffect, useMemo, useState } from "react";
import { hotelesApi, recepcionApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaCorta } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import { useNotificar } from "../../components/Notificaciones";

const ORDEN = ["Disponible", "Reservada", "Ocupada", "Limpieza", "Mantenimiento"];
const AYUDA = {
  Disponible: "limpia y lista para asignar",
  Reservada: "asignada en recepción, falta el check-in",
  Ocupada: "huésped hospedado",
  Limpieza: "el huésped salió: preparar",
  Mantenimiento: "fuera de servicio",
};

/**
 * Tablero de habitaciones para recepción y limpieza: estado de cada habitación, quién la ocupa o la tiene asignada
 * y los cambios manuales que permite la máquina de estados (por ejemplo, Limpieza → Disponible cuando queda lista).
 */
export default function TableroHabitacionesPage() {
  const notificar = useNotificar();
  const [hoteles, setHoteles] = useState([]);
  const [idHotel, setIdHotel] = useState("");
  const [filtro, setFiltro] = useState("");
  const [lista, setLista] = useState(null);
  const [error, setError] = useState(null);
  const [procesando, setProcesando] = useState(null);

  const cargar = useCallback(async () => {
    try {
      setLista(await recepcionApi.habitaciones(idHotel || null));
      setError(null);
    } catch (e) {
      setError(extraerError(e).mensaje);
    }
  }, [idHotel]);

  useEffect(() => { hotelesApi.listar().then((h) => setHoteles(h.filter((x) => x.activo))).catch(() => {}); }, []);
  useEffect(() => {
    cargar();
    const t = setInterval(cargar, 30000);
    return () => clearInterval(t);
  }, [cargar]);

  async function cambiar(h, estado) {
    setProcesando(h.id);
    try {
      await recepcionApi.cambiarEstado(h.id, estado);
      notificar("exito", `Habitación ${h.numero}: ${h.estado} → ${estado}.`);
      cargar();
    } catch (e) {
      notificar("error", extraerError(e).mensaje);
    } finally {
      setProcesando(null);
    }
  }

  const conteo = useMemo(() => {
    const c = {};
    (lista || []).forEach((h) => { c[h.estado] = (c[h.estado] || 0) + 1; });
    return c;
  }, [lista]);
  const visibles = (lista || []).filter((h) => !filtro || h.estado === filtro);
  const porHotel = visibles.reduce((m, h) => ({ ...m, [h.hotel]: [...(m[h.hotel] || []), h] }), {});

  return (
    <div className="pagina adm">
      <h2>Estado de habitaciones</h2>
      <p className="adm-subtitulo">Recepción y limpieza · las habitaciones Ocupadas y Reservadas solo cambian con check-in / check-out o desde el registro de llegada</p>

      <div className="barra-filtros">
        <label htmlFor="th-hotel">Sucursal:</label>
        <select id="th-hotel" value={idHotel} onChange={(e) => setIdHotel(e.target.value)}>
          <option value="">Todas</option>
          {hoteles.map((h) => <option key={h.id} value={h.id}>{h.nombre}</option>)}
        </select>
        <div className="th-filtros" role="group" aria-label="Filtrar por estado">
          <button type="button" className={!filtro ? "activo" : ""} onClick={() => setFiltro("")}>Todas ({lista?.length ?? 0})</button>
          {ORDEN.map((e) => (
            <button type="button" key={e} className={filtro === e ? "activo" : ""} onClick={() => setFiltro(e)}>
              <span className={`badge ${e.toLowerCase()}`}>{e}</span> {conteo[e] || 0}
            </button>
          ))}
        </div>
      </div>

      {error && <ErrorCarga mensaje={error} onReintentar={cargar} />}
      {!lista && !error && <Cargando />}

      {Object.entries(porHotel).map(([hotel, cuartos]) => (
        <section key={hotel} className="adm-panel">
          <h3>{hotel} <small>{cuartos.length} habitaciones</small></h3>
          <div className="th-rejilla">
            {cuartos.map((h) => (
              <article key={h.id} className={`th-cuarto th-${h.estado.toLowerCase()}`}>
                <div className="th-cabeza"><strong>{h.numero}</strong><span className={`badge ${h.estado.toLowerCase()}`}>{h.estado}</span></div>
                <p>{h.tipo} · piso {h.piso} · hasta {h.capacidad}</p>
                <p className="texto-tenue">{AYUDA[h.estado]}</p>
                {h.huesped && <p><strong>{h.huesped}</strong>{h.codigoRegistro && <> · {h.codigoRegistro}</>}{h.folio && <> · {h.folio}</>}</p>}
                {h.salidaPrevista && <p>Salida: {fechaCorta(h.salidaPrevista)} {h.salidaVencida && <span className="badge ocupada">Salida vencida</span>}</p>}
                <div className="th-acciones">
                  {h.cambiosPermitidos.map((e) => (
                    <button key={e} type="button" disabled={procesando === h.id} onClick={() => cambiar(h, e)}>
                      {e === "Disponible" && h.estado === "Limpieza" ? "✓ Lista (Disponible)" : `→ ${e}`}
                    </button>
                  ))}
                </div>
              </article>
            ))}
          </div>
        </section>
      ))}
    </div>
  );
}
