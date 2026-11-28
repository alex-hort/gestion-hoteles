import axios from "axios";

export const BASE_URL = import.meta.env.VITE_API_URL || "http://localhost:9090/api";

const cliente = axios.create({ baseURL: BASE_URL, timeout: 60000 });

// ---------------------------------------------------------------- sesión (JWT)
// "Recordarme" guarda la sesión en localStorage (sobrevive al cerrar el navegador); si no, en sessionStorage.
const CLAVE = "hp.sesion";

function leer(almacen) {
  try { return JSON.parse(almacen.getItem(CLAVE) || "null"); } catch { return null; }
}

export function sesionGuardada() {
  const s = leer(sessionStorage) || leer(localStorage);
  if (!s?.token) return null;
  if (s.expira && new Date(s.expira) <= new Date()) { borrarSesion(); return null; }
  return s;
}

export function guardarSesion(sesion, recordarme) {
  borrarSesion();
  try { (recordarme ? localStorage : sessionStorage).setItem(CLAVE, JSON.stringify(sesion)); } catch { /* almacenamiento bloqueado */ }
}

export function borrarSesion() {
  try { localStorage.removeItem(CLAVE); sessionStorage.removeItem(CLAVE); } catch { /* nada */ }
}

// Cada petición lleva el token
cliente.interceptors.request.use((config) => {
  const s = sesionGuardada();
  if (s?.token) config.headers.Authorization = `Bearer ${s.token}`;
  return config;
});

// Si el servidor dice que la sesión ya no vale (expiró, se cerró en otro lado, cambió el rol…), se avisa a la app
cliente.interceptors.response.use(
  (r) => r,
  (error) => {
    const enviadoConToken = Boolean(error.config?.headers?.Authorization);
    if (error.response?.status === 401 && enviadoConToken && error.response.data?.codigo === "NO_AUTENTICADO") {
      borrarSesion();
      window.dispatchEvent(new CustomEvent("sesion-terminada", { detail: error.response.data?.mensaje }));
    }
    return Promise.reject(error);
  }
);

/**
 * Convierte cualquier error de axios en { mensaje, errores, estado, codigo }.
 * - mensaje: texto amigable para mostrar al usuario.
 * - errores: mensajes por campo enviados por el backend (validaciones).
 * - codigo: CUENTA_NO_VERIFICADA, CREDENCIALES_INVALIDAS, SIN_PERMISO, etc.
 */
export function extraerError(error) {
  if (error.response?.data) {
    const d = error.response.data;
    return {
      estado: error.response.status,
      codigo: d.codigo,
      mensaje: d.mensaje || "Ocurrió un error al procesar la solicitud.",
      errores: d.errores || {},
    };
  }
  if (error.request) {
    return {
      estado: 0,
      mensaje: "No se pudo conectar con el servidor. Verifique que el backend esté en ejecución.",
      errores: {},
    };
  }
  return { estado: 0, mensaje: error.message || "Error desconocido.", errores: {} };
}

export default cliente;
