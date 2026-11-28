import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { hotelesApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { REGEX_CORREO, REGEX_TELEFONO } from "../../utils/formato";
import { useNotificar } from "../../components/Notificaciones";
import Campo from "../../components/Campo";
import { Cargando, ErrorCarga } from "../../components/Estados";

const VACIO = { nombre: "", direccion: "", ciudad: "", telefono: "", correo: "", activo: true };

function validar(v) {
  const e = {};
  if (!v.nombre.trim()) e.nombre = "El nombre del hotel es obligatorio";
  if (!v.direccion.trim()) e.direccion = "La dirección es obligatoria";
  if (!v.ciudad.trim()) e.ciudad = "La ciudad es obligatoria";
  if (!v.telefono.trim()) e.telefono = "El teléfono es obligatorio";
  else if (!REGEX_TELEFONO.test(v.telefono.trim())) e.telefono = "El teléfono no es válido (use de 10 a 15 dígitos)";
  if (!v.correo.trim()) e.correo = "El correo electrónico es obligatorio";
  else if (!REGEX_CORREO.test(v.correo.trim())) e.correo = "El correo electrónico tiene un formato incorrecto";
  return e;
}

export default function HotelForm() {
  const { id } = useParams();
  const editando = Boolean(id);
  const navegar = useNavigate();
  const notificar = useNotificar();

  const [valores, setValores] = useState(VACIO);
  const [errores, setErrores] = useState({});
  const [cargando, setCargando] = useState(editando);
  const [errorCarga, setErrorCarga] = useState(null);
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    if (!editando) return;
    hotelesApi
      .obtener(id)
      .then((h) => setValores({ nombre: h.nombre, direccion: h.direccion, ciudad: h.ciudad, telefono: h.telefono, correo: h.correo, activo: h.activo }))
      .catch((e) => setErrorCarga(extraerError(e).mensaje))
      .finally(() => setCargando(false));
  }, [id, editando]);

  const cambiar = (campo) => (e) => {
    const valor = e.target.type === "checkbox" ? e.target.checked : e.target.value;
    setValores((v) => ({ ...v, [campo]: valor }));
    if (errores[campo]) setErrores((x) => ({ ...x, [campo]: undefined }));
  };
  const cls = (campo) => (errores[campo] ? "input-error" : "");

  async function guardar(e) {
    e.preventDefault();
    const locales = validar(valores);
    if (Object.keys(locales).length > 0) {
      setErrores(locales);
      notificar("error", "Hay datos incompletos o inválidos. Revise el formulario.");
      return;
    }
    setGuardando(true);
    try {
      const cuerpo = { ...valores, nombre: valores.nombre.trim(), direccion: valores.direccion.trim(), ciudad: valores.ciudad.trim(), telefono: valores.telefono.trim(), correo: valores.correo.trim() };
      if (editando) await hotelesApi.actualizar(id, cuerpo);
      else await hotelesApi.crear(cuerpo);
      notificar("exito", editando ? "Hotel actualizado correctamente." : "Hotel registrado correctamente.");
      navegar("/hoteles");
    } catch (err) {
      const { mensaje, errores: delServidor } = extraerError(err);
      setErrores(delServidor);
      notificar("error", mensaje);
    } finally {
      setGuardando(false);
    }
  }

  if (cargando) return <Cargando />;
  if (errorCarga) return <ErrorCarga mensaje={errorCarga} />;

  return (
    <div className="edit-room-container">
      <h2>{editando ? "Modificar hotel" : "Nuevo hotel"}</h2>
      <form className="edit-room-form" onSubmit={guardar} noValidate>
        <Campo etiqueta="Nombre" error={errores.nombre}>
          <input className={cls("nombre")} value={valores.nombre} onChange={cambiar("nombre")} maxLength={120} />
        </Campo>
        <Campo etiqueta="Ciudad" error={errores.ciudad}>
          <input className={cls("ciudad")} value={valores.ciudad} onChange={cambiar("ciudad")} maxLength={100} />
        </Campo>
        <Campo etiqueta="Dirección" error={errores.direccion}>
          <input className={cls("direccion")} value={valores.direccion} onChange={cambiar("direccion")} maxLength={200} />
        </Campo>
        <Campo etiqueta="Teléfono" error={errores.telefono} ayuda="De 10 a 15 dígitos. Ej.: 7221234567">
          <input className={cls("telefono")} value={valores.telefono} onChange={cambiar("telefono")} maxLength={20} />
        </Campo>
        <Campo etiqueta="Correo electrónico" error={errores.correo}>
          <input type="email" className={cls("correo")} value={valores.correo} onChange={cambiar("correo")} maxLength={120} />
        </Campo>
        <div className="form-group form-check">
          <input type="checkbox" id="activo" checked={valores.activo} onChange={cambiar("activo")} />
          <label htmlFor="activo" style={{ display: "inline", margin: 0 }}>Hotel activo (disponible para operar)</label>
        </div>
        <div className="form-actions">
          <button type="submit" className="update-button" disabled={guardando} style={{ width: "calc(50% - 10px)" }}>
            {guardando ? "Guardando…" : editando ? "Guardar cambios" : "Registrar hotel"}
          </button>
          <Link to="/hoteles" className="cancel-button">Cancelar</Link>
        </div>
      </form>
    </div>
  );
}
