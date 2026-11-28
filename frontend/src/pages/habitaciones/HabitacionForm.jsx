import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { habitacionesApi, hotelesApi, tiposApi, urlImagen } from "../../api/servicios";
import { extraerError } from "../../api/cliente";
import { ESTADOS, formatoMoneda } from "../../utils/formato";
import { useNotificar } from "../../components/Notificaciones";
import Campo from "../../components/Campo";
import { Cargando, ErrorCarga } from "../../components/Estados";

const VACIO = { idHotel: "", idTipo: "", numero: "", piso: "", estado: "Disponible", precioNoche: "", capacidad: "", descripcion: "" };
const TIPOS_IMAGEN = ["image/jpeg", "image/png", "image/webp"];
const MAX_BYTES = 5 * 1024 * 1024;

function validar(v, archivo) {
  const e = {};
  if (!v.idHotel) e.idHotel = "Debe seleccionar un hotel";
  if (!v.idTipo) e.idTipo = "Debe seleccionar un tipo de habitación";
  if (!v.numero.trim()) e.numero = "El número de habitación es obligatorio";
  if (v.piso === "") e.piso = "El piso es obligatorio";
  else if (!Number.isInteger(Number(v.piso)) || Number(v.piso) < 0 || Number(v.piso) > 100) e.piso = "El piso no es válido (use un entero entre 0 y 100)";
  if (!ESTADOS.includes(v.estado)) e.estado = "Estado no permitido";
  if (v.precioNoche !== "" && (Number.isNaN(Number(v.precioNoche)) || Number(v.precioNoche) < 0)) e.precioNoche = "El precio no puede ser negativo";
  if (v.capacidad !== "" && (!Number.isInteger(Number(v.capacidad)) || Number(v.capacidad) < 1 || Number(v.capacidad) > 20)) e.capacidad = "Use un entero de 1 a 20";
  if (v.descripcion.length > 500) e.descripcion = "Máximo 500 caracteres";
  if (archivo && !TIPOS_IMAGEN.includes(archivo.type)) e.archivo = "Use una imagen JPG, PNG o WEBP";
  else if (archivo && archivo.size > MAX_BYTES) e.archivo = "La imagen no puede pesar más de 5 MB";
  return e;
}

/**
 * Add Room / Edit Room (solo ADMIN): hotel, tipo, número, piso, estado y —opcionales— precio, capacidad y descripción propios
 * (si se dejan vacíos se usan los del tipo) más la fotografía.
 */
