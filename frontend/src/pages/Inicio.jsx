import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { habitacionesApi, hotelesApi, tiposApi } from "../api/servicios";
import { formatoMoneda } from "../utils/formato";
import useCarga from "../utils/useCarga";
import HotelesDisponibles from "../components/HotelesDisponibles";
import BarraReserva from "../components/BarraReserva";
import { ErrorCarga } from "../components/Estados";
import { abrirAsistente } from "../components/asistente/AsistenteFlotante";
import { useSesion, inicioDelRol } from "../auth/Sesion";
import { puedeDictar } from "../components/asistente/voz";

/**
 * Fotografías por tipo de habitación. Para usar fotos propias guárdelas como
 * public/images/tipos/sencilla.jpg, doble.jpg, familiar.jpg, suite.jpg (si no existen se usan las genéricas).
 */
const GENERICAS = ["/images/parrall.jpg", "/images/background.jpg", "/images/bg.jpg"];
const slug = (t) => t.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replace(/[^a-z0-9]+/g, "-");

const SERVICIOS = [
  { titulo: "Frente al mar", texto: "Terrazas y albercas con vista al Pacífico en Acapulco.", icono: <path d="M3 17c2 0 2-1.5 4.5-1.5S9.5 17 12 17s2.5-1.5 4.5-1.5S19 17 21 17M3 21c2 0 2-1.5 4.5-1.5S9.5 21 12 21s2.5-1.5 4.5-1.5S19 21 21 21M12 3v8M8 7l4-4 4 4" /> },
  { titulo: "Concierge con IA", texto: "Un asistente disponible las 24 horas para reservar o resolver dudas.", icono: <path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 15l.8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8z" /> },
  { titulo: "WiFi de alta velocidad", texto: "Conexión gratuita en habitaciones y áreas comunes.", icono: <path d="M2 9a15 15 0 0120 0M5 12.5a10 10 0 0114 0M8.5 16a5 5 0 017 0M12 20h.01" /> },
  { titulo: "Valet parking", texto: "Estacionamiento en el lugar con servicio de valet.", icono: <><rect x="3" y="3" width="18" height="18" rx="2" /><path d="M9 17V7h4a3 3 0 010 6H9" /></> },
  { titulo: "Minibar y room service", texto: "Bebidas, botanas y menú a la habitación cuando lo desee.", icono: <path d="M8 3h8l-1 7a3 3 0 01-6 0zM12 13v8M8 21h8" /> },
  { titulo: "Clima individual", texto: "Aire acondicionado con control en cada habitación.", icono: <><path d="M12 2v20M4.9 4.9l14.2 14.2M2 12h20M4.9 19.1L19.1 4.9" /><circle cx="12" cy="12" r="3" /></> },
];

/** Aparece suavemente al entrar en pantalla. */
function Revelar({ children, className = "", as: Etiqueta = "div", ...resto }) {
  const ref = useRef(null);
  const [visible, setVisible] = useState(false);
  useEffect(() => {
    const el = ref.current;
    if (!el || !("IntersectionObserver" in window)) { setVisible(true); return; }
    const obs = new IntersectionObserver(([e]) => { if (e.isIntersecting) { setVisible(true); obs.disconnect(); } }, { threshold: 0.15 });
    obs.observe(el);
    return () => obs.disconnect();
  }, []);
  return <Etiqueta ref={ref} className={`revelar ${visible ? "visible" : ""} ${className}`} {...resto}>{children}</Etiqueta>;
}

function FotoTipo({ nombre, indice }) {
  const generica = GENERICAS[indice % GENERICAS.length];
  return (
    <img src={`/images/tipos/${slug(nombre)}.jpg`} alt={`Habitación ${nombre}`} loading="lazy"
      onError={(e) => { if (!e.currentTarget.src.endsWith(generica)) e.currentTarget.src = generica; }} />
  );
}

export default function Inicio() {
  const navegar = useNavigate();
  const { autenticado, esPersonal, rol } = useSesion();
  const { datos, error, recargar } = useCarga(async () => {
    const [hoteles, tipos, habitaciones] = await Promise.all([hotelesApi.listar(), tiposApi.listar(), habitacionesApi.listar()]);
    return { hoteles, tipos, habitaciones };
  });

  const hotelesActivos = datos ? datos.hoteles.filter((h) => h.activo) : [];
  const disponibles = datos ? datos.habitaciones.filter((h) => h.estado === "Disponible").length : 0;
  const tipos = datos ? [...datos.tipos].sort((a, b) => Number(a.precioBase) - Number(b.precioBase)) : [];
  const ciudades = [...new Set(hotelesActivos.map((h) => h.ciudad))];

  function verTarifas(b) {
    const q = new URLSearchParams({ entrada: b.entrada, salida: b.salida, adultos: b.adultos, ninos: b.ninos });
    if (b.idHotel) q.set("hotel", b.idHotel);
    navegar(`/alojamiento?${q}`);
  }

  function hablarConConcierge(voz = false) {
    if (autenticado) abrirAsistente("", { voz });
    else navegar("/acceso?siguiente=%2F");
  }

  return (
    <div className="lux">
      {/* ---------------------------------------------------------------- portada */}
      <section className="lux-hero">
        <img src="/images/bg.jpg" alt="Hotel Paraíso, fachada con palmeras" />
        <div className="lux-hero-contenido">
          <span className="lux-sobretitulo">{ciudades.length ? ciudades.join(" · ") : "Acapulco · Ciudad de México"}</span>
          <h1>Hotel Paraíso</h1>
          <p>Hospitalidad frente al mar y en el corazón de la ciudad.</p>
          <div className="lux-hero-botones">
            <Link to="/alojamiento" className="lux-boton claro">Ver habitaciones</Link>
            <a href="#destinos" className="lux-enlace-claro">Descubrir destinos</a>
          </div>
        </div>
        <a href="#bienvenida" className="lux-desplazar" aria-label="Bajar">
          <span />
        </a>
      </section>

      <div className="lux-reserva">
        <BarraReserva hoteles={hotelesActivos} textoBoton="Ver tarifas" onBuscar={verTarifas} flotante />
      </div>

      {error && <div style={{ marginTop: 30 }}><ErrorCarga mensaje={error} onReintentar={recargar} /></div>}

      {/* ---------------------------------------------------------------- bienvenida */}
      <Revelar as="section" className="lux-intro" id="bienvenida">
        <span className="lux-etiqueta">Bienvenido</span>
        <h2>Una estancia que se recuerda</h2>
        <div className="lux-raya" />
        <p>
          Desde la bahía de Acapulco hasta el Paseo de la Reforma, cada Hotel Paraíso combina habitaciones serenas, servicio
          atento y la tranquilidad de reservar en línea con tarifas claras, sin sorpresas.
        </p>
        {datos && (
          <ul className="lux-cifras">
            <li><strong>{hotelesActivos.length}</strong><span>{hotelesActivos.length === 1 ? "Destino" : "Destinos"}</span></li>
            <li><strong>{datos.tipos.length}</strong><span>Categorías de habitación</span></li>
            <li><strong>{disponibles}</strong><span>Disponibles hoy</span></li>
            {tipos[0] && <li><strong>{formatoMoneda(tipos[0].precioBase).replace(".00", "")}</strong><span>Tarifa desde, por noche</span></li>}
          </ul>
        )}
      </Revelar>

      {/* ---------------------------------------------------------------- panel del personal */}
      {esPersonal && datos && (
        <section className="lux-panel">
          <span className="lux-etiqueta">Panel del personal</span>
          <div className="resumen-oscuro">
            <Link to="/hoteles"><div className="numero">{datos.hoteles.length}</div><div className="etiqueta">Hoteles</div><div className="detalle">{hotelesActivos.length} activos</div></Link>
            <Link to="/habitaciones"><div className="numero">{datos.habitaciones.length}</div><div className="etiqueta">Habitaciones</div><div className="detalle">{disponibles} disponibles</div></Link>
            <Link to="/reservaciones"><div className="numero">→</div><div className="etiqueta">Reservaciones</div><div className="detalle">check-in, check-out y cancelaciones</div></Link>
            <Link to={inicioDelRol(rol)}><div className="numero">↗</div><div className="etiqueta">Mi panel</div><div className="detalle">recepción, gerencia o administración</div></Link>
          </div>
        </section>
      )}

      {/* ---------------------------------------------------------------- destinos */}
      <div id="destinos">
        {datos && <HotelesDisponibles hoteles={hotelesActivos} habitaciones={datos.habitaciones} />}
      </div>

      {/* ---------------------------------------------------------------- habitaciones (bloques alternados) */}
      {tipos.length > 0 && (
        <section className="lux-suites">
          <Revelar className="lux-encabezado">
            <span className="lux-etiqueta">Alojamientos</span>
            <h2>Habitaciones y suites</h2>
          </Revelar>
          {tipos.map((t, i) => (
            <Revelar key={t.id} className={`lux-suite ${i % 2 ? "invertida" : ""}`}>
              <figure><FotoTipo nombre={t.nombre} indice={i} /></figure>
              <div className="lux-suite-texto">
                <h3>{t.nombre}</h3>
                <div className="lux-raya" />
                <p>{t.descripcion}</p>
                <ul>
                  <li>Hasta {t.capacidad} {t.capacidad === 1 ? "huésped" : "huéspedes"}</li>
                  <li>Desde <strong>{formatoMoneda(t.precioBase)}</strong> por noche</li>
                </ul>
                <Link to={`/alojamiento?tipo=${t.id}`} className="lux-boton">Ver tarifas</Link>
              </div>
            </Revelar>
          ))}
        </section>
      )}

      {/* ---------------------------------------------------------------- servicios */}
      <section className="lux-servicios">
        <Revelar className="lux-encabezado claro">
          <span className="lux-etiqueta">Servicios</span>
          <h2>Pensado en cada detalle</h2>
        </Revelar>
        <div className="lux-servicios-rejilla">
          {SERVICIOS.map((s, i) => (
            <Revelar key={s.titulo} className="lux-servicio" style={{ transitionDelay: `${(i % 3) * 80}ms` }}>
              <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.1" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{s.icono}</svg>
              <h3>{s.titulo}</h3>
              <p>{s.texto}</p>
            </Revelar>
          ))}
        </div>
      </section>

      {/* ---------------------------------------------------------------- concierge con IA */}
      <section className="lux-concierge">
        <div className="lux-concierge-foto"><img src="/images/background.jpg" alt="Terraza con alberca al atardecer" loading="lazy" /></div>
        <Revelar className="lux-concierge-texto">
          <span className="lux-etiqueta">Concierge digital</span>
          <h2>Reserve conversando</h2>
          <div className="lux-raya izquierda" />
          <p>
            Diga sus fechas y cuántas personas viajan: nuestro asistente revisa la disponibilidad real, le propone la mejor opción
            y registra su reservación al instante, con su folio de confirmación.
          </p>
          <button type="button" className="lux-boton" onClick={() => hablarConConcierge(false)}>
            {autenticado ? "Escribir al concierge" : "Iniciar sesión y conversar"}
          </button>

          {/* asistente de voz: misma estética que la portada */}
          <div className="lux-voz">
            <button type="button" className="lux-voz-boton" onClick={() => hablarConConcierge(true)} disabled={!puedeDictar && autenticado}
              aria-label="Hablar con la asistente por voz">
              <span className="lux-voz-anillo" aria-hidden="true" />
              <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <rect x="9" y="3" width="6" height="11" rx="3" /><path d="M5 11a7 7 0 0014 0M12 18v3" />
              </svg>
            </button>
            <div>
              <strong>Asistente por voz</strong>
              <span>
                {puedeDictar
                  ? "Toque el micrófono y diga, por ejemplo: «Quiero una suite del 20 al 23 de diciembre para dos personas». Le responde una voz femenina en español de México."
                  : "Su navegador no permite dictar por voz; use Chrome, Edge o Safari, o escriba su mensaje."}
              </span>
            </div>
          </div>
        </Revelar>
      </section>

      {/* ---------------------------------------------------------------- cierre */}
      <section className="lux-cierre">
        <img src="/images/parrall.jpg" alt="" aria-hidden="true" />
        <Revelar className="lux-cierre-texto">
          <p className="lux-frase">«Cada estancia, una historia que vale la pena contar.»</p>
          <Link to={autenticado ? "/reservaciones/nueva" : "/registro"} className="lux-boton claro">
            {autenticado ? "Reservar ahora" : "Crear mi cuenta"}
          </Link>
        </Revelar>
      </section>
    </div>
  );
}
