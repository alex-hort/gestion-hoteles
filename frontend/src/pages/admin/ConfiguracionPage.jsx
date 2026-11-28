import { useEffect, useState } from "react";
import { adminApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaHora } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import { useNotificar } from "../../components/Notificaciones";

/**
 * Configuración del sistema (solo administrador): parámetros que cambian en caliente (tolerancias de recepción,
 * retención de pago, k del modelo) y la tabla de transiciones de estado que aplica el servidor.
 */
export default function ConfiguracionPage() {
  const notificar = useNotificar();
  const [lista, setLista] = useState(null);
  const [estados, setEstados] = useState(null);
  const [valores, setValores] = useState({});
  const [error, setError] = useState(null);
  const [procesando, setProcesando] = useState(null);

  async function cargar() {
    try {
      const l = await adminApi.configuracion();
      setLista(l);
      setValores(Object.fromEntries(l.map((p) => [p.clave, String(p.valor)])));
      setError(null);
    } catch (e) {
      setError(extraerError(e).mensaje);
    }
  }
  useEffect(() => {
    cargar();
    adminApi.estados().then(setEstados).catch(() => {});
  }, []);

  async function guardar(p, restablecer = false) {
    setProcesando(p.clave);
    try {
      const r = restablecer ? await adminApi.restablecerParametro(p.clave) : await adminApi.guardarParametro(p.clave, valores[p.clave]);
      notificar("exito", `${r.nombre}: ${r.valor} ${r.unidad}${restablecer ? " (valor por defecto)" : ""}.`);
      cargar();
    } catch (e) {
      notificar("error", extraerError(e).mensaje);
    } finally {
      setProcesando(null);
    }
  }

  const grupos = (lista || []).reduce((m, p) => ({ ...m, [p.grupo]: [...(m[p.grupo] || []), p] }), {});

  return (
    <div className="pagina adm">
      <h2>Configuración del sistema</h2>
      <p className="adm-subtitulo">Los cambios aplican de inmediato, sin reiniciar el servidor</p>
      {error && <ErrorCarga mensaje={error} onReintentar={cargar} />}
      {!lista && !error && <Cargando />}

      {Object.entries(grupos).map(([grupo, params]) => (
        <section key={grupo} className="adm-panel">
          <h3>{grupo}</h3>
          <div className="cfg-lista">
            {params.map((p) => (
              <form key={p.clave} className="cfg-param" onSubmit={(e) => { e.preventDefault(); guardar(p); }}>
                <div className="cfg-texto">
                  <strong>{p.nombre}</strong>
                  <p>{p.descripcion}</p>
                  <small className="texto-tenue">{p.clave} · rango {p.minimo}–{p.maximo} {p.unidad} · por defecto {p.porDefecto}
                    {p.personalizado && p.fechaActualizacion && ` · cambiado ${fechaHora(p.fechaActualizacion)} por ${p.actualizadoPor}`}</small>
                </div>
                <div className="cfg-control">
                  <input type="number" min={p.minimo} max={p.maximo} value={valores[p.clave] ?? ""} aria-label={p.nombre}
                    onChange={(e) => setValores((v) => ({ ...v, [p.clave]: e.target.value }))} />
                  <span>{p.unidad}</span>
                  <button type="submit" disabled={procesando === p.clave || String(p.valor) === valores[p.clave]}>Guardar</button>
                  {p.personalizado && <button type="button" className="btn-secundario" disabled={procesando === p.clave} onClick={() => guardar(p, true)}>Restablecer</button>}
                </div>
              </form>
            ))}
          </div>
        </section>
      ))}

      {estados && (
        <section className="adm-panel">
          <h3>Transiciones de estado permitidas <small>las valida el servidor (MaquinaEstados)</small></h3>
          <div className="cfg-estados">
            {[["Huésped (registro de llegada)", estados.huesped], ["Habitación (incluye las automáticas)", estados.habitacion], ["Habitación: cambios manuales de recepción", estados.habitacionManual]].map(([titulo, mapa]) => (
              <div key={titulo}>
                <h4>{titulo}</h4>
                <table className="tabla-consulta adm-tabla">
                  <thead><tr><th>Desde</th><th>Puede pasar a</th></tr></thead>
                  <tbody>{Object.entries(mapa).map(([de, a]) => <tr key={de}><td>{de}</td><td>{a.length ? a.join(", ") : <span className="texto-tenue">estado final</span>}</td></tr>)}</tbody>
                </table>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
