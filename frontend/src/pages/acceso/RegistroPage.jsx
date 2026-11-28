import { useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { authApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_CORREO, REGEX_TELEFONO } from "../../utils/formato";
import { useSesion } from "../../auth/Sesion";
import EscenaAcceso, { CampoLujo } from "./EscenaAcceso";

const VACIO = { nombre: "", apellidos: "", correo: "", telefono: "", password: "", confirmarPassword: "", aceptaTerminos: false };

const REGLAS = [
  { id: "largo", texto: "8 caracteres o más", prueba: (p) => p.length >= 8 },
  { id: "mayus", texto: "Una mayúscula", prueba: (p) => /[A-Z]/.test(p) },
  { id: "minus", texto: "Una minúscula", prueba: (p) => /[a-z]/.test(p) },
  { id: "num", texto: "Un número", prueba: (p) => /\d/.test(p) },
  { id: "simb", texto: "Un símbolo (#, $, !…)", prueba: (p) => /[^A-Za-z0-9]/.test(p) },
];
const NIVELES = ["Muy débil", "Muy débil", "Débil", "Regular", "Casi lista", "Segura"];

function validar(v) {
  const e = {};
  if (!v.nombre.trim()) e.nombre = "El nombre es obligatorio";
  if (!v.apellidos.trim()) e.apellidos = "Los apellidos son obligatorios";
  if (!v.correo.trim()) e.correo = "El correo electrónico es obligatorio";
  else if (!REGEX_CORREO.test(v.correo.trim())) e.correo = "El correo electrónico tiene un formato incorrecto";
  if (v.telefono.trim() && !REGEX_TELEFONO.test(v.telefono.trim())) e.telefono = "El teléfono no es válido (use de 10 a 15 dígitos)";
  if (!v.password) e.password = "La contraseña es obligatoria";
  else if (!REGLAS.every((r) => r.prueba(v.password))) e.password = "La contraseña no cumple los requisitos de seguridad";
  else if (v.password.length > 64) e.password = "La contraseña no puede exceder 64 caracteres";
  if (!v.confirmarPassword) e.confirmarPassword = "Confirme la contraseña";
  else if (v.password !== v.confirmarPassword) e.confirmarPassword = "Las contraseñas no coinciden";
  if (!v.aceptaTerminos) e.aceptaTerminos = "Debe aceptar los términos y el aviso de privacidad";
  return e;
}

/** Registro de huéspedes. La cuenta queda inactiva hasta confirmar el correo. */
export default function RegistroPage() {
  const navegar = useNavigate();
  const { autenticado } = useSesion();
  const [v, setV] = useState(VACIO);
  const [errores, setErrores] = useState({});
  const [error, setError] = useState(null);
  const [enviando, setEnviando] = useState(false);
  const [ver, setVer] = useState(false);

  if (autenticado) return <Navigate to="/" replace />;

  const cambiar = (campo) => (e) => {
    const valor = e.target.type === "checkbox" ? e.target.checked : e.target.value;
    setV((x) => ({ ...x, [campo]: valor }));
    if (errores[campo]) setErrores((x) => ({ ...x, [campo]: undefined }));
  };
  const cumplidas = REGLAS.filter((r) => r.prueba(v.password)).length;

  async function enviar(e) {
    e.preventDefault();
    const locales = validar(v);
    setErrores(locales);
    if (Object.keys(locales).length) { setError("Revise los campos marcados."); return; }
    setEnviando(true); setError(null);
    try {
      const r = await authApi.registrar({ ...v, nombre: v.nombre.trim(), apellidos: v.apellidos.trim(), correo: v.correo.trim(), telefono: v.telefono.trim() });
      navegar(`/verificacion-pendiente?correo=${encodeURIComponent(r.correo)}&enviado=${r.correoEnviado ? 1 : 0}`);
    } catch (err) {
      const { mensaje, errores: delServidor } = extraerError(err);
      setErrores(delServidor); setError(mensaje);
    } finally { setEnviando(false); }
  }

  return (
    <EscenaAcceso titular={["Una cuenta,", "todas sus", "estancias"]} ancho={540}>
      <h1 className="acceso-titulo">Crear cuenta</h1>
      <p className="acceso-subtitulo">Regístrese para reservar en línea, consultar sus estancias y recibir atención personalizada.</p>

      <form onSubmit={enviar} noValidate>
        <div className="lujo-dos">
          <CampoLujo etiqueta="Nombre" error={errores.nombre}>
            <input autoComplete="given-name" value={v.nombre} onChange={cambiar("nombre")} maxLength={80} autoFocus />
          </CampoLujo>
          <CampoLujo etiqueta="Apellidos" error={errores.apellidos}>
            <input autoComplete="family-name" value={v.apellidos} onChange={cambiar("apellidos")} maxLength={80} />
          </CampoLujo>
        </div>
        <CampoLujo etiqueta="Correo electrónico" error={errores.correo} ayuda="Le enviaremos un enlace para confirmarlo.">
          <input type="email" autoComplete="email" value={v.correo} onChange={cambiar("correo")} maxLength={120} />
        </CampoLujo>
        <CampoLujo etiqueta="Teléfono" requerido={false} error={errores.telefono} ayuda="Opcional. También podrá usarlo para iniciar sesión.">
          <input type="tel" autoComplete="tel" value={v.telefono} onChange={cambiar("telefono")} maxLength={20} />
        </CampoLujo>
        <CampoLujo etiqueta="Contraseña" error={errores.password}
          accion={<button type="button" className="lujo-ver" onClick={() => setVer(!ver)}>{ver ? "Ocultar" : "Mostrar"}</button>}>
          <input type={ver ? "text" : "password"} autoComplete="new-password" value={v.password} onChange={cambiar("password")} maxLength={64} />
        </CampoLujo>
        {v.password && (
          <div className="lujo-fuerza">
            <div className="lujo-fuerza-barra"><div className={`n${cumplidas}`} style={{ width: `${(cumplidas / REGLAS.length) * 100}%` }} /></div>
            <span>{NIVELES[cumplidas]}</span>
          </div>
        )}
        <ul className="lujo-reglas">
          {REGLAS.map((r) => <li key={r.id} className={r.prueba(v.password) ? "ok" : ""}>{r.texto}</li>)}
        </ul>
        <CampoLujo etiqueta="Confirmar contraseña" error={errores.confirmarPassword}>
          <input type={ver ? "text" : "password"} autoComplete="new-password" value={v.confirmarPassword} onChange={cambiar("confirmarPassword")} maxLength={64} />
        </CampoLujo>

        <label className={`lujo-check ${errores.aceptaTerminos ? "con-error" : ""}`}>
          <input type="checkbox" checked={v.aceptaTerminos} onChange={cambiar("aceptaTerminos")} />
          <i aria-hidden="true" />Acepto los términos de uso y el aviso de privacidad de Hotel Paraíso
        </label>
        {errores.aceptaTerminos && <div className="lujo-error" style={{ marginTop: -6 }}>{errores.aceptaTerminos}</div>}

        {error && <div className="acceso-nota alerta">{error}</div>}
        <button type="submit" className="lujo-boton" disabled={enviando}>{enviando ? "Creando cuenta…" : "Crear cuenta"}</button>
      </form>

      <p className="acceso-alterno">¿Ya tiene una cuenta? <Link to="/acceso">Inicie sesión</Link></p>
    </EscenaAcceso>
  );
}
