import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { authApi } from "../../api/servicios";
import { borrarSesion, extraerError } from "../../api/cliente";
import EscenaAcceso from "./EscenaAcceso";

/**
 * Destino del botón «No fui yo» del correo de aviso de inicio de sesión: /seguridad/cerrar-sesiones?token=...
 * Pide confirmar con un clic (así los filtros de correo que abren enlaces no cierran sesiones por accidente).
 */
export default function CerrarSesionesPage() {
  const [params] = useSearchParams();
  const [estado, setEstado] = useState(null);
  const [enviando, setEnviando] = useState(false);

  async function confirmar() {
    setEnviando(true);
    try {
      const r = await authApi.cerrarSesiones(params.get("token"));
      borrarSesion();
      setEstado({ ok: true, mensaje: r.mensaje });
    } catch (e) {
      setEstado({ ok: false, mensaje: extraerError(e).mensaje });
    } finally {
      setEnviando(false);
    }
  }

  return (
    <EscenaAcceso titular={["Su cuenta", "siempre", "protegida"]}>
      {!estado ? (
        <>
          <h1 className="acceso-titulo">¿No fue usted?</h1>
          <div className="acceso-linea" />
          <p className="acceso-texto">Cerraremos <strong>todas</strong> las sesiones abiertas de su cuenta, en cualquier dispositivo. Después,
            inicie sesión de nuevo y cambie su contraseña.</p>
          <button type="button" className="lujo-boton" disabled={enviando} onClick={confirmar}>
            {enviando ? "Cerrando sesiones…" : "Cerrar todas mis sesiones"}
          </button>
          <p className="acceso-alterno"><Link to="/">Fui yo, volver al inicio</Link></p>
        </>
      ) : (
        <>
          {estado.ok && <div className="acceso-icono ok" aria-hidden="true">✓</div>}
          <h1 className="acceso-titulo">{estado.ok ? "Sesiones cerradas" : "Enlace no válido"}</h1>
          <div className="acceso-linea" />
          <p className="acceso-texto">{estado.mensaje}</p>
          <Link className="lujo-boton" to="/acceso">Iniciar sesión</Link>
        </>
      )}
    </EscenaAcceso>
  );
}
