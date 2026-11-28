import { Outlet, useLocation } from "react-router-dom";
import Navbar from "./Navbar";
import Footer from "./Footer";
import AdminSidebar from "./AdminSidebar";
import AsistenteFlotante from "./asistente/AsistenteFlotante";
import { useSesion } from "../auth/Sesion";

/** Páginas públicas (portada, alojamiento, acceso): conservan el pie de página del hotel también para el admin. */
const PUBLICAS = ["/", "/alojamiento", "/acceso", "/registro", "/verificar", "/verificacion-pendiente", "/seguridad/cerrar-sesiones"];

export default function Layout() {
  const { esPersonal } = useSesion();
  const { pathname } = useLocation();
  const panel = esPersonal && !PUBLICAS.includes(pathname);
  return (
    <>
      <Navbar />
      {panel ? (
        <div className="adm-shell">
          <AdminSidebar />
          <main className="adm-contenido content">
            <Outlet />
            <p className="adm-pie">Hotel Paraíso · Sistema de gestión hotelera · Panel del personal</p>
          </main>
        </div>
      ) : (
        <>
          <div className="content">
            <Outlet />
          </div>
          <Footer />
        </>
      )}
      {/* Asistente de IA: botón flotante disponible en todas las páginas */}
      <AsistenteFlotante />
    </>
  );
}
