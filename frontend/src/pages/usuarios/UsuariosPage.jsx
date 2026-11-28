import { useMemo, useState } from "react";
import { usuariosApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_CORREO, REGEX_TELEFONO, fechaCorta, formatoMoneda } from "../../utils/formato";
import useCarga from "../../utils/useCarga";
import { useNotificar } from "../../components/Notificaciones";
import { Cargando, ErrorCarga, SinDatos } from "../../components/Estados";
import { PagoBadge, ReservacionBadge } from "../../components/EstadoBadge";
import Modal from "../../components/Modal";
import Campo from "../../components/Campo";
import { ROLES, useSesion } from "../../auth/Sesion";

const PERMISOS = {
  HUESPED: "Hace su registro de llegada (queda «Pendiente de pago»), reserva con pago en línea, usa el asistente por voz y ve solo la información de su cuenta.",
  PERSONAL: "Administrador: control total (catálogo, usuarios, configuración). Gerente: dashboard, reportes, analítica histórica y segmentación de clientes con ML (solo lectura de la operación). Recepcionista: valida códigos de llegada, asigna habitaciones, cobra en mostrador, check-in / check-out y limpieza.",
};
const NUEVO = { nombre: "", apellidos: "", correo: "", telefono: "", password: "", rol: "RECEPCIONISTA" };
const CLASE_ROL = { ADMIN: "res-finalizada", GERENTE: "res-hospedada", RECEPCIONISTA: "res-confirmada", HUESPED: "info" };
const esPersonalRol = (r) => r !== "HUESPED";
const REGEX_PASSWORD = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,64}$/;

/**
 * Gestión de usuarios (solo administrador): directorio de huéspedes con su historial de estancias, alta de personal
 * con rol (administrador, gerente o recepcionista), cambio de rol, activar/desactivar, desbloquear y reenviar verificación.
 */
