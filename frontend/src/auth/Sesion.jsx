import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { authApi } from "../api/servicios";
import { borrarSesion, guardarSesion, sesionGuardada } from "../api/cliente";

/**
 * Cuatro roles (el servidor los vuelve a comprobar en cada petición):
 * ADMIN (control total) · GERENTE (reportes, analítica y Machine Learning) · RECEPCIONISTA (llegadas, asignación,
 * cobro en mostrador, check-in/out y limpieza) · HUESPED (registro de llegada, reservar y pagar; solo su cuenta).
 */
export const ROLES = { ADMIN: "Administrador", GERENTE: "Gerente", RECEPCIONISTA: "Recepcionista", HUESPED: "Huésped" };
export const PERSONAL = ["ADMIN", "GERENTE", "RECEPCIONISTA"];
export const OPERATIVOS = ["ADMIN", "RECEPCIONISTA"];
export const ANALISTAS = ["ADMIN", "GERENTE"];

/** Página de inicio del panel según el rol. */
export const inicioDelRol = (rol) => ({ ADMIN: "/admin", GERENTE: "/gerencia/analitica", RECEPCIONISTA: "/recepcion" }[rol] || "/");

const Contexto = createContext(null);

/** Estado de la sesión: usuario, token (JWT) y acciones de iniciar / cerrar sesión. */
export function SesionProvider({ children }) {
  const navegar = useNavigate();
  const [sesion, setSesion] = useState(() => sesionGuardada());
  const [aviso, setAviso] = useState(null);

  // Al abrir la app se confirma con el servidor que el token sigue siendo válido (y se actualizan rol y nombre)
  useEffect(() => {
    if (!sesionGuardada()) return;
    authApi.yo()
      .then((usuario) => setSesion((s) => {
        if (!s) return s;
        const nueva = { ...s, usuario };
        guardarSesion(nueva, s.recordarme);
        return nueva;
      }))
      .catch(() => {});
  }, []);

  // El cliente HTTP avisa cuando el servidor rechaza el token
  useEffect(() => {
    const alTerminar = (e) => {
      setSesion(null);
      setAviso(e.detail || "Su sesión terminó. Inicie sesión de nuevo.");
      const destino = window.location.pathname + window.location.search;
      navegar(`/acceso?siguiente=${encodeURIComponent(destino)}`, { replace: true });
    };
    window.addEventListener("sesion-terminada", alTerminar);
    return () => window.removeEventListener("sesion-terminada", alTerminar);
  }, [navegar]);

  const iniciar = useCallback((respuesta, recordarme) => {
    const nueva = { token: respuesta.token, expira: respuesta.expira, usuario: respuesta.usuario, recordarme: Boolean(recordarme) };
    guardarSesion(nueva, recordarme);
    setSesion(nueva);
    setAviso(null);
  }, []);

  const cerrar = useCallback(async () => {
    try { await authApi.logout(); } catch { /* aunque falle, se borra localmente */ }
    borrarSesion();
    setSesion(null);
    navegar("/acceso?salida=1");
  }, [navegar]);

  const valor = useMemo(() => {
    const usuario = sesion?.usuario || null;
    const rol = usuario?.rol;
    return {
      usuario,
      rol,
      autenticado: Boolean(usuario),
      esAdmin: rol === "ADMIN",
      esGerente: rol === "GERENTE",
      esRecepcionista: rol === "RECEPCIONISTA",
      esPersonal: PERSONAL.includes(rol),
      /** Puede operar: confirmar, cobrar en mostrador, check-in / check-out (admin y recepción). */
      opera: OPERATIVOS.includes(rol),
      /** Ve reservaciones de todos (personal); el gerente solo lectura. */
      veTodo: PERSONAL.includes(rol),
      esHuesped: rol === "HUESPED",
      tieneRol: (...roles) => roles.includes(rol),
      iniciar,
      cerrar,
      aviso,
      limpiarAviso: () => setAviso(null),
    };
  }, [sesion, iniciar, cerrar, aviso]);

  return <Contexto.Provider value={valor}>{children}</Contexto.Provider>;
}

export function useSesion() {
  return useContext(Contexto);
}

/**
 * Protege una ruta en la interfaz. OJO: es solo comodidad; quien realmente impide el acceso es el servidor (SecurityConfig).
 * Sin sesión → página de acceso (y regresa aquí al entrar). Con sesión pero sin el rol → aviso de acceso restringido.
 */
export function RutaProtegida({ roles, children }) {
  const { autenticado, rol } = useSesion();
  const ubicacion = useLocation();
  if (!autenticado) {
    const destino = ubicacion.pathname + ubicacion.search;
    return <Navigate to={`/acceso?siguiente=${encodeURIComponent(destino)}`} replace />;
  }
  if (roles && !roles.includes(rol)) {
    return (
      <section className="acceso-escena compacta">
        <div className="acceso-tarjeta">
          <h1 className="acceso-titulo">Acceso restringido</h1>
          <div className="acceso-linea" />
          <p className="acceso-texto">Su cuenta ({ROLES[rol]}) no tiene permiso para entrar a esta sección.</p>
          <a className="lujo-boton" href="/">Volver al inicio</a>
        </div>
      </section>
    );
  }
  return children;
}
