import { Link } from "react-router-dom";
import { useSesion } from "../auth/Sesion";

/** Pie de página del hotel: destinos, enlaces útiles y contacto. */
export default function Footer() {
  const { autenticado } = useSesion();
  return (
    <footer className="my-footer lux-pie">
      <div className="lux-pie-columnas">
        <div className="lux-pie-marca">
          <svg width="40" height="40" viewBox="0 0 48 48" fill="none" stroke="#fff" strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M8 42V12l16-6 16 6v30" /><path d="M4 42h40" /><path d="M16 18h4M28 18h4M16 26h4M28 26h4M16 34h4M28 34h4" /><path d="M22 42v-6h4v6" />
          </svg>
          <strong>Hotel Paraíso</strong>
          <p>Hospitalidad frente al mar y en el corazón de la ciudad.</p>
        </div>
        <div>
          <h4>Destinos</h4>
          <ul>
            <li><Link to="/alojamiento">Acapulco</Link></li>
            <li><Link to="/alojamiento">Ciudad de México</Link></li>
            <li><Link to="/alojamiento">Todos los hoteles</Link></li>
          </ul>
        </div>
        <div>
          <h4>Su estancia</h4>
          <ul>
            <li><Link to="/alojamiento">Habitaciones y tarifas</Link></li>
            <li><Link to={autenticado ? "/reservaciones" : "/acceso"}>{autenticado ? "Mis reservaciones" : "Iniciar sesión"}</Link></li>
            {!autenticado && <li><Link to="/registro">Crear cuenta</Link></li>}
          </ul>
        </div>
        <div>
          <h4>Contacto</h4>
          <ul>
            <li><a href="tel:7441234567">744 123 4567</a></li>
            <li><a href="mailto:contacto@hotelparaiso.mx">contacto@hotelparaiso.mx</a></li>
            <li>Reservaciones 24/7</li>
          </ul>
        </div>
      </div>
      <div className="lux-pie-legal">
        <span>Hotel Paraíso | Sistema de Gestión de Hoteles &copy; 2026</span>
        <span>Proyecto académico · UAEMex</span>
      </div>
    </footer>
  );
}