export default function UsuariosPage() {
  const notificar = useNotificar();
  const { usuario: yo } = useSesion();
  const { datos: usuarios, cargando, error, recargar } = useCarga(usuariosApi.listar, []);
  const [vista, setVista] = useState("HUESPED");
  const [busqueda, setBusqueda] = useState("");
  const [procesando, setProcesando] = useState(null);
  const [historial, setHistorial] = useState(null);
  const [alta, setAlta] = useState(null);
  const [erroresAlta, setErroresAlta] = useState({});
  const [guardando, setGuardando] = useState(false);

  const filtrados = useMemo(() => {
    const q = busqueda.trim().toLowerCase();
    return usuarios.filter((u) => (vista === "PERSONAL" ? esPersonalRol(u.rol) : u.rol === vista)
      && (!q || [u.nombreCompleto, u.correo, u.telefono].some((x) => x?.toLowerCase().includes(q))));
  }, [usuarios, vista, busqueda]);

  const conteo = useMemo(() => usuarios.reduce((c, u) => ({ ...c, [u.rol]: (c[u.rol] || 0) + 1, PERSONAL: c.PERSONAL + (esPersonalRol(u.rol) ? 1 : 0), pendientes: c.pendientes + (u.verificado ? 0 : 1) }), { pendientes: 0, PERSONAL: 0 }), [usuarios]);

  async function ejecutar(u, accion, exito) {
    setProcesando(u.id);
    try {
      const r = await accion();
      notificar("exito", typeof exito === "function" ? exito(r) : exito);
      recargar();
    } catch (e) {
      notificar("error", extraerError(e).mensaje);
    } finally { setProcesando(null); }
  }

  async function verHistorial(u) {
    setHistorial({ cargando: true, usuario: u });
    try {
      setHistorial(await usuariosApi.historial(u.id));
    } catch (e) {
      setHistorial(null);
      notificar("error", extraerError(e).mensaje);
    }
  }

  async function registrarAdmin(e) {
    e.preventDefault();
    const err = {};
    if (!alta.nombre.trim()) err.nombre = "El nombre es obligatorio";
    if (!alta.apellidos.trim()) err.apellidos = "Los apellidos son obligatorios";
    if (!REGEX_CORREO.test(alta.correo.trim())) err.correo = "El correo electrónico tiene un formato incorrecto";
    if (alta.telefono.trim() && !REGEX_TELEFONO.test(alta.telefono.trim())) err.telefono = "Use de 10 a 15 dígitos";
    if (!REGEX_PASSWORD.test(alta.password)) err.password = "De 8 a 64 caracteres con mayúscula, minúscula, número y símbolo";
    setErroresAlta(err);
    if (Object.keys(err).length) return;
    setGuardando(true);
    try {
      const u = await usuariosApi.registrarPersonal({ ...alta, correo: alta.correo.trim(), telefono: alta.telefono.trim() });
      notificar("exito", `${u.rolEtiqueta} ${u.nombreCompleto} registrado(a). Ya puede iniciar sesión.`);
      setAlta(null);
      setVista("PERSONAL");
      recargar();
    } catch (ex) {
      const { mensaje, errores } = extraerError(ex);
      setErroresAlta({ ...errores, general: Object.keys(errores).length ? null : mensaje });
    } finally { setGuardando(false); }
  }

  const campoAlta = (k) => ({ value: alta?.[k] ?? "", className: erroresAlta[k] ? "input-error" : "", onChange: (e) => setAlta((a) => ({ ...a, [k]: e.target.value })) });

  return (
    <div className="pagina">
      <h2>Usuarios</h2>

      <div className="pestanas">
        <button className={vista === "HUESPED" ? "activa" : ""} onClick={() => setVista("HUESPED")}>Directorio de huéspedes ({conteo.HUESPED || 0})</button>
        <button className={vista === "PERSONAL" ? "activa" : ""} onClick={() => setVista("PERSONAL")}>Personal del hotel ({conteo.PERSONAL || 0})</button>
      </div>
      <div className="barra-filtros">
        <label>Buscar:</label>
        <input type="text" placeholder="Nombre, correo o teléfono…" value={busqueda} onChange={(e) => setBusqueda(e.target.value)} style={{ width: 300 }} />
        <span className="badge mantenimiento">Sin verificar: {conteo.pendientes}</span>
        <span className="espacio" />
        <button className="add-room-button" style={{ float: "none", margin: 0 }} onClick={() => { setErroresAlta({}); setAlta(NUEVO); }}>Registrar personal</button>
      </div>
      <p className="texto-consulta texto-tenue">
        {PERMISOS[vista]} Los permisos se comprueban en el servidor; cambiar el rol o desactivar una cuenta cierra sus sesiones abiertas de inmediato.
      </p>

      {cargando && <Cargando />}
      {error && <ErrorCarga mensaje={error} onReintentar={recargar} />}

      {!cargando && !error && (filtrados.length === 0 ? <SinDatos icono="👤">Ningún usuario coincide con la búsqueda.</SinDatos> : (
        <div className="pagina-contenido booking-results">
          {filtrados.map((u) => {
            const soyYo = yo?.id === u.id;
            return (
              <div key={u.id} className={`booking-result-item ${u.activo ? "" : "inactivo-tarjeta"}`}>
                <h3>{u.nombreCompleto} {soyYo && <small className="texto-tenue">(usted)</small>}</h3>
                <p className="res-insignias">
                  <span className={`badge ${CLASE_ROL[u.rol] || "info"}`}>{u.rolEtiqueta}</span>
                  <span className={`badge ${u.verificado ? "activo" : "mantenimiento"}`}>{u.verificado ? "Verificado" : "Sin verificar"}</span>
                  {!u.activo && <span className="badge inactivo">Desactivado</span>}
                  {u.bloqueado && <span className="badge ocupada">Bloqueado</span>}
                </p>
                <p><strong>Correo:</strong> {u.correo}</p>
                <p><strong>Teléfono:</strong> {u.telefono || "—"}</p>
                <p><strong>Registro:</strong> {fechaCorta(u.fechaRegistro)} · <strong>Último acceso:</strong> {u.ultimoAcceso ? fechaCorta(u.ultimoAcceso) : "—"}</p>
                <div className="usuario-rol">
                  <label htmlFor={`rol-${u.id}`}>Rol</label>
                  <select id={`rol-${u.id}`} value={u.rol} disabled={procesando === u.id || soyYo}
                    onChange={(e) => ejecutar(u, () => usuariosApi.cambiarRol(u.id, e.target.value), `Rol de ${u.nombreCompleto} actualizado a ${ROLES[e.target.value]}.`)}>
                    {Object.entries(ROLES).map(([k, t]) => <option key={k} value={k}>{t}</option>)}
                  </select>
                </div>
                <div className="acciones-tarjeta">
                  {u.rol === "HUESPED" && <button disabled={procesando === u.id} onClick={() => verHistorial(u)}>Historial de estancias</button>}
                  {!soyYo && (
                    <button className={u.activo ? "btn-aviso" : ""} disabled={procesando === u.id}
                      onClick={() => ejecutar(u, () => usuariosApi.cambiarActivo(u.id, !u.activo), `Cuenta ${u.activo ? "desactivada" : "activada"}.`)}>
                      {u.activo ? "Desactivar" : "Activar"}
                    </button>
                  )}
                  {u.bloqueado && (
                    <button disabled={procesando === u.id} onClick={() => ejecutar(u, () => usuariosApi.desbloquear(u.id), "Cuenta desbloqueada.")}>Desbloquear</button>
                  )}
                  {!u.verificado && (
                    <button className="btn-secundario" disabled={procesando === u.id}
                      onClick={() => ejecutar(u, () => usuariosApi.reenviar(u.id), (r) => r.mensaje)}>Reenviar verificación</button>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      ))}

      {/* ---------- historial de estancias ---------- */}
      <Modal abierto={!!historial} titulo={historial ? `Historial · ${(historial.usuario || {}).nombreCompleto}` : ""} onCerrar={() => setHistorial(null)}
        pie={<button onClick={() => setHistorial(null)}>Cerrar</button>}>
        {historial?.cargando ? <Cargando texto="Cargando historial…" /> : historial && (
          <div className="usr-historial">
            <div className="usr-cifras">
              <div><strong>{historial.reservaciones}</strong><span>reservaciones</span></div>
              <div><strong>{historial.estanciasFinalizadas}</strong><span>estancias</span></div>
              <div><strong>{historial.nochesHospedado}</strong><span>noches</span></div>
              <div><strong>{formatoMoneda(historial.totalPagado)}</strong><span>total</span></div>
            </div>
            {historial.historial.length === 0 ? <p className="texto-tenue">Sin reservaciones.</p> : (
              <ul>
                {historial.historial.map((r) => (
                  <li key={r.id}>
                    <div><strong>{r.folio}</strong> · {r.hotel} · hab. {r.numeroHabitacion}<br />
                      <small>{fechaCorta(r.fechaEntrada)} → {fechaCorta(r.fechaSalida)} · {r.noches} {r.noches === 1 ? "noche" : "noches"} · {formatoMoneda(r.total)}</small></div>
                    <div className="usr-insignias"><ReservacionBadge estado={r.estado} /><PagoBadge estado={r.estadoPago} /></div>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
      </Modal>

      {/* ---------- Admin-User Registration ---------- */}
      <Modal abierto={!!alta} titulo="Registrar personal del hotel" onCerrar={() => !guardando && setAlta(null)}
        pie={<>
          <button className="btn-secundario" onClick={() => setAlta(null)} disabled={guardando}>Cancelar</button>
          <button form="form-admin" type="submit" disabled={guardando}>{guardando ? "Registrando…" : "Registrar"}</button>
        </>}>
        {alta && (
          <form id="form-admin" className="edit-room-form usr-alta" onSubmit={registrarAdmin} noValidate>
            {erroresAlta.general && <div className="modal-aviso-error">{erroresAlta.general}</div>}
            <div className="hab-fila">
              <Campo etiqueta="Nombre" error={erroresAlta.nombre}><input {...campoAlta("nombre")} maxLength={80} /></Campo>
              <Campo etiqueta="Apellidos" error={erroresAlta.apellidos}><input {...campoAlta("apellidos")} maxLength={80} /></Campo>
            </div>
            <Campo etiqueta="Rol" error={erroresAlta.rol}>
              <select {...campoAlta("rol")}>
                <option value="RECEPCIONISTA">Recepcionista</option>
                <option value="GERENTE">Gerente</option>
                <option value="ADMIN">Administrador</option>
              </select>
            </Campo>
            <Campo etiqueta="Correo" error={erroresAlta.correo}><input type="email" {...campoAlta("correo")} maxLength={120} /></Campo>
            <Campo etiqueta="Teléfono" requerido={false} error={erroresAlta.telefono}><input {...campoAlta("telefono")} maxLength={20} /></Campo>
            <Campo etiqueta="Contraseña temporal" error={erroresAlta.password} ayuda="Mayúscula, minúscula, número y símbolo (8 a 64).">
              <input type="password" autoComplete="new-password" {...campoAlta("password")} maxLength={64} />
            </Campo>
            <p className="texto-tenue" style={{ fontSize: 13 }}>La cuenta queda verificada. Sus permisos dependen del rol y se comprueban en el servidor.</p>
          </form>
        )}
      </Modal>
    </div>
  );
}
