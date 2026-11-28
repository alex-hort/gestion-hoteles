import { NavLink } from "react-router-dom";
import { abrirAsistente } from "./asistente/AsistenteFlotante";
import { ROLES, useSesion } from "../auth/Sesion";

const ico = (d) => <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{d}</svg>;

const A = "ADMIN", G = "GERENTE", R = "RECEPCIONISTA";

/** Secciones del panel agrupadas como en un PMS (sistema de gestión hotelera). Cada enlace indica qué roles lo ven. */
const GRUPOS = [
  { titulo: "Recepción", enlaces: [
    { a: "/recepcion", t: "Llegadas y recepción", fin: true, roles: [A, R], i: ico(<><path d="M4 20h16M6 20v-6h12v6" /><circle cx="12" cy="7" r="3" /><path d="M9 14v-2h6v2" /></>) },
    { a: "/recepcion/habitaciones", t: "Estado de habitaciones", roles: [A, R], i: ico(<><rect x="3" y="3" width="8" height="8" rx="1" /><rect x="13" y="3" width="8" height="8" rx="1" /><rect x="3" y="13" width="8" height="8" rx="1" /><rect x="13" y="13" width="8" height="8" rx="1" /></>) },
    { a: "/reservaciones", t: "Reservaciones", fin: true, roles: [A, R, G], i: ico(<><rect x="3" y="5" width="18" height="16" rx="1" /><path d="M3 10h18M8 3v4M16 3v4" /></>) },
    { a: "/reservaciones/nueva", t: "Nueva reservación", roles: [A, R], i: ico(<><circle cx="12" cy="12" r="9" /><path d="M12 8v8M8 12h8" /></>) },
  ] },
  { titulo: "Gerencia", enlaces: [
    { a: "/admin", t: "Dashboard", fin: true, roles: [A, G], i: ico(<><rect x="3" y="3" width="7" height="9" /><rect x="14" y="3" width="7" height="5" /><rect x="14" y="12" width="7" height="9" /><rect x="3" y="16" width="7" height="5" /></>) },
    { a: "/gerencia/analitica", t: "Analítica 2020–2026", roles: [A, G], i: ico(<><path d="M3 17l5-5 4 4 8-8" /><path d="M14 8h6v6" /></>) },
    { a: "/gerencia/segmentacion", t: "Segmentación de clientes (ML)", roles: [A, G], i: ico(<><circle cx="7" cy="8" r="2.5" /><circle cx="17" cy="7" r="2.5" /><circle cx="12" cy="17" r="2.5" /><path d="M9 9.5l2 5M15 9l-2 5.5" /></>) },
    { a: "/admin/reportes", t: "Reportes e indicadores", roles: [A, G], i: ico(<><path d="M4 20V10M10 20V4M16 20v-7M22 20H2" /></>) },
    { a: "/consultas", t: "Consultas", roles: [A, G], i: ico(<><circle cx="11" cy="11" r="7" /><path d="M21 21l-4.3-4.3" /></>) },
  ] },
  { titulo: "Catálogo", enlaces: [
    { a: "/habitaciones", t: "Habitaciones", roles: [A], i: ico(<><path d="M3 18v-6a2 2 0 012-2h14a2 2 0 012 2v6M3 18h18M3 21v-3M21 21v-3" /><path d="M7 10V7h10v3" /></>) },
    { a: "/hoteles", t: "Sucursales", roles: [A], i: ico(<><path d="M5 21V5l7-2 7 2v16" /><path d="M3 21h18M9 9h2M13 9h2M9 13h2M13 13h2" /></>) },
    { a: "/tipos-habitacion", t: "Tipos de habitación", roles: [A], i: ico(<><path d="M4 7h16M4 12h16M4 17h10" /></>) },
  ] },
  { titulo: "Administración", enlaces: [
    { a: "/usuarios", t: "Usuarios y roles", roles: [A], i: ico(<><circle cx="9" cy="8" r="3.5" /><path d="M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6M16 4.5a3.5 3.5 0 010 7M18 14c2.2.6 3.5 2.6 3.5 6" /></>) },
    { a: "/admin/configuracion", t: "Configuración", roles: [A], i: ico(<><circle cx="12" cy="12" r="3" /><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1" /></>) },
    { a: "/asistente", t: "Centro de control IA", roles: [A], i: ico(<path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z" />) },
  ] },
];

/** Barra lateral del panel del personal: cada rol ve solo sus secciones (el servidor protege cada ruta). */
export default function AdminSidebar() {
  const { rol } = useSesion();
  const grupos = GRUPOS.map((g) => ({ ...g, enlaces: g.enlaces.filter((e) => e.roles.includes(rol)) })).filter((g) => g.enlaces.length);
  return (
    <aside className="adm-lateral" aria-label="Menú del personal">
      <span className="adm-lateral-rol">{ROLES[rol]}</span>
      {grupos.map((g) => (
        <nav key={g.titulo} className="adm-lateral-grupo" aria-label={g.titulo}>
          <span className="adm-lateral-titulo">{g.titulo}</span>
          {g.enlaces.map((e) => (
            <NavLink key={e.a} to={e.a} end={e.fin} className={({ isActive }) => (isActive ? "activo" : undefined)}>
              {e.i}<span>{e.t}</span>
            </NavLink>
          ))}
        </nav>
      ))}
      <button type="button" className="adm-lateral-ia" onClick={() => abrirAsistente()}>
        <span className="ia-orbe" aria-hidden="true" />
        <span><strong>Asistente de operación</strong><small>Pregunte o dicte por voz</small></span>
      </button>
    </aside>
  );
}
