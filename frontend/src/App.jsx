import { Navigate, Route, Routes } from "react-router-dom";
import Layout from "./components/Layout";
import Inicio from "./pages/Inicio";
import HotelesPage from "./pages/hoteles/HotelesPage";
import HotelForm from "./pages/hoteles/HotelForm";
import TiposPage from "./pages/tipos/TiposPage";
import TipoForm from "./pages/tipos/TipoForm";
import HabitacionesPage from "./pages/habitaciones/HabitacionesPage";
import HabitacionForm from "./pages/habitaciones/HabitacionForm";
import Alojamiento from "./pages/Alojamiento";
import AsistentePage from "./pages/asistente/AsistentePage";
import ConsultasPage from "./pages/consultas/ConsultasPage";
import ReservacionesPage from "./pages/reservaciones/ReservacionesPage";
import ReservacionForm from "./pages/reservaciones/ReservacionForm";
import AccesoPage from "./pages/acceso/AccesoPage";
import RegistroPage from "./pages/acceso/RegistroPage";
import VerificarPage from "./pages/acceso/VerificarPage";
import VerificacionPendientePage from "./pages/acceso/VerificacionPendientePage";
import CerrarSesionesPage from "./pages/acceso/CerrarSesionesPage";
import UsuariosPage from "./pages/usuarios/UsuariosPage";
import DashboardPage from "./pages/admin/DashboardPage";
import ReportesPage from "./pages/admin/ReportesPage";
import CheckoutPage from "./pages/pagos/CheckoutPage";
import ReciboPage from "./pages/pagos/ReciboPage";
import RecepcionPage from "./pages/recepcion/RecepcionPage";
import TableroHabitacionesPage from "./pages/recepcion/TableroHabitacionesPage";
import LlegadaPage from "./pages/llegada/LlegadaPage";
import AnaliticaPage from "./pages/gerencia/AnaliticaPage";
import SegmentacionPage from "./pages/gerencia/SegmentacionPage";
import ConfiguracionPage from "./pages/admin/ConfiguracionPage";
import { ANALISTAS, OPERATIVOS, PERSONAL, RutaProtegida } from "./auth/Sesion";

/** Rutas y quién puede verlas. El servidor vuelve a comprobar cada permiso (SecurityConfig). */
const solo = (roles, elemento) => <RutaProtegida roles={roles}>{elemento}</RutaProtegida>;
const conSesion = (elemento) => <RutaProtegida>{elemento}</RutaProtegida>;
const ADMIN = ["ADMIN"];

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        {/* públicas */}
        <Route index element={<Inicio />} />
        <Route path="alojamiento" element={<Alojamiento />} />
        <Route path="acceso" element={<AccesoPage />} />
        <Route path="registro" element={<RegistroPage />} />
        <Route path="verificar" element={<VerificarPage />} />
        <Route path="verificacion-pendiente" element={<VerificacionPendientePage />} />
        <Route path="seguridad/cerrar-sesiones" element={<CerrarSesionesPage />} />

        {/* cualquier usuario con sesión (un huésped solo ve sus reservaciones) */}
        <Route path="reservaciones" element={conSesion(<ReservacionesPage />)} />
        <Route path="reservaciones/nueva" element={conSesion(<ReservacionForm />)} />
        <Route path="pago/:id" element={conSesion(<CheckoutPage />)} />
        <Route path="reservaciones/:id/recibo" element={conSesion(<ReciboPage />)} />
        <Route path="llegada" element={conSesion(<LlegadaPage />)} />
        <Route path="asistente" element={solo(ADMIN, <AsistentePage />)} />

        {/* recepción: cola de llegadas con control de tiempos y tablero de habitaciones (admin y recepcionista) */}
        <Route path="recepcion" element={solo(OPERATIVOS, <RecepcionPage />)} />
        <Route path="recepcion/habitaciones" element={solo(OPERATIVOS, <TableroHabitacionesPage />)} />

        {/* gerencia: dashboard, reportes, analítica histórica y segmentación con Machine Learning (admin y gerente) */}
        <Route path="admin" element={solo(ANALISTAS, <DashboardPage />)} />
        <Route path="admin/reportes" element={solo(ANALISTAS, <ReportesPage />)} />
        <Route path="gerencia/analitica" element={solo(ANALISTAS, <AnaliticaPage />)} />
        <Route path="gerencia/segmentacion" element={solo(ANALISTAS, <SegmentacionPage />)} />
        <Route path="admin/configuracion" element={solo(ADMIN, <ConfiguracionPage />)} />
        <Route path="hoteles" element={solo(PERSONAL, <HotelesPage />)} />
        <Route path="tipos-habitacion" element={solo(PERSONAL, <TiposPage />)} />
        <Route path="habitaciones" element={solo(PERSONAL, <HabitacionesPage />)} />
        <Route path="consultas" element={solo(ANALISTAS, <ConsultasPage />)} />

        <Route path="hoteles/nuevo" element={solo(ADMIN, <HotelForm />)} />
        <Route path="hoteles/:id/editar" element={solo(ADMIN, <HotelForm />)} />
        <Route path="tipos-habitacion/nuevo" element={solo(ADMIN, <TipoForm />)} />
        <Route path="tipos-habitacion/:id/editar" element={solo(ADMIN, <TipoForm />)} />
        <Route path="habitaciones/nueva" element={solo(ADMIN, <HabitacionForm />)} />
        <Route path="habitaciones/:id/editar" element={solo(ADMIN, <HabitacionForm />)} />
        <Route path="usuarios" element={solo(ADMIN, <UsuariosPage />)} />

        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}
