import cliente, { BASE_URL } from "./cliente";

const datos = (r) => r.data;

/** Las fotos de habitaciones vienen como ruta relativa a la API ("/habitaciones/1/imagen?v=…"). */
export const urlImagen = (ruta) => (ruta ? `${BASE_URL}${ruta}` : null);

export const hotelesApi = {
  listar: () => cliente.get("/hoteles").then(datos),
  obtener: (id) => cliente.get(`/hoteles/${id}`).then(datos),
  crear: (h) => cliente.post("/hoteles", h).then(datos),
  actualizar: (id, h) => cliente.put(`/hoteles/${id}`, h).then(datos),
  cambiarActivo: (id, valor) => cliente.patch(`/hoteles/${id}/activo`, null, { params: { valor } }).then(datos),
  eliminar: (id) => cliente.delete(`/hoteles/${id}`),
};

export const tiposApi = {
  listar: () => cliente.get("/tipos-habitacion").then(datos),
  obtener: (id) => cliente.get(`/tipos-habitacion/${id}`).then(datos),
  crear: (t) => cliente.post("/tipos-habitacion", t).then(datos),
  actualizar: (id, t) => cliente.put(`/tipos-habitacion/${id}`, t).then(datos),
  eliminar: (id) => cliente.delete(`/tipos-habitacion/${id}`),
};

export const habitacionesApi = {
  listar: () => cliente.get("/habitaciones").then(datos),
  obtener: (id) => cliente.get(`/habitaciones/${id}`).then(datos),
  crear: (h) => cliente.post("/habitaciones", h).then(datos),
  actualizar: (id, h) => cliente.put(`/habitaciones/${id}`, h).then(datos),
  eliminar: (id) => cliente.delete(`/habitaciones/${id}`),
  /** Fotografía (JPG, PNG o WEBP de hasta 5 MB). */
  subirImagen: (id, archivo) => {
    const f = new FormData();
    f.append("archivo", archivo);
    return cliente.post(`/habitaciones/${id}/imagen`, f, { timeout: 60000 }).then(datos);
  },
  quitarImagen: (id) => cliente.delete(`/habitaciones/${id}/imagen`).then(datos),
};

export const consultasApi = {
  disponibles: (filtros) => {
    const params = {};
    if (filtros?.idHotel) params.idHotel = filtros.idHotel;
    if (filtros?.idTipo) params.idTipo = filtros.idTipo;
    if (filtros?.capacidad) params.capacidad = filtros.capacidad;
    return cliente.get("/consultas/habitaciones-disponibles", { params }).then(datos);
  },
  porHotelYTipo: () => cliente.get("/consultas/habitaciones-por-hotel-y-tipo").then(datos),
  disponiblesPorHotel: () => cliente.get("/consultas/disponibles-por-hotel").then(datos),
  reservacionesPorHotel: () => cliente.get("/consultas/reservaciones-por-hotel").then(datos),
};

const sinVacios = (o) => Object.fromEntries(Object.entries(o || {}).filter(([, v]) => v !== "" && v !== null && v !== undefined));

export const reservacionesApi = {
  /** filtros: { idHotel, estado, q (folio, código, nombre o correo), desde, hasta } */
  listar: (filtros) => cliente.get("/reservaciones", { params: sinVacios(filtros) }).then(datos),
  obtener: (id) => cliente.get(`/reservaciones/${id}`).then(datos),
  porFolio: (folio) => cliente.get(`/reservaciones/folio/${encodeURIComponent(folio)}`).then(datos),
  /** { entrada, salida, huespedes?, idHotel?, idTipo? } → habitaciones libres en esas fechas con el total calculado */
  disponibilidad: (filtros) => cliente.get("/reservaciones/disponibilidad", { params: sinVacios(filtros) }).then(datos),
  crear: (r) => cliente.post("/reservaciones", r).then(datos),
  cancelar: (id) => cliente.patch(`/reservaciones/${id}/cancelar`).then(datos),
  finalizar: (id) => cliente.patch(`/reservaciones/${id}/check-out`).then(datos),
  // solo administrador
  confirmar: (id) => cliente.patch(`/reservaciones/${id}/confirmar`).then(datos),
  checkIn: (id) => cliente.patch(`/reservaciones/${id}/check-in`).then(datos),
};

