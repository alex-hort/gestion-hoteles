import { NavLink, useLocation } from "react-router-dom";
import { ROLES, inicioDelRol, useSesion } from "../auth/Sesion";

/**
 * Barra de navegación oscura. Las secciones dependen del rol (el servidor también las protege):
 * ADMIN ve los módulos de gestión; el huésped, la portada, las habitaciones y SUS reservaciones.
 */
export default function Navbar() {
  const { autenticado, usuario, esPersonal, opera, esHuesped, cerrar } = useSesion();
  const clase = ({ isActive }) => (isActive ? "active" : undefined);
  const { pathname } = useLocation();
  return (
    <header className="nav-oscuro">
      <div className="nav-superior">
        <NavLink to="/alojamiento">Todos los hoteles</NavLink>
        {autenticado ? (
          <>
            <span className="nav-usuario" title={usuario.correo}>
              <svg width="13" height="13" viewBox="0 0 16 16" fill="none" stroke="#fff" strokeWidth="1.3" aria-hidden="true"><circle cx="8" cy="5" r="3" /><path d="M2 15c0-3.3 2.7-5 6-5s6 1.7 6 5" /></svg>
              {usuario.nombre} · {ROLES[usuario.rol]}
            </span>
            <button type="button" className="nav-salir" onClick={cerrar}>Cerrar sesión</button>
          </>
        ) : (
          <>
          <NavLink to="/acceso?modo=admin" className="nav-entrar">Acceso personal</NavLink>
          <NavLink to="/acceso" className="nav-entrar">
            <svg width="13" height="13" viewBox="0 0 16 16" fill="none" stroke="#fff" strokeWidth="1.3" aria-hidden="true"><circle cx="8" cy="5" r="3" /><path d="M2 15c0-3.3 2.7-5 6-5s6 1.7 6 5" /></svg>
            Iniciar sesión
          </NavLink>
          </>
        )}
      </div>
      <div className="nav-principal">
        <NavLink to="/" className="nav-marca" aria-label="Inicio">
          <svg width="46" height="46" viewBox="0 0 48 48" fill="none" stroke="#fff" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round">
            <path d="M8 42V12l16-6 16 6v30" />
            <path d="M4 42h40" />
            <path d="M16 18h4M28 18h4M16 26h4M28 26h4M16 34h4M28 34h4" />
            <path d="M22 42v-6h4v6" />
          </svg>
        </NavLink>
        <div className="nav-centro">
          <div className="nav-titulo">Hotel Paraíso, sistema de gestión hotelera</div>
          <nav className="nav-enlaces">
            {esPersonal ? (
              <>
                <NavLink to={inicioDelRol(usuario.rol)} className={() => (!["/", "/alojamiento"].includes(pathname) ? "active" : undefined)}>Panel {ROLES[usuario.rol].toLowerCase() === "administrador" ? "de administración" : `de ${ROLES[usuario.rol].toLowerCase()}`}</NavLink>
                <NavLink end to="/" className={clase}>Sitio del hotel</NavLink>
                <NavLink to="/alojamiento" className={clase}>Habitaciones</NavLink>
              </>
            ) : (
              <>
                <NavLink end to="/" className={clase}>Inicio</NavLink>
                <NavLink to="/alojamiento" className={clase}>Habitaciones</NavLink>
                {esHuesped && <NavLink to="/llegada" className={clase}>Mi llegada</NavLink>}
                {esHuesped && <NavLink to="/reservaciones" className={clase}>Mis reservaciones</NavLink>}
                {!autenticado && <NavLink to="/registro" className={clase}>Crear cuenta</NavLink>}
              </>
            )}
          </nav>
        </div>
        {esPersonal && !opera ? (
          <NavLink to="/gerencia/segmentacion" className="nav-boton">Segmentación ML</NavLink>
        ) : (
          <NavLink to={autenticado ? "/reservaciones/nueva" : "/alojamiento"} className="nav-boton">
            {opera ? "Nueva reservación" : autenticado ? "Reservar" : "Ver disponibles"}
          </NavLink>
        )}
      </div>
    </header>
  );
}
