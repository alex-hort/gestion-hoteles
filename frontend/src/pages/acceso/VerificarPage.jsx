import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { authApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_CORREO } from "../../utils/formato";
import EscenaAcceso, { CampoLujo } from "./EscenaAcceso";

/** Destino del enlace del correo: /verificar?token=... */
export default function VerificarPage() {
  const [params] = useSearchParams();
  const token = params.get("token");
  const [estado, setEstado] = useState({ cargando: true });
  const [correo, setCorreo] = useState("");
  const [reenvio, setReenvio] = useState(null);
  const pedido = useRef(false);

  useEffect(() => {
    if (pedido.current) return; // evita la doble llamada de React.StrictMode (el enlace es de un solo uso)
    pedido.current = true;
    authApi.verificar(token)
      .then((r) => setEstado({ ok: true, mensaje: r.mensaje, correo: r.correo }))
      .catch((e) => { const x = extraerError(e); setEstado({ ok: false, mensaje: x.mensaje, codigo: x.codigo }); });
  }, [token]);

  async function reenviar(e) {
    e.preventDefault();
    if (!REGEX_CORREO.test(correo.trim())) { setReenvio("Escriba un correo válido."); return; }
    try { setReenvio((await authApi.reenviar(correo.trim())).mensaje); }
    catch (err) { setReenvio(extraerError(err).mensaje); }
  }

  return (
    <EscenaAcceso titular={["Bienvenido", "a Hotel", "Paraíso"]}>
      {estado.cargando ? (
        <>
          <h1 className="acceso-titulo">Verificando…</h1>
          <p className="acceso-texto tenue">Estamos confirmando su correo electrónico.</p>
        </>
      ) : estado.ok ? (
        <>
          <div className="acceso-icono ok" aria-hidden="true">✓</div>
          <h1 className="acceso-titulo">Cuenta verificada</h1>
          <div className="acceso-linea" />
          <p className="acceso-texto">{estado.mensaje}</p>
          <Link className="lujo-boton" to={`/acceso?correo=${encodeURIComponent(estado.correo || "")}`}>Iniciar sesión</Link>
        </>
      ) : (
        <>
          <h1 className="acceso-titulo">{estado.codigo === "ENLACE_EXPIRADO" ? "Enlace expirado" : "Enlace no válido"}</h1>
          <div className="acceso-linea" />
          <p className="acceso-texto">{estado.mensaje}</p>
          <form onSubmit={reenviar} noValidate>
            <CampoLujo etiqueta="Correo electrónico">
              <input type="email" value={correo} onChange={(e) => setCorreo(e.target.value)} />
            </CampoLujo>
            {reenvio && <div className="acceso-nota">{reenvio}</div>}
            <button type="submit" className="lujo-boton">Solicitar nuevo enlace</button>
          </form>
          <p className="acceso-alterno"><Link to="/acceso">Ir a iniciar sesión</Link></p>
        </>
      )}
    </EscenaAcceso>
  );
}
