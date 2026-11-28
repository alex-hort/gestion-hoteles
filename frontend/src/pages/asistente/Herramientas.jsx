/** Muestra qué herramientas invocó la IA: es la prueba de que consultó la base de datos y no respondió "de memoria". */
export default function Herramientas({ lista, plegado = false }) {
  if ((!lista || lista.length === 0) && plegado) {
    return <p className="ia-meta">ℹ️ Sin herramientas: respuesta conversacional, no consultó la base de datos.</p>;
  }
  if (!lista || lista.length === 0) {
    return <p className="ia-alerta">⚠️ La IA no invocó ninguna herramienta: su respuesta NO proviene de la base de datos.</p>;
  }
  return (
    <details className="ia-herramientas" open={!plegado}>
      <summary>🔧 Herramientas utilizadas ({lista.length})</summary>
      {lista.map((l, i) => (
        <div key={i} className="ia-herramienta">
          <div className="ia-herramienta-titulo">
            <strong>{l.herramienta}</strong>
            <span>{l.milisegundos} ms</span>
          </div>
          <div className="ia-etiqueta">Argumentos que envió el modelo</div>
          <pre>{JSON.stringify(l.argumentos, null, 2)}</pre>
          <div className="ia-etiqueta">Datos que devolvió la base de datos</div>
          <pre>{l.resultado}</pre>
        </div>
      ))}
    </details>
  );
}
