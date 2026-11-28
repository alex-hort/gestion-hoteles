import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { tiposApi } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { formatoMoneda } from "../../utils/formato";
import { useNotificar } from "../../components/Notificaciones";
import Campo from "../../components/Campo";
import { Cargando, ErrorCarga } from "../../components/Estados";

const VACIO = { nombre: "", capacidad: "", descripcion: "", precioBase: "" };

function validar(v) {
  const e = {};
  if (!v.nombre.trim()) e.nombre = "El nombre del tipo de habitación es obligatorio";
  if (v.capacidad === "") e.capacidad = "La capacidad es obligatoria";
  else if (!Number.isInteger(Number(v.capacidad)) || Number(v.capacidad) <= 0) e.capacidad = "La capacidad debe ser mayor que cero";
  if (!v.descripcion.trim()) e.descripcion = "La descripción es obligatoria";
  if (v.precioBase === "") e.precioBase = "El precio base es obligatorio";
  else if (Number(v.precioBase) < 0) e.precioBase = "El precio base no puede ser negativo";
  return e;
}

export default function TipoForm() {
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
    tiposApi
      .obtener(id)
      .then((t) => setValores({ nombre: t.nombre, capacidad: String(t.capacidad), descripcion: t.descripcion, precioBase: String(t.precioBase) }))
      .catch((e) => setErrorCarga(extraerError(e).mensaje))
      .finally(() => setCargando(false));
  }, [id, editando]);

  const cambiar = (campo) => (e) => {
    setValores((v) => ({ ...v, [campo]: e.target.value }));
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
      const cuerpo = { nombre: valores.nombre.trim(), capacidad: Number(valores.capacidad), descripcion: valores.descripcion.trim(), precioBase: Number(valores.precioBase) };
      if (editando) await tiposApi.actualizar(id, cuerpo);
      else await tiposApi.crear(cuerpo);
      notificar("exito", editando ? "Tipo de habitación actualizado correctamente." : "Tipo de habitación registrado correctamente.");
      navegar("/tipos-habitacion");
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
      <h2>{editando ? "Modificar tipo de habitación" : "Nuevo tipo de habitación"}</h2>
      <form className="edit-room-form" onSubmit={guardar} noValidate>
        <Campo etiqueta="Nombre" error={errores.nombre}>
          <input className={cls("nombre")} value={valores.nombre} onChange={cambiar("nombre")} maxLength={80} placeholder="Ej.: Suite" />
        </Campo>
        <Campo etiqueta="Capacidad (personas)" error={errores.capacidad}>
          <input type="number" min="1" step="1" className={cls("capacidad")} value={valores.capacidad} onChange={cambiar("capacidad")} />
        </Campo>
        <Campo etiqueta="Precio base (MXN)" error={errores.precioBase}
          ayuda={valores.precioBase !== "" && !Number.isNaN(Number(valores.precioBase)) ? formatoMoneda(valores.precioBase) : null}>
          <input type="number" min="0" step="0.01" className={cls("precioBase")} value={valores.precioBase} onChange={cambiar("precioBase")} />
        </Campo>
        <Campo etiqueta="Descripción" error={errores.descripcion}>
          <textarea className={cls("descripcion")} value={valores.descripcion} onChange={cambiar("descripcion")} maxLength={500} />
        </Campo>
        <div className="form-actions">
          <button type="submit" className="update-button" disabled={guardando} style={{ width: "calc(50% - 10px)" }}>
            {guardando ? "Guardando…" : editando ? "Guardar cambios" : "Registrar tipo"}
          </button>
          <Link to="/tipos-habitacion" className="cancel-button">Cancelar</Link>
        </div>
      </form>
    </div>
  );
}
