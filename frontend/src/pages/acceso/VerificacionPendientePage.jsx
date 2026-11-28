import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { authApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import EscenaAcceso from "./EscenaAcceso";

/** Después del registro: indica que revise su correo y permite pedir otro enlace. */
export default function VerificacionPendientePage() {
  const [params] = useSearchParams();
  const correo = params.get("correo") || "";
  const enviado = params.get("enviado") !== "0";
  const [mensaje, setMensaje] = useState(null);
  const [enviando, setEnviando] = useState(false);

  async function reenviar() {
    setEnviando(true);
    try { setMensaje((await authApi.reenviar(correo)).mensaje); }
    catch (e) { setMensaje(extraerError(e).mensaje); }
    finally { setEnviando(false); }
  }

  return (
    <EscenaAcceso titular={["Un último", "paso para", "comenzar"]}>
      <div className="acceso-icono" aria-hidden="true">
        <svg width="56" height="56" viewBox="0 0 56 56" fill="none" stroke="currentColor" strokeWidth="1.2">
          <rect x="6" y="13" width="44" height="30" /><path d="M6 13l22 17 22-17" />
        </svg>
      </div>
      <h1 className="acceso-titulo">Revise su correo</h1>
      <div className="acceso-linea" />
      <p className="acceso-texto">
        {enviado
          ? <>Enviamos un enlace de confirmación a <strong>{correo}</strong>. Ábralo para activar su cuenta; es válido durante 24 horas.</>
          : <>Su cuenta para <strong>{correo}</strong> fue creada, pero el correo no pudo enviarse en este momento. Solicite un nuevo enlace.</>}
      </p>
      <p className="acceso-texto tenue">Hasta confirmar su correo no podrá iniciar sesión. Revise también la carpeta de spam.</p>
      {mensaje && <div className="acceso-nota">{mensaje}</div>}
      <button type="button" className="lujo-boton secundario" onClick={reenviar} disabled={enviando || !correo}>
        {enviando ? "Enviando…" : "Reenviar enlace"}
      </button>
      <p className="acceso-alterno"><Link to={`/acceso?correo=${encodeURIComponent(correo)}`}>Volver a iniciar sesión</Link></p>
    </EscenaAcceso>
  );
}