/** Checkout con Stripe (modo de prueba) o con la simulación local. */
export const pagosApi = {
  config: () => cliente.get("/pagos/config").then(datos),
  iniciar: (idReservacion) => cliente.post(`/pagos/reservaciones/${idReservacion}/intento`, null, { timeout: 30000 }).then(datos),
  confirmar: (idReservacion, referencia, tarjeta) =>
    cliente.post(`/pagos/reservaciones/${idReservacion}/confirmar`, { referencia, tarjeta: tarjeta || null }, { timeout: 30000 }).then(datos),
  liberar: (idReservacion) => cliente.post(`/pagos/reservaciones/${idReservacion}/liberar`).then(datos),
  recibo: (idReservacion) => cliente.get(`/pagos/reservaciones/${idReservacion}/recibo`).then(datos),
};

/** Dashboard y reportes (administrador y gerente) y configuración del sistema (solo administrador). */
export const adminApi = {
  dashboard: (filtros) => cliente.get("/admin/dashboard", { params: sinVacios(filtros) }).then(datos),
  reportes: (filtros) => cliente.get("/admin/reportes", { params: sinVacios(filtros) }).then(datos),
  configuracion: () => cliente.get("/admin/configuracion").then(datos),
  guardarParametro: (clave, valor) => cliente.put(`/admin/configuracion/${encodeURIComponent(clave)}`, { valor: String(valor) }).then(datos),
  restablecerParametro: (clave) => cliente.delete(`/admin/configuracion/${encodeURIComponent(clave)}`).then(datos),
  estados: () => cliente.get("/admin/configuracion/estados").then(datos),
};

/** Registro de llegada del huésped (desde su cuenta): nace «Pendiente de pago» y recibe su código LLG-…. */
export const llegadasApi = {
  registrar: (r) => cliente.post("/llegadas", r).then(datos),
  mias: () => cliente.get("/llegadas/mias").then(datos),
  porCodigo: (codigo) => cliente.get(`/llegadas/${encodeURIComponent(codigo)}`).then(datos),
  cancelar: (id, motivo) => cliente.patch(`/llegadas/${id}/cancelar`, { motivo: motivo || null }).then(datos),
};

/** Recepción (administrador y recepcionista). */
export const recepcionApi = {
  tablero: (idHotel) => cliente.get("/recepcion/tablero", { params: sinVacios({ idHotel }) }).then(datos),
  buscar: (codigo) => cliente.get("/recepcion/buscar", { params: { codigo } }).then(datos),
  registrar: (r) => cliente.post("/recepcion/registros", r).then(datos),
  obtener: (id) => cliente.get(`/recepcion/registros/${id}`).then(datos),
  opciones: (id) => cliente.get(`/recepcion/registros/${id}/habitaciones`).then(datos),
  asignar: (id, idHabitacion) => cliente.patch(`/recepcion/registros/${id}/asignar`, { idHabitacion }).then(datos),
  liberar: (id) => cliente.patch(`/recepcion/registros/${id}/liberar`).then(datos),
  pagar: (id, metodo, referencia) => cliente.patch(`/recepcion/registros/${id}/pago`, { metodo, referencia: referencia || null }).then(datos),
  checkIn: (id) => cliente.patch(`/recepcion/registros/${id}/check-in`).then(datos),
  checkOut: (id) => cliente.patch(`/recepcion/registros/${id}/check-out`).then(datos),
  cancelar: (id, motivo) => cliente.patch(`/recepcion/registros/${id}/cancelar`, { motivo: motivo || null }).then(datos),
  habitaciones: (idHotel) => cliente.get("/recepcion/habitaciones", { params: sinVacios({ idHotel }) }).then(datos),
  cambiarEstado: (idHabitacion, estado) => cliente.patch(`/recepcion/habitaciones/${idHabitacion}/estado`, { estado }).then(datos),
};

