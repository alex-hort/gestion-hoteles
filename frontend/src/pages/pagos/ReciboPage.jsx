import { useEffect, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { pagosApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { fechaHora, fechaLarga, formatoMoneda } from "../../utils/formato";
import { Cargando, ErrorCarga } from "../../components/Estados";
import { useSesion } from "../../auth/Sesion";

/** Recibo digital del pago de una estancia (se puede imprimir o guardar como PDF desde el navegador). */
export default function ReciboPage() {
  const { id } = useParams();
  const [params] = useSearchParams();
  const { esAdmin } = useSesion();
  const [recibo, setRecibo] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    pagosApi.recibo(id).then(setRecibo).catch((e) => setError(extraerError(e).mensaje));
  }, [id]);

  if (error) return <div className="pagina"><h2>Recibo</h2><ErrorCarga mensaje={error} /></div>;
  if (!recibo) return <Cargando texto="Cargando su recibo…" />;
  const r = recibo;
  const reembolsado = r.estadoPago === "Reembolsado";

  return (
    <div className="pagina flujo-reserva">
      {params.get("nuevo") && (
        <div className="recibo-exito" role="status">
          <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#fff" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M5 12l5 5L20 7" /></svg>
          <div><strong>¡Pago aprobado! Su reservación está confirmada.</strong><span>Guarde su código de confirmación; también lo verá en «Mis reservaciones».</span></div>
        </div>
      )}

      <article className="recibo">
        <header className="recibo-cabecera">
          <div>
            <svg width="40" height="40" viewBox="0 0 48 48" fill="none" stroke="#14181f" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M8 42V12l16-6 16 6v30" /><path d="M4 42h40" /><path d="M16 18h4M28 18h4M16 26h4M28 26h4M16 34h4M28 34h4" /><path d="M22 42v-6h4v6" />
            </svg>
            <div><strong>{r.hotel}</strong><span>{r.direccionHotel}, {r.ciudad}</span></div>
          </div>
          <div className="recibo-num">
            <span>Recibo</span><strong>{r.numeroRecibo}</strong><small>{fechaHora(r.fechaPago)}</small>
          </div>
        </header>

        <div className="recibo-codigo">
          <span>Código de confirmación</span>
          <strong>{r.codigoConfirmacion || "—"}</strong>
          <small>Folio de la reservación {r.folio} · {r.estadoReservacion}</small>
        </div>

        <dl className="recibo-datos">
          <dt>Huésped</dt><dd>{r.huesped}<br /><small>{r.correo}</small></dd>
          <dt>Habitación</dt><dd>{r.habitacion} · {r.tipo} · {r.huespedes} {r.huespedes === 1 ? "huésped" : "huéspedes"}</dd>
          <dt>Entrada</dt><dd>{fechaLarga(r.entrada)} (a partir de las 15:00)</dd>
          <dt>Salida</dt><dd>{fechaLarga(r.salida)} (antes de las 12:00)</dd>
        </dl>

        <table className="recibo-tabla">
          <tbody>
            <tr><td>Hospedaje: {r.noches} {r.noches === 1 ? "noche" : "noches"} × {formatoMoneda(r.precioNoche)}</td><td>{formatoMoneda(r.subtotal)}</td></tr>
            <tr><td>Impuestos (IVA {r.tasaIva} % + ISH {r.tasaIsh} %)</td><td>{formatoMoneda(r.impuestos)}</td></tr>
            <tr className="recibo-total"><td>Total pagado ({r.moneda})</td><td>{formatoMoneda(r.total)}</td></tr>
          </tbody>
        </table>

        <dl className="recibo-datos recibo-pago">
          <dt>Método</dt><dd>{r.metodoPago || "Tarjeta"} · {r.proveedor}</dd>
          <dt>Estado del pago</dt><dd><span className={`badge-pago pago-${reembolsado ? "reembolsado" : "pagado"}`}>{reembolsado ? "Reembolsado" : "✓ Pagado"}</span></dd>
          <dt>Referencia</dt><dd><code>{r.referencia}</code></dd>
        </dl>
        {r.modoPrueba && <p className="recibo-nota">Transacción de PRUEBA (Stripe en modo de prueba): no se realizó ningún cargo real.</p>}
      </article>

      <div className="recibo-acciones">
        <button onClick={() => window.print()}>Imprimir / guardar PDF</button>
        <Link to="/reservaciones" className="btn-secundario recibo-enlace">{esAdmin ? "Reservaciones" : "Mis reservaciones"}</Link>
      </div>
    </div>
  );
}
