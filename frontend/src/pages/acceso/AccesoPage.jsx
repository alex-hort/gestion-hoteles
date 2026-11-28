import { useEffect, useRef, useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import { authApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_CORREO, REGEX_TELEFONO } from "../../utils/formato";
import { PERSONAL, inicioDelRol, useSesion } from "../../auth/Sesion";
import EscenaAcceso, { CampoLujo } from "./EscenaAcceso";

/** Inicio de sesión en dos pasos (identificador → contraseña), con correo o teléfono. */
export default function AccesoPage() {
  const [params] = useSearchParams();
  const navegar = useNavigate();
  const { autenticado, rol, iniciar, aviso, limpiarAviso } = useSesion();
  const modoAdmin = params.get("modo") === "admin";
  // sin destino: cada rol del personal entra a su panel (admin → dashboard, recepción → cola, gerente → analítica)
  const destino = (r) => params.get("siguiente") || inicioDelRol(r);
  const siguiente = destino(rol);

  const [medio, setMedio] = useState("correo");
  const [paso, setPaso] = useState(1);
  const [identificador, setIdentificador] = useState(params.get("correo") || "");
  const [password, setPassword] = useState("");
  const [ver, setVer] = useState(false);
  const [recordarme, setRecordarme] = useState(false);
  const [error, setError] = useState(null);
  const [codigo, setCodigo] = useState(null);
  const [enviando, setEnviando] = useState(false);
  const [reenvio, setReenvio] = useState(null);
  const campoPassword = useRef(null);

  useEffect(() => { if (paso === 2) campoPassword.current?.focus(); }, [paso]);

  if (autenticado) return <Navigate to={siguiente} replace />;

  const valido = medio === "correo" ? REGEX_CORREO.test(identificador.trim()) : REGEX_TELEFONO.test(identificador.trim());

  function continuar(e) {
    e.preventDefault();
    if (!identificador.trim()) { setError(medio === "correo" ? "Escriba su correo electrónico." : "Escriba su teléfono."); return; }
    if (!valido) { setError(medio === "correo" ? "El correo electrónico no tiene un formato válido." : "El teléfono debe tener de 10 a 15 dígitos."); return; }
    setError(null);
    setPaso(2);
  }

  async function entrar(e) {
    e.preventDefault();
    if (!password) { setError("Escriba su contraseña."); return; }
    setEnviando(true); setError(null); setCodigo(null); setReenvio(null); limpiarAviso();
    try {
      const r = await authApi.login(identificador.trim(), password, recordarme);
      if (modoAdmin && !PERSONAL.includes(r.usuario?.rol)) {
        // la cuenta existe pero no administra: se cierra en el servidor esa sesión y no se guarda
        try { await authApi.logoutCon(r.token); } catch { /* nada */ }
        setPassword("");
        setError("Esa cuenta no es del personal del hotel. Entre como huésped o pida a un administrador que le asigne un rol.");
        return;
      }
      iniciar(r, recordarme);
      navegar(destino(r.usuario?.rol), { replace: true });
    } catch (err) {
      const { mensaje, codigo: c } = extraerError(err);
      setError(mensaje); setCodigo(c); setPassword("");
    } finally { setEnviando(false); }
  }

  async function reenviar() {
    try { setReenvio((await authApi.reenviar(identificador.trim())).mensaje); }
    catch (err) { setReenvio(extraerError(err).mensaje); }
  }

  return (
    <EscenaAcceso>
      <div className="acceso-modo" role="tablist" aria-label="Tipo de acceso">
        <Link role="tab" aria-selected={!modoAdmin} className={!modoAdmin ? "on" : ""} to="/acceso" replace>Huésped</Link>
        <Link role="tab" aria-selected={modoAdmin} className={modoAdmin ? "on" : ""} to="/acceso?modo=admin" replace>Personal</Link>
      </div>
      <h1 className="acceso-titulo">{modoAdmin ? "Acceso del personal" : "Iniciar sesión"}</h1>
      <p className="acceso-subtitulo">
        {modoAdmin
          ? "Administración, recepción y gerencia: cada rol entra a su propio panel."
          : "Consulte y administre sus reservaciones y preferencias de estancia."}
      </p>

      {params.get("salida") && !error && <div className="acceso-nota">Cerró sesión correctamente. Le esperamos pronto.</div>}
      {aviso && !error && <div className="acceso-nota alerta">{aviso}</div>}
      {params.get("siguiente") && !aviso && !error && paso === 1 && (
        <div className="acceso-nota">Inicie sesión para continuar con su reservación.</div>
      )}

      {paso === 1 ? (
        <form onSubmit={continuar} noValidate>
          <div className="lujo-radios" role="radiogroup" aria-label="Iniciar sesión con">
            {[["correo", "Correo electrónico"], ["telefono", "Teléfono"]].map(([v, t]) => (
              <label key={v} className={medio === v ? "on" : ""}>
                <input type="radio" name="medio" value={v} checked={medio === v}
                  onChange={() => { setMedio(v); setIdentificador(""); setError(null); }} />
                <i aria-hidden="true" />{t}
              </label>
            ))}
          </div>
          <CampoLujo etiqueta={medio === "correo" ? "Correo electrónico" : "Teléfono"} error={error}>
            <input type={medio === "correo" ? "email" : "tel"} autoComplete={medio === "correo" ? "email" : "tel"} autoFocus
              value={identificador} onChange={(e) => { setIdentificador(e.target.value); setError(null); }}
              placeholder={medio === "correo" ? "nombre@correo.com" : "722 123 4567"} />
          </CampoLujo>
          <button type="submit" className={`lujo-boton ${valido ? "" : "apagado"}`}>Siguiente</button>
        </form>
      ) : (
        <form onSubmit={entrar} noValidate>
          <div className="acceso-identidad">
            <span>{identificador}</span>
            <button type="button" className="lujo-enlace" onClick={() => { setPaso(1); setError(null); setCodigo(null); setPassword(""); }}>Cambiar</button>
          </div>
          <CampoLujo etiqueta="Contraseña" error={codigo === "CUENTA_NO_VERIFICADA" ? null : error}
            accion={<button type="button" className="lujo-ver" onClick={() => setVer(!ver)}>{ver ? "Ocultar" : "Mostrar"}</button>}>
            <input ref={campoPassword} type={ver ? "text" : "password"} autoComplete="current-password" value={password}
              onChange={(e) => { setPassword(e.target.value); setError(null); }} />
          </CampoLujo>
          <label className="lujo-check">
            <input type="checkbox" checked={recordarme} onChange={(e) => setRecordarme(e.target.checked)} />
            <i aria-hidden="true" />Mantener la sesión iniciada en este dispositivo
          </label>

          {codigo === "CUENTA_NO_VERIFICADA" && (
            <div className="acceso-nota alerta">
              {error}
              {medio === "correo" && (
                <div style={{ marginTop: 10 }}>
                  {reenvio ? <em>{reenvio}</em> : <button type="button" className="lujo-enlace" onClick={reenviar}>Reenviar enlace de verificación</button>}
                </div>
              )}
            </div>
          )}

          <button type="submit" className="lujo-boton" disabled={enviando}>{enviando ? "Verificando…" : modoAdmin ? "Entrar al panel" : "Iniciar sesión"}</button>
          <p className="acceso-texto tenue acceso-aviso-correo">Por su seguridad, le enviaremos un aviso a su correo cada vez que inicie sesión.</p>
        </form>
      )}

      {modoAdmin ? (
        <p className="acceso-alterno">¿Es huésped? <Link to="/acceso">Inicie sesión aquí</Link></p>
      ) : (
      <p className="acceso-alterno">¿No tiene una cuenta? <Link to={`/registro${params.get("siguiente") ? `?siguiente=${encodeURIComponent(siguiente)}` : ""}`}>Regístrese</Link></p>
      )}
    </EscenaAcceso>
  );
}
