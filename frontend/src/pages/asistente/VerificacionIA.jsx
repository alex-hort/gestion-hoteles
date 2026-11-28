import { useEffect, useState } from "react";
import { iaApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { Cargando, ErrorCarga } from "../../components/Estados";
import SqlVisible from "../consultas/SqlVisible";
import Herramientas from "./Herramientas";
import useProveedores from "./useProveedores";
import { nombreProveedor } from "../../utils/formato";

function Tabla({ tabla }) {
  if (tabla.filas.length === 0) return <p className="ia-vacio">La base de datos no devuelve filas (0 registros).</p>;
  return (
    <div className="tabla-wrap">
      <table className="ia-tabla">
        <thead><tr>{tabla.columnas.map((c) => <th key={c}>{c}</th>)}</tr></thead>
        <tbody>{tabla.filas.map((f, i) => <tr key={i}>{f.map((v, j) => <td key={j}>{v}</td>)}</tr>)}</tbody>
      </table>
      <div className="pie-tabla" style={{ margin: "6px 0 0 0" }}>{tabla.filas.length} registro(s)</div>
    </div>
  );
}

export default function VerificacionIA() {
  const { info, proveedor, setProveedor } = useProveedores();
  const [casos, setCasos] = useState(null);
  const [error, setError] = useState(null);
  const [resultados, setResultados] = useState({});
  const [ejecutando, setEjecutando] = useState(null);

  useEffect(() => {
    iaApi.casos().then(setCasos).catch((e) => setError(extraerError(e).mensaje));
  }, []);

  async function probar(id) {
    setEjecutando(id);
    setResultados((r) => ({ ...r, [id]: { cargando: true } }));
    try {
      const v = await iaApi.verificar(id, proveedor);
      setResultados((r) => ({ ...r, [id]: { datos: v } }));
    } catch (e) {
      setResultados((r) => ({ ...r, [id]: { error: extraerError(e).mensaje } }));
    } finally { setEjecutando(null); }
  }

  async function probarTodos() {
    for (const c of casos) await probar(c.id);
  }

  if (error) return <ErrorCarga mensaje={error} />;
  if (!casos) return <Cargando />;

  const evaluados = Object.values(resultados).filter((r) => r.datos);
  const correctos = evaluados.filter((r) => r.datos.comparacion.coincide).length;

  return (
    <>
      <p className="texto-consulta">
        Cada caso hace la <strong>misma consulta de dos formas</strong>: con SQL en la base de datos (resultado esperado) y preguntándole a la IA.
        Después se comprueba que la respuesta de la IA contenga todos los registros esperados. La comparación automática es aproximada: revise también la respuesta a simple vista.
      </p>
      <div className="ia-fila ia-barra">
        <label>Modelo:</label>
        <select value={proveedor} onChange={(e) => setProveedor(e.target.value)}>
          {info.disponibles.map((p) => <option key={p} value={p}>{nombreProveedor(p)}</option>)}
        </select>
        <button onClick={probarTodos} disabled={ejecutando !== null}>Ejecutar todos los casos</button>
        {evaluados.length > 0 && <span className="ia-resumen">Coinciden: <strong>{correctos}</strong> de {evaluados.length} evaluados</span>}
      </div>

      {casos.map((c) => {
        const r = resultados[c.id];
        const v = r?.datos;
        return (
          <article key={c.id} className="ia-caso">
            <div className="ia-caso-cabecera">
              <div>
                <div className="ia-caso-titulo">{c.id}. {c.pregunta}</div>
                <div className="ia-meta">{c.origen}</div>
              </div>
              <div className="ia-caso-acciones">
                {v && <span className={`ia-insignia ${v.comparacion.coincide ? "ok" : "mal"}`}>{v.comparacion.coincide ? "✓ Coincide" : "✗ Revisar"}</span>}
                <button onClick={() => probar(c.id)} disabled={ejecutando !== null}>{r?.cargando ? "Consultando…" : v ? "Repetir" : "Probar con IA"}</button>
              </div>
            </div>

            {r?.error && <ErrorCarga mensaje={r.error} />}

            <div className="ia-columnas">
              <div>
                <h4>Resultado en la base de datos</h4>
                <Tabla tabla={c.esperado} />
                <SqlVisible sql={c.sql} />
              </div>
              <div>
                <h4>Respuesta de la IA</h4>
                {r?.cargando && <p className="ia-vacio">Esperando al modelo…</p>}
                {!r && <p className="ia-vacio">Pulse «Probar con IA» para comparar.</p>}
                {v && (
                  <>
                    <div className="ia-respuesta">{v.ia.respuesta || "(sin respuesta)"}</div>
                    <div className="ia-meta">{v.ia.proveedor} · {v.ia.modelo} · {(v.ia.milisegundos / 1000).toFixed(1)} s</div>
                    <p className={v.comparacion.coincide ? "ia-ok" : "ia-alerta"}>{v.comparacion.detalle}</p>
                    {v.comparacion.faltantes.length > 0 && (
                      <ul className="ia-faltantes">{v.comparacion.faltantes.map((f) => <li key={f}>No aparece: {f}</li>)}</ul>
                    )}
                    <Herramientas lista={v.ia.herramientas} />
                  </>
                )}
              </div>
            </div>
          </article>
        );
      })}
    </>
  );
}
