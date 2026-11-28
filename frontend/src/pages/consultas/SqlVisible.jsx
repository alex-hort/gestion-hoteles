/** Muestra la consulta SQL equivalente (útil para el reporte de la práctica). */
export default function SqlVisible({ sql }) {
  return (
    <details className="sql-visible">
      <summary>Ver consulta SQL utilizada</summary>
      <pre>{sql}</pre>
    </details>
  );
}
