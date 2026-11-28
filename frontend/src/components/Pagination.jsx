/**
 * Paginación del diseño original, con ventana de páginas (con 2,000+ reservaciones históricas ya no caben todos los
 * botones): « ‹ 1 … 4 5 [6] 7 8 … 140 › »
 */
export default function Pagination({ porPagina, total, paginaActual, cambiarPagina }) {
  const ultima = Math.ceil(total / porPagina);
  if (ultima <= 1) return null;
  const ventana = new Set([1, ultima]);
  for (let i = paginaActual - 2; i <= paginaActual + 2; i++) if (i >= 1 && i <= ultima) ventana.add(i);
  const paginas = [...ventana].sort((a, b) => a - b);
  const items = [];
  paginas.forEach((n, i) => {
    if (i > 0 && n - paginas[i - 1] > 1) items.push(`hueco-${n}`);
    items.push(n);
  });
  const ir = (n) => cambiarPagina(Math.min(ultima, Math.max(1, n)));
  return (
    <nav className="pagination-nav" aria-label="Paginación">
      <ul className="pagination-ul">
        <li className="pagination-li">
          <button onClick={() => ir(paginaActual - 1)} disabled={paginaActual === 1} className="pagination-button" aria-label="Página anterior">‹</button>
        </li>
        {items.map((n) => (typeof n === "string" ? (
          <li key={n} className="pagination-li pagination-hueco" aria-hidden="true">…</li>
        ) : (
          <li key={n} className="pagination-li">
            <button onClick={() => ir(n)} aria-current={paginaActual === n ? "page" : undefined}
              className={`pagination-button ${paginaActual === n ? "current-page" : ""}`}>{n}</button>
          </li>
        )))}
        <li className="pagination-li">
          <button onClick={() => ir(paginaActual + 1)} disabled={paginaActual === ultima} className="pagination-button" aria-label="Página siguiente">›</button>
        </li>
      </ul>
    </nav>
  );
}
