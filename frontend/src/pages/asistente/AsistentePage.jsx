import VerificacionIA from "./VerificacionIA";
import ConsolaIA from "../../components/asistente/ConsolaIA";
import { abrirAsistente } from "../../components/asistente/AsistenteFlotante";

/** Lo que el administrador puede pedirle al asistente, por área (cada ejemplo se envía con un clic). */
const AREAS = [
  { t: "Operación del día", d: "Llegadas, salidas, huéspedes en casa y retenciones de pago.", h: "resumenOperativo · movimientosDelDia",
    q: ["¿Cómo va la operación de hoy?", "¿Quién llega mañana?", "¿Qué check-outs faltan hoy?"] },
  { t: "Habitaciones", d: "Estado en tiempo real y quién ocupa cada una.", h: "estadoHabitaciones · consultarDisponibilidadPorFechas",
    q: ["¿Qué habitaciones están en mantenimiento?", "¿Qué hay libre del viernes al domingo para 3 personas?"] },
  { t: "Reservaciones y clientes", d: "Búsqueda por folio, código, nombre o fechas e historial de estancias.", h: "buscarReservaciones · historialDeCliente",
    q: ["Busca las reservaciones de María López", "¿Qué reservaciones están pendientes de pago?"] },
  { t: "Finanzas e indicadores", d: "Ocupación, ADR, RevPAR, ingresos por sucursal, cancelaciones y cobros con Stripe.", h: "indicadoresDelPeriodo · cobrosRecientes",
    q: ["Compara las sucursales de los últimos 30 días", "¿Hubo pagos rechazados esta semana?"] },
  { t: "Acciones con confirmación", d: "Check-in, check-out, confirmar pagos en recepción y cambiar el estado de una habitación.", h: "registrarCheckIn · registrarCheckOut · cambiarEstadoHabitacion",
    q: ["Haz el check-in de RES-DEMO06", "Manda la habitación 202 del Hotel Paraíso a mantenimiento"] },
];

/**
 * Centro de control IA del administrador: qué puede consultar y hacer el asistente (con ejemplos de un clic)
 * y la verificación de sus respuestas contra la base de datos.
 */
export default function AsistentePage() {
  return (
    <div className="pagina">
      <h2>Centro de control IA</h2>
      <p className="texto-consulta">
        El asistente no accede a la base de datos directamente: usa <strong>herramientas</strong> que ejecutan los mismos servicios del
        sistema, con las mismas reglas y permisos. Para el administrador recibe además un <strong>resumen en vivo</strong> de la operación,
        así responde al instante lo más frecuente; las acciones que modifican datos siempre piden confirmación.
      </p>
      <ConsolaIA titulo="¿Qué necesita saber o hacer?" />
      <div className="ia-areas">
        {AREAS.map((a) => (
          <section key={a.t} className="ia-area">
            <h3>{a.t}</h3>
            <p>{a.d}</p>
            <ul>{a.q.map((q) => <li key={q}><button type="button" onClick={() => abrirAsistente(q, { enviar: true })}>{q}</button></li>)}</ul>
            <small>{a.h}</small>
          </section>
        ))}
      </div>
      <h3 className="grupo-titulo">Verificar las respuestas contra la base de datos</h3>
      <VerificacionIA />
    </div>
  );
}