/** Gerencia: analítica histórica y segmentación de clientes con K-Means (administrador y gerente). */
const ML = { timeout: 60000 };
export const gerenciaApi = {
  analitica: (idHotel) => cliente.get("/gerencia/analitica", { params: sinVacios({ idHotel }), ...ML }).then(datos),
  segmentacion: (k) => cliente.get("/gerencia/segmentacion", { params: sinVacios({ k }), ...ML }).then(datos),
  entrenar: (k) => cliente.post("/gerencia/segmentacion/entrenar", null, { params: sinVacios({ k }), ...ML }).then(datos),
};

export const vozApi = {
  config: () => cliente.get("/voz/config").then(datos),
  /** MP3 con la voz es-MX-DaliaNeural (solo si el servidor tiene AZURE_SPEECH_KEY). */
  sintetizar: (texto) => cliente.post("/voz/sintetizar", { texto }, { responseType: "blob", timeout: 30000 }).then(datos),
};

// La IA (modelo local) puede tardar: timeout largo solo para estas peticiones.
const LARGO = { timeout: 180000 };
export const iaApi = {
  proveedores: () => cliente.get("/hotel-ai/proveedores").then(datos),
  casos: () => cliente.get("/hotel-ai/casos").then(datos),
  /** historial: [{ rol: "usuario" | "asistente", texto }] para que la IA recuerde la conversación (necesario al reservar). */
  preguntar: (pregunta, proveedor, historial = [], voz = false) =>
    cliente.post("/hotel-ai/ask", { pregunta, proveedor: proveedor || null, historial, voz }, LARGO).then(datos),
  verificar: (idCaso, proveedor) => cliente.post("/hotel-ai/verificar", { idCaso, proveedor: proveedor || null }, LARGO).then(datos),
};

export const authApi = {
  registrar: (cuerpo) => cliente.post("/auth/registro", cuerpo).then(datos),
  verificar: (token) => cliente.get("/auth/verificar", { params: { token } }).then(datos),
  reenviar: (correo) => cliente.post("/auth/reenviar-verificacion", { correo }).then(datos),
  login: (identificador, password, recordarme) => cliente.post("/auth/login", { identificador, password, recordarme }).then(datos),
  yo: () => cliente.get("/auth/yo").then(datos),
  logout: () => cliente.post("/auth/logout").then(datos),
  logoutCon: (token) => cliente.post("/auth/logout", null, { headers: { Authorization: `Bearer ${token}` } }).then(datos),
  /** Enlace «No fui yo» del correo de aviso de inicio de sesión. */
  cerrarSesiones: (token) => cliente.post("/auth/cerrar-sesiones", { token }).then(datos),
};

export const usuariosApi = {
  listar: () => cliente.get("/usuarios").then(datos),
  cambiarRol: (id, rol) => cliente.patch(`/usuarios/${id}/rol`, { rol }).then(datos),
  cambiarActivo: (id, valor) => cliente.patch(`/usuarios/${id}/activo`, null, { params: { valor } }).then(datos),
  desbloquear: (id) => cliente.patch(`/usuarios/${id}/desbloquear`).then(datos),
  reenviar: (id) => cliente.post(`/usuarios/${id}/reenviar-verificacion`).then(datos),
  /** Admin-User Registration: { nombre, apellidos, correo, telefono, password } */
  registrarAdmin: (cuerpo) => cliente.post("/usuarios/administradores", cuerpo).then(datos),
  /** Alta de personal con rol: { nombre, apellidos, correo, telefono, password, rol: ADMIN | GERENTE | RECEPCIONISTA } */
  registrarPersonal: (cuerpo) => cliente.post("/usuarios/personal", cuerpo).then(datos),
  historial: (id) => cliente.get(`/usuarios/${id}/historial`).then(datos),
};