export default function HabitacionForm() {
  const { id } = useParams();
  const editando = Boolean(id);
  const navegar = useNavigate();
  const notificar = useNotificar();
  const entradaArchivo = useRef(null);

  const [hoteles, setHoteles] = useState([]);
  const [tipos, setTipos] = useState([]);
  const [valores, setValores] = useState(VACIO);
  const [errores, setErrores] = useState({});
  const [cargando, setCargando] = useState(true);
  const [errorCarga, setErrorCarga] = useState(null);
  const [guardando, setGuardando] = useState(false);
  const [fotoActual, setFotoActual] = useState(null);
  const [archivo, setArchivo] = useState(null);
  const [vistaPrevia, setVistaPrevia] = useState(null);
  const [quitarFoto, setQuitarFoto] = useState(false);

  useEffect(() => {
    async function cargar() {
      try {
        const [hs, ts] = await Promise.all([hotelesApi.listar(), tiposApi.listar()]);
        setHoteles(hs);
        setTipos(ts);
        if (editando) {
          const h = await habitacionesApi.obtener(id);
          setValores({
            idHotel: String(h.idHotel), idTipo: String(h.idTipo), numero: h.numero, piso: String(h.piso), estado: h.estado,
            precioNoche: h.precioPersonalizado ?? "", capacidad: h.capacidadPersonalizada ?? "", descripcion: h.descripcionPersonalizada ?? "",
          });
          setFotoActual(urlImagen(h.imagenUrl));
        }
      } catch (e) {
        setErrorCarga(extraerError(e).mensaje);
      } finally {
        setCargando(false);
      }
    }
    cargar();
  }, [id, editando]);

  useEffect(() => () => { if (vistaPrevia) URL.revokeObjectURL(vistaPrevia); }, [vistaPrevia]);

  const cambiar = (campo) => (e) => {
    setValores((v) => ({ ...v, [campo]: e.target.value }));
    if (errores[campo]) setErrores((x) => ({ ...x, [campo]: undefined }));
  };
  const cls = (campo) => (errores[campo] ? "input-error" : "");

  function elegirArchivo(f) {
    if (!f) return;
    setArchivo(f);
    setQuitarFoto(false);
    setVistaPrevia(URL.createObjectURL(f));
    setErrores((x) => ({ ...x, archivo: validar(VACIO, f).archivo }));
  }

  async function guardar(e) {
    e.preventDefault();
    const locales = validar(valores, archivo);
    if (Object.keys(locales).length > 0) {
      setErrores(locales);
      notificar("error", "Hay datos incompletos o inválidos. Revise el formulario.");
      return;
    }
    setGuardando(true);
    try {
      const cuerpo = {
        idHotel: Number(valores.idHotel), idTipo: Number(valores.idTipo), numero: valores.numero.trim(), piso: Number(valores.piso),
        estado: valores.estado,
        precioNoche: valores.precioNoche === "" ? null : Number(valores.precioNoche),
        capacidad: valores.capacidad === "" ? null : Number(valores.capacidad),
        descripcion: valores.descripcion.trim() || null,
      };
      const h = editando ? await habitacionesApi.actualizar(id, cuerpo) : await habitacionesApi.crear(cuerpo);
      if (archivo) await habitacionesApi.subirImagen(h.id, archivo);
      else if (quitarFoto && fotoActual) await habitacionesApi.quitarImagen(h.id);
      notificar("exito", editando ? "Habitación actualizada correctamente." : "Habitación registrada correctamente.");
      navegar("/habitaciones");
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

  const tipo = tipos.find((t) => String(t.id) === valores.idTipo);
  const foto = vistaPrevia || (!quitarFoto && fotoActual);

  return (
    <div className="edit-room-container">
      <h2>{editando ? "Modificar habitación" : "Nueva habitación"}</h2>
      <form className="edit-room-form" onSubmit={guardar} noValidate>
        <Campo etiqueta="Hotel" error={errores.idHotel}>
          <select className={cls("idHotel")} value={valores.idHotel} onChange={cambiar("idHotel")}>
            <option value="">— Seleccione un hotel —</option>
            {hoteles.map((h) => (
              <option key={h.id} value={h.id} disabled={!h.activo && String(h.id) !== valores.idHotel}>
                {h.nombre}{!h.activo ? " (inactivo)" : ""}
              </option>
            ))}
          </select>
        </Campo>
        <Campo etiqueta="Tipo de habitación" error={errores.idTipo}
          ayuda={tipo ? `Del tipo: capacidad ${tipo.capacidad} · ${formatoMoneda(tipo.precioBase)} por noche` : null}>
          <select className={cls("idTipo")} value={valores.idTipo} onChange={cambiar("idTipo")}>
            <option value="">— Seleccione un tipo —</option>
            {tipos.map((t) => <option key={t.id} value={t.id}>{t.nombre}</option>)}
          </select>
        </Campo>
        <div className="hab-fila">
          <Campo etiqueta="Número de habitación" error={errores.numero} ayuda="Puede repetirse en otro hotel, no dentro del mismo.">
            <input className={cls("numero")} value={valores.numero} onChange={cambiar("numero")} maxLength={10} placeholder="Ej.: 101" />
          </Campo>
          <Campo etiqueta="Piso" error={errores.piso}>
            <input type="number" min="0" max="100" step="1" className={cls("piso")} value={valores.piso} onChange={cambiar("piso")} />
          </Campo>
          <Campo etiqueta="Estado" error={errores.estado}>
            <select className={cls("estado")} value={valores.estado} onChange={cambiar("estado")}>
              {ESTADOS.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
          </Campo>
        </div>

        <fieldset className="hab-personal">
          <legend>Tarifa y descripción de esta habitación</legend>
          <div className="hab-fila">
            <Campo etiqueta="Precio por noche (MXN)" requerido={false} error={errores.precioNoche}
              ayuda={tipo ? `Vacío = ${formatoMoneda(tipo.precioBase)} del tipo` : "Vacío = el del tipo"}>
              <input type="number" min="0" step="0.01" className={cls("precioNoche")} value={valores.precioNoche} onChange={cambiar("precioNoche")} placeholder={tipo ? String(tipo.precioBase) : ""} />
            </Campo>
            <Campo etiqueta="Capacidad (personas)" requerido={false} error={errores.capacidad}
              ayuda={tipo ? `Vacío = ${tipo.capacidad} del tipo` : "Vacío = la del tipo"}>
              <input type="number" min="1" max="20" step="1" className={cls("capacidad")} value={valores.capacidad} onChange={cambiar("capacidad")} placeholder={tipo ? String(tipo.capacidad) : ""} />
            </Campo>
          </div>
          <Campo etiqueta="Descripción" requerido={false} error={errores.descripcion} ayuda={`${valores.descripcion.length}/500 · vacío = la del tipo`}>
            <textarea className={cls("descripcion")} value={valores.descripcion} onChange={cambiar("descripcion")} maxLength={500} rows={3}
              placeholder={tipo?.descripcion || "Vista, camas, amenidades…"} />
          </Campo>
        </fieldset>

        <div className="form-group">
          <label>Fotografía</label>
          <div className={`hab-foto ${errores.archivo ? "con-error" : ""}`}
            onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); elegirArchivo(e.dataTransfer.files?.[0]); }}>
            {foto ? <img src={foto} alt="Vista previa de la habitación" /> : <span className="hab-foto-vacia">Sin fotografía (se usa una genérica)</span>}
            <div className="hab-foto-acciones">
              <button type="button" onClick={() => entradaArchivo.current?.click()}>{foto ? "Cambiar imagen" : "Subir imagen"}</button>
              {foto && <button type="button" className="btn-secundario" onClick={() => { setArchivo(null); setVistaPrevia(null); setQuitarFoto(true); }}>Quitar</button>}
              <small>JPG, PNG o WEBP · máx. 5 MB · también puede arrastrarla aquí</small>
            </div>
            <input ref={entradaArchivo} type="file" accept="image/jpeg,image/png,image/webp" hidden onChange={(e) => elegirArchivo(e.target.files?.[0])} />
          </div>
          {errores.archivo && <div className="campo-error">{errores.archivo}</div>}
        </div>

        <div className="form-actions">
          <button type="submit" className="update-button" disabled={guardando} style={{ width: "calc(50% - 10px)" }}>
            {guardando ? "Guardando…" : editando ? "Guardar cambios" : "Registrar habitación"}
          </button>
          <Link to="/habitaciones" className="cancel-button">Cancelar</Link>
        </div>
      </form>
    </div>
  );
}
