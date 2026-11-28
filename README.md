# 🏨 Sistema de Gestión de Hoteles — Proyecto 04 (CRUD de primeras tablas)

Aplicación web para administrar una cadena hotelera: **hoteles**, **tipos de habitación** y **habitaciones**, más las **consultas** pedidas en la práctica.
Misma pila que el proyecto de ejemplo `HBS-react-spring`: **Spring Boot 3.4 + Spring Data JPA + MySQL** en el backend y **React** en el frontend (con el mismo diseño visual del original), pero con el modelo de datos y todos los textos en español.

```
gestion-hoteles/
├── backend/    API REST (Java 21, Spring Boot, JPA, validaciones, pruebas)
├── frontend/   Interfaz en React + Vite, con el mismo diseño del proyecto HBS-react-spring (traducido al español)
└── database/   script.sql (tablas, datos de ejemplo y las 3 consultas SQL)
```

## 1. Cómo ejecutarlo

Requisitos: **Java 21**, **Maven 3.9+**, **Node 18+** y **MySQL 8** (o usar el perfil H2 sin instalar nada).

### Backend (puerto 9090)
```bash
cd backend
# Opción A: MySQL (crea la base hoteles_db automáticamente)
#   Usuario/contraseña por defecto: root / 12345678  → cámbialos con variables de entorno:
#   DB_USER, DB_PASSWORD  (o edita src/main/resources/application.properties)
mvn spring-boot:run

# Opción B: sin MySQL, base H2 guardada en archivo (backend/data); los datos se conservan
mvn spring-boot:run -Dspring-boot.run.profiles=h2
```
Al primer arranque se cargan **datos de ejemplo** (Hotel Paraíso, Hotel Paraíso Ejecutivo y un hotel inactivo). Para desactivarlo: `app.cargar-datos-demo=false`.

### Frontend (puerto 5173)
```bash
cd frontend
npm install
npm run dev        # abre http://localhost:5173
```
Si el backend corre en otra dirección, copia `.env.example` a `.env` y cambia `VITE_API_URL`.

### Pruebas del backend
```bash
cd backend && mvn test      # pruebas de integración de las reglas de negocio (H2 en memoria)
```

## 2. Modelo de base de datos

```
HOTEL (1) ───────< HABITACION >─────── (1) TIPO_HABITACION
  id_hotel PK         id_habitacion PK        id_tipo PK
  nombre              id_hotel FK             nombre (único)
  direccion           id_tipo  FK             capacidad  (> 0)
  ciudad              numero                  descripcion
  telefono            piso                    precio_base (≥ 0)
  correo              estado
  activo              UNIQUE(id_hotel, numero)
```
`estado` solo admite **Disponible**, **Ocupada** o **Mantenimiento**. El script completo está en `database/script.sql`.

## 3. API REST

| Recurso | Endpoints |
|---|---|
| Hoteles | `GET/POST /api/hoteles` · `GET/PUT/DELETE /api/hoteles/{id}` · `PATCH /api/hoteles/{id}/activo?valor=true\|false` |
| Tipos de habitación | `GET/POST /api/tipos-habitacion` · `GET/PUT/DELETE /api/tipos-habitacion/{id}` |
| Habitaciones | `GET/POST /api/habitaciones` · `GET/PUT/DELETE /api/habitaciones/{id}` |
| Consulta 4 | `GET /api/consultas/habitaciones-disponibles?idHotel=&idTipo=&capacidad=` |
| Consulta 5 | `GET /api/consultas/habitaciones-por-hotel-y-tipo` |
| Opcional | `GET /api/consultas/disponibles-por-hotel` |

Códigos: `201` creado · `204` eliminado · `400` datos inválidos (con mensaje por campo) · `404` no existe · `409` regla de negocio · `503` falla de base de datos.
Formato de error: `{ "fecha", "estado", "error", "mensaje", "errores": { "campo": "mensaje" } }`.

## 4. Trazabilidad: historia de usuario → regla → implementación

| # | Historia | Reglas de negocio principales | Dónde está |
|---|---|---|---|
| 1 | CRUD de hoteles (administrador) | id único autogenerado · correo válido · hotel inactivo no opera · **no se elimina un hotel con habitaciones** (se marca inactivo) | `HotelService`, `HotelRequest`, `HotelesPage`, `HotelForm` |
| 2 | CRUD de tipos de habitación | capacidad > 0 · precio ≥ 0 y obligatorio · **no se elimina un tipo en uso** | `TipoHabitacionService`, `TipoHabitacionRequest`, `TiposPage`, `TipoForm` |
| 3 | CRUD de habitaciones | hotel y tipo existentes · **número repetible entre hoteles, no dentro del mismo** · estado permitido · piso válido · no se crean habitaciones en hoteles inactivos | `HabitacionService`, `Habitacion` (UNIQUE), `HabitacionesPage`, `HabitacionForm` |
| 4 | Habitaciones disponibles (encargado de reservaciones) | solo `Disponible` y hotel activo · filtros opcionales por hotel, tipo y capacidad · mensaje si no hay resultados | `HabitacionRepository.consultarDisponibles`, `DisponiblesConsulta` |
| 5 | Habitaciones por hotel y tipo (gerente) | INNER JOIN de las 3 tablas, orden por hotel y número | `HabitacionRepository.consultarPorHotelYTipo`, `PorHotelTipoConsulta` |
| + | Opcional: disponibles por hotel | JOIN + WHERE + COUNT + GROUP BY | `contarDisponiblesPorHotel`, `DisponiblesPorHotelConsulta` |

### Manejo de errores cubierto
- **Hotel:** nombre/dirección/ciudad vacíos, teléfono inválido (10–15 dígitos), correo con formato incorrecto, datos incompletos, eliminar con habitaciones asociadas.
- **Tipo:** nombre vacío, capacidad ≤ 0, precio negativo o vacío, datos incompletos, eliminar tipo con habitaciones.
- **Habitación:** hotel/tipo inexistente, número vacío, piso inválido, estado no permitido, número duplicado en el mismo hotel, eliminar una habitación inexistente.
- **Consultas:** mensaje «No existen habitaciones disponibles actualmente» y mensaje amigable si falla la conexión con la base de datos.

La validación se hace **dos veces**: en el formulario de React (respuesta inmediata) y en el backend con Bean Validation (la que realmente protege los datos).

## 5. Guía para el reporte (14 secciones solicitadas)

| Sección del reporte | De dónde sacarla |
|---|---|
| 1-3 Portada, introducción, descripción del sistema | secciones 1 y 4 de este README |
| 4 Modelo de base de datos | sección 2 + `database/script.sql` |
| 5-9 Historias, criterios, funcionales, errores, no funcionales | tabla de la sección 4 y los criterios del PDF de la práctica |
| 10 Reglas de negocio | columna «Reglas de negocio» de la sección 4 |
| 11 Capturas de los CRUD | pantallas Hoteles, Tipos de habitación y Habitaciones (listado, formulario, confirmación de eliminar, mensajes de error) |
| 12 Capturas de las consultas | pestañas de **Consultas** (cada una trae un desplegable «Ver consulta SQL utilizada») |
| 13 Código fuente relevante | `*Service.java`, `HabitacionRepository.java`, `GlobalExceptionHandler.java`, `*Form.jsx` |
| 14 Conclusiones | las escribes tú con lo aprendido |


---

## Proyecto 06 — Asistente de IA (Spring AI + Tools)

Las consultas del sistema (hoteles, tipos, habitaciones, disponibles, por hotel y tipo, disponibles por hotel) se pueden preguntar en lenguaje natural.
**El modelo no toca la base de datos**: solicita *Tools* de solo lectura que llaman a los mismos servicios/repositorios del CRUD.

| Tool (`ia/tools`) | Consulta que ejecuta |
|---|---|
| `HotelInfoTool.consultarHoteles` | Catálogo de hoteles + total de habitaciones por hotel |
| `RoomInfoTool.consultarTiposHabitacion` | Tipos de habitación, capacidad y precio |
| `RoomInfoTool.consultarHabitaciones` | Historia 5: habitaciones por hotel y tipo (cualquier estado) |
| `AvailabilityTool.consultarHabitacionesDisponibles` | Historia 4: disponibles (filtros: hotel, tipo, capacidad) |
| `AvailabilityTool.contarDisponiblesPorHotel` | Consulta opcional (COUNT + GROUP BY) |

### Endpoints
- `POST /api/hotel-ai/ask` → `{"pregunta":"¿Qué hoteles tiene la cadena?","proveedor":"ollama"}` (proveedor es opcional)
- `GET  /api/hotel-ai/casos` → 9 casos de prueba con el resultado esperado según la base de datos (sin IA)
- `POST /api/hotel-ai/verificar` → `{"idCaso":1}` pregunta a la IA y compara su respuesta con la base de datos
- `GET  /api/hotel-ai/proveedores`

### Cómo ejecutarlo
1. **Ollama (local, gratis):** instalar desde https://ollama.com y ejecutar `ollama pull qwen3:4b` (Ollama debe quedar corriendo).
2. **Groq (recomendado, gratis y rápido):** crea una clave gratuita en https://console.groq.com/keys y arranca con
   `GROQ_API_KEY=tu_clave` (es el proveedor por defecto). Modelo `openai/gpt-oss-20b` (cámbialo con `GROQ_MODEL`).
   Límite gratuito aproximado: 30 peticiones por minuto y 1,000 por día.
   - **Gemini (gratis, respaldo):** `GEMINI_API_KEY` de https://aistudio.google.com (modelo `gemini-3.5-flash-lite`).
   - **Claude (de pago, se cobra aparte del plan Pro):** `ANTHROPIC_API_KEY` de https://console.anthropic.com.
   - Solo aparecen en el menú ⋮ los proveedores con clave; si no hay ninguna, se usa Ollama (con `/no_think` para que responda más rápido).
3. Arrancar el backend (perfil `h2` si no usas MySQL) y el frontend; abrir **Asistente IA** en el menú.

### Cómo comprobar que la IA es correcta
En la pestaña **Verificar contra la base de datos** cada caso muestra el resultado del SQL (esperado), la respuesta de la IA, las herramientas que invocó
(con argumentos y datos devueltos) y una comparación automática aproximada. También se ve en los logs: `Tool invocada — consultarHoteles: {...}`.
Si la IA no invoca ninguna herramienta, la pantalla lo advierte: esa respuesta no proviene de la base de datos.

Versión usada: Spring AI 1.1.8 sobre Spring Boot 3.5.6 (el código de Tools/ChatClient es el mismo que en Spring AI 2.0.x).

---

## Proyecto 07 — Reservaciones (manuales y con IA) + rediseño de Consultas y Asistente

### Nueva tabla
```
HABITACION (1) ───────< RESERVACION
                          id_reservacion PK, folio (único), id_habitacion FK,
                          nombre_huesped, correo_huesped, telefono_huesped,
                          huespedes, fecha_entrada, fecha_salida, noches,
                          precio_noche, total, estado (Confirmada|Finalizada|Cancelada),
                          origen (Manual|Asistente IA), notas, fecha_registro
```
Se crea sola con `ddl-auto=update`; el script está en `database/script.sql`.

### Reglas de negocio (`ReservacionService`, las mismas para el formulario y para la IA)
- Salida posterior a la entrada · no se reserva en el pasado · máximo 30 noches.
- Hotel activo · la habitación no puede estar en Mantenimiento · huéspedes ≤ capacidad del tipo.
- **Sin traslapes:** dos reservaciones confirmadas de la misma habitación no pueden cruzarse
  (`entrada_existente < salida_nueva AND salida_existente > entrada_nueva`; el día de salida queda libre).
- Si la estancia empieza hoy, la habitación debe estar Disponible y pasa a **Ocupada**; el check-out (Finalizar) o la cancelación de un huésped hospedado la regresa a Disponible.
- Bloqueo pesimista de la habitación al reservar (evita dos reservaciones simultáneas).
- No se elimina una habitación que tiene reservaciones (se sugiere ponerla en Mantenimiento).
- Total = precio base del tipo × noches (se guarda el precio de ese momento).

### API
| Endpoint | Descripción |
|---|---|
| `GET /api/reservaciones?idHotel=&estado=` | Listado |
| `GET /api/reservaciones/{id}` · `GET /api/reservaciones/folio/{folio}` | Detalle |
| `GET /api/reservaciones/disponibilidad?entrada=&salida=&huespedes=&idHotel=&idTipo=` | Habitaciones libres en esas fechas, con total |
| `POST /api/reservaciones` | Alta manual (201) |
| `PATCH /api/reservaciones/{id}/cancelar` · `PATCH /api/reservaciones/{id}/finalizar` | Cancelar / check-out |
| `GET /api/consultas/reservaciones-por-hotel` | Consulta nueva: COUNT + SUM + GROUP BY |

### La IA reserva sola
Nueva Tool `ReservationTool` (la única que escribe, siempre a través de `ReservacionService`):
`consultarDisponibilidadPorFechas`, `crearReservacion` (si no se indica habitación asigna la libre más económica),
`consultarReservacion` y `cancelarReservacion` (pide folio + correo). El prompt incluye la fecha de hoy y el chat envía
el **historial** (`POST /api/hotel-ai/ask` con `historial: [{rol, texto}]`), así la IA pregunta los datos que faltan
(fechas, personas, nombre, correo) y después registra la reservación. Si la IA intenta usar datos de relleno
(«ejemplo@…») la Tool lo rechaza. La respuesta incluye `reservaciones` para mostrar la tarjeta con el folio.

### Pantallas
- **Reservaciones:** contadores, filtros (hotel, estado, origen, búsqueda) y tarjetas con Ver detalle / Check-out / Cancelar.
- **Nueva reservación (manual):** 3 pasos — fechas con calendario → habitación libre → datos del huésped con resumen y total.
- **Ver disponibles:** ahora usa la disponibilidad real por fechas y cada habitación tiene botón **Reservar**.
- **Consultas:** mismo diseño que Hoteles/Tipos/Habitaciones (pestañas, filtros, contadores, tarjetas), con vista Tabla para el reporte y la nueva consulta *Reservaciones por hotel*.
- **Asistente IA:** conversación tipo chat con historial, tarjeta de la reservación creada y panel con las reservaciones de la conversación.

Pruebas nuevas: `ReservacionesApiTests` (10 casos: noches/total, fechas inválidas, capacidad, traslapes, mantenimiento, hotel inactivo, ocupar/liberar, cancelar, disponibilidad y la consulta nueva).

---

## Proyecto 07 (2ª parte) — Autenticación y manejo de sesiones

### Cómo funciona
1. **Iniciar sesión:** sin sesión, al entrar a reservaciones (o al asistente) se redirige a `/acceso` y después regresa a donde iba. Se puede entrar con **correo o teléfono** (pantalla en dos pasos, estilo hotel de lujo).
2. **Registrarse:** `/registro` pide nombre, apellidos, correo, teléfono (opcional), contraseña segura (mayúscula, minúscula, número y símbolo, con medidor) y aceptar términos. Siempre crea cuentas de **huésped**.
3. **Verificar el correo:** se envía por Gmail un correo HTML con el enlace `/verificar?token=…` (válido 24 h, de un solo uso; en la BD se guarda solo el SHA-256 del token). **Sin verificar no se puede iniciar sesión** (403 `CUENTA_NO_VERIFICADA`), y se puede pedir otro enlace.
4. **Controlar el acceso:** cada rol ve un menú distinto, pero **quien decide es el servidor** (`SecurityConfig` + reglas en `ReservacionService`).

| Rol | Puede |
|---|---|
| Huésped (CUSTOMER) | Ver disponibilidad, reservar con pago en línea (formulario o IA por voz/texto), ver, pagar y cancelar **solo sus** reservaciones |
| Administrador (ADMIN) | Toda la operación de ambas sucursales (ver la sección *Proyecto 08*) |

> Desde el Proyecto 08 ya no existía el rol Recepcionista; en el **Proyecto 09** regresan **Recepcionista** y **Gerente** (ver al final).

### Seguridad
- Contraseñas con **BCrypt** (factor 12); nunca en texto plano ni en las respuestas.
- **JWT** HS256 en la cabecera `Authorization: Bearer …` (8 h; 7 días con «Recordarme»). El token lleva una versión de sesión: **cerrar sesión, cambiar el rol o desactivar la cuenta invalida los tokens** en el servidor.
- Mensaje genérico ante credenciales incorrectas y **bloqueo de 15 min tras 5 intentos fallidos**.
- Errores en JSON con `codigo`: `NO_AUTENTICADO` (401), `SIN_PERMISO` (403), `CUENTA_NO_VERIFICADA` (403), `CUENTA_BLOQUEADA` (423), `ENLACE_EXPIRADO` (410)…
- **Credenciales solo en variables de entorno** (`backend/.env.example`); `.env` está en `.gitignore`.

### Configuración
```bash
cd backend
cp .env.example .env      # y edítalo con tus datos
set -a; source .env; set +a
mvn spring-boot:run -Dspring-boot.run.profiles=h2
```
- **Gmail:** `MAIL_USERNAME` = tu correo, `MAIL_PASSWORD` = una *contraseña de aplicación* (https://myaccount.google.com/apppasswords, requiere verificación en 2 pasos). Si no los defines, el enlace de verificación aparece en la **consola del backend** para que puedas probar.
- `JWT_SECRET`: clave de 32+ caracteres. `ADMIN_EMAIL` / `ADMIN_PASSWORD`: administrador inicial.
- Con datos de ejemplo se crea la huésped `maria.lopez@correo.mx / Huesped#2026` (ya verificada).
- Si ya tenías una base H2 de antes, borra `backend/data` para que se creen los usuarios y datos de ejemplo.

### API de autenticación
| Endpoint | Acceso |
|---|---|
| `POST /api/auth/registro` · `POST /api/auth/login` · `GET /api/auth/verificar?token=` · `POST /api/auth/reenviar-verificacion` | Público |
| `GET /api/auth/yo` · `POST /api/auth/logout` | Con sesión |
| `GET /api/usuarios` · `PATCH /api/usuarios/{id}/rol` · `PATCH /api/usuarios/{id}/activo?valor=` · `PATCH /api/usuarios/{id}/desbloquear` · `POST /api/usuarios/{id}/reenviar-verificacion` | ADMIN |

### Entregables incluidos
- **Postman:** `postman/Hotel-Paraiso-Autenticacion.postman_collection.json` (31 solicitudes con pruebas; guarda los tokens en variables).
- **Documento de pruebas:** `docs/PRUEBAS_AUTENTICACION.md` (12 casos exitosos y 15 de error, con columna para tus capturas).
- **Pruebas automáticas:** `AutenticacionApiTests` (registro, verificación, enlace de un solo uso, credenciales, bloqueo, logout, token falso, permisos por rol y cambio de rol).

### Asistente de IA flotante
El chat ya no es una página: es un **botón flotante** (esquina inferior derecha, en todas las páginas) que despliega un panel lateral
(`components/asistente/AsistenteFlotante.jsx`). Recuerda la conversación por usuario, muestra las reservaciones creadas como tarjeta,
permite copiar respuestas, iniciar una nueva conversación y cambiar el modelo desde el menú ⋮. La página **Asistente IA** queda para el
personal con la verificación contra la base de datos.

### Portada y "Ver disponibles" con diseño de hotel de lujo
- **Inicio:** portada a pantalla completa con titular en serif, barra de reservación flotante (fechas con calendario, huéspedes y hotel → «Ver tarifas»),
  bienvenida con cifras reales, carrusel de hoteles, bloques alternados imagen/texto por tipo de habitación con tarifa «desde» (estilo *Signature Suites*),
  servicios con íconos de línea, sección del concierge con IA y cierre con llamada a reservar. Animaciones suaves al hacer scroll.
- **Ver disponibles:** encabezado editorial y la misma barra (fija al hacer scroll); recibe la búsqueda de la portada por la URL (`?entrada=&salida=&adultos=&ninos=&hotel=&tipo=`).
- **Pie de página** con destinos, enlaces y contacto (ya no queda fijo sobre el contenido).
- Fotos propias por tipo de habitación: `frontend/public/images/tipos/` (ver LEEME.txt).


---

## Proyecto 08 — Roles ADMIN/CUSTOMER, pagos con Stripe (modo de prueba), módulos del administrador y asistente por voz

### 1. Roles y alcance
| Rol | Alcance |
|---|---|
| **ADMIN** | Dashboard, gestión de habitaciones (con foto), gestión de reservaciones de ambas sucursales, usuarios (directorio + alta de administradores), reportes e indicadores, catálogo, consultas y asistente con datos operativos |
| **HUESPED** (= *CUSTOMER*) | Buscar habitaciones, reservar con pago en línea, hablar con la IA por voz o texto y consultar **solo** la información de su cuenta |

- El antiguo rol `RECEPCIONISTA` se eliminó. Al arrancar, las cuentas que lo tenían se convierten en `HUESPED`
  (privilegio mínimo; sus sesiones se cierran). Si alguna debe administrar, asígnele el rol desde **Usuarios**.
- Quien decide es el **servidor** (`SecurityConfig` + `ReservacionService` + `AdminOperacionTool`), no la interfaz.

### 2. Reserva y pago (modelo estándar de la industria hotelera)
1. **Cotización:** fechas + sucursal + habitación → noches, subtotal, **IVA 16 % + ISH 3 %** y total (`CalculadoraTarifas`).
2. **Retención:** «Reservar y pagar» crea la reservación *Pendiente de pago* y **bloquea la habitación 15 min**. Los
   traslapes consideran Confirmada, Hospedada y las retenciones vigentes → no hay overbooking. Una tarea programada libera
   las retenciones vencidas cada minuto (*Expirada*).
3. **Checkout con Stripe:** `POST /api/pagos/reservaciones/{id}/intento` crea un *PaymentIntent* (MXN, solo tarjeta) y el
   navegador muestra **Stripe Elements** (`PaymentElement`) con cuenta regresiva. Tarjeta de prueba `4242 4242 4242 4242`.
4. **Confirmación automática:** `POST …/confirmar` → el servidor **consulta a Stripe**; con `succeeded` la reservación pasa
   a **Confirmada**, se genera el **código de confirmación** `HP-XXXXXXXX` y el **recibo digital** (`/reservaciones/{id}/recibo`).
   Respaldo: webhook firmado `payment_intent.succeeded`.
5. **Rechazo:** se muestra el motivo en español y se **libera la retención** (*Pago rechazado*). Cancelar una reservación
   pagada hace el **reembolso** automático.
- **Guía para obtener las llaves de prueba:** [`docs/STRIPE_MODO_PRUEBA.md`](docs/STRIPE_MODO_PRUEBA.md)
  (`STRIPE_PUBLISHABLE_KEY` y `STRIPE_SECRET_KEY` en `backend/.env`).
- Sin llaves se usa una **simulación local** con el mismo flujo, que solo acepta las tarjetas de prueba oficiales.
- La cuenta del ADMIN registra reservaciones ya **Confirmadas** (cobro en recepción) y puede confirmar manualmente una pendiente.

Ciclo de vida: `Pendiente de pago → Confirmada → Hospedada (check-in) → Finalizada (check-out)` · `Cancelada` ·
`Pago rechazado` · `Expirada`. La habitación pasa a *Ocupada* en el **check-in** (ya no al reservar) y vuelve a
*Disponible* en el check-out.

### 3. Módulos exclusivos del administrador
| Módulo | Pantalla | API |
|---|---|---|
| **Dashboard** | `/admin`: reservaciones del día, llegadas y salidas (con botón check-in/check-out), ocupación por sucursal, ingresos del periodo (gráfica diaria), reservaciones por estado, filtro por sucursal | `GET /api/admin/dashboard?idHotel=&desde=&hasta=` |
| **Manage Rooms** | `/habitaciones`: filtros por sucursal, categoría y estado. **Add/Edit Room** con tipo, precio, capacidad, descripción y **fotografía** (JPG/PNG/WEBP ≤ 5 MB) | `POST/PUT /api/habitaciones` · `POST/DELETE /api/habitaciones/{id}/imagen` · `GET …/imagen` (pública) |
| **Manage Bookings** | `/reservaciones`: ambas sucursales, búsqueda por **código de confirmación/folio, nombre o rango de fechas**; **Update Booking**: Confirmar, Check-in, Check-out, Cancelar | `GET /api/reservaciones?q=&desde=&hasta=&idHotel=&estado=` · `PATCH /api/reservaciones/{id}/confirmar · /check-in · /check-out · /cancelar` |
| **Usuarios** | `/usuarios`: directorio de huéspedes con **historial de estancias** y **Admin-User Registration** | `GET /api/usuarios/{id}/historial` · `POST /api/usuarios/administradores` |
| **Reportes e indicadores** | `/admin/reportes`: ocupación, **RevPAR**, **ADR**, ingresos comparativos por sucursal, **tasa de cancelación**, ocupación diaria, cobros con Stripe, exportar CSV | `GET /api/admin/reportes?idHotel=&desde=&hasta=` |

Fórmulas (`AdminService`): Ocupación = noches vendidas ÷ noches disponibles (habitaciones fuera de mantenimiento × días);
ADR = ingreso por habitaciones ÷ noches vendidas; RevPAR = ingreso por habitaciones ÷ noches disponibles; Tasa de
cancelación = canceladas ÷ (vendidas + canceladas) registradas en el periodo. El ingreso se reconoce por noche y sin impuestos.
Los datos de ejemplo traen ~40 días de historial en ambas sucursales para que las cifras tengan sentido desde el primer arranque.

### 4. Asistente por voz (voz femenina de México)
- **Entrada:** botón de micrófono en el chat (y en la portada / junto al botón flotante). Web Speech API `SpeechRecognition`
  en **es-MX** con transcripción en tiempo real; al terminar la frase se envía sola.
- **Salida:** `speechSynthesis` con la mejor **voz femenina es-MX** del navegador (Dalia/Sabina en Windows y Edge, Paulina en
  macOS/iOS, Google español en Android). Opcional: con `AZURE_SPEECH_KEY` el backend genera MP3 con **es-MX-DaliaNeural**
  (`POST /api/voz/sintetizar`), la misma voz en cualquier navegador.
- El texto se prepara para el audio (`textoParaVoz`): sin markdown, fechas completas («5 de noviembre de 2026»), montos en
  pesos y folios deletreados. En modo voz el prompt pide máximo 4 frases claras.
- Reconocimiento de voz: Chrome, Edge y Safari (Firefox no lo trae; ahí se escribe).

### 5. Seguridad del asistente (aislamiento por rol)
1. **Herramientas por rol** (`HotelAssistantService.HERRAMIENTAS_HUESPED`): el huésped solo recibe catálogo público,
   disponibilidad y SUS reservaciones (`consultarMisReservaciones`). Las de métricas, ingresos, otros huéspedes y Stripe
   (`AdminOperacionTool`) solo existen para el ADMIN.
2. **Servicios:** cada herramienta vuelve a comprobar el rol/propiedad en el servidor.
3. **Prompt:** reglas de privacidad explícitas y de **claridad extrema** (datos concretos: fechas, montos, folio, código y estado).
- Un huésped que reserva con la IA obtiene una reservación **retenida**; la tarjeta del chat lleva a «Pagar ahora».

### 6. Pruebas nuevas
- `PagosApiTests` (10): retención sin overbooking, tarjeta 4242 → Confirmada + código + recibo, rechazo que libera la
  habitación, solo tarjetas de prueba, retención vencida, abandono, permisos entre huéspedes, confirmación del admin y
  firma del webhook.
- `AdminApiTests` (6): dashboard, reportes (ADR, RevPAR, cancelaciones), alta de administrador, historial, check-in/check-out y foto.
- `ReservacionesApiTests` actualizado (impuestos, check-in, búsqueda, precio propio) y `AutenticacionApiTests` (dos roles).
```bash
cd backend && mvn test
```

### 7. Si ya tenías una base de datos
Hibernate (`ddl-auto=update`) agrega las columnas y la tabla `pago`. Si creaste la base **con el script SQL** de una
versión anterior, ejecuta las líneas de *MIGRACIÓN* de `database/script.sql` (las CHECK viejas no aceptan los estados
nuevos). Con H2 basta borrar `backend/data` para empezar con los datos de ejemplo nuevos.

### 8. Acceso de administrador y correos automáticos
- **Iniciar como administrador:** `/acceso?modo=admin` (enlace «Acceso administrador» en la barra superior o pestaña
  *Administrador* en la tarjeta de acceso). Entra directo al **Dashboard**. Si la cuenta no es ADMIN, no se abre la sesión.
  La cuenta inicial se crea con `ADMIN_EMAIL` / `ADMIN_PASSWORD` (por defecto `admin@hotelparaiso.mx` / `Admin#2026`)
  solo si no existe ningún administrador; otros administradores se dan de alta en **Usuarios → Registrar administrador**.
- **Aviso de inicio de sesión:** cada vez que alguien entra a una cuenta se envía un correo con fecha y hora, navegador,
  IP y rol, para comprobar que la solicitud fue del titular. Trae el botón **«No fui yo»** → `/seguridad/cerrar-sesiones`
  que cierra todas las sesiones (enlace firmado, 7 días, un solo uso; no sirve como token de sesión).
- **Recibo por correo:** cuando Stripe aprueba el pago, el huésped recibe el mismo recibo digital de la pantalla
  (código de confirmación, desglose con IVA e ISH, método y referencia) con un botón para verlo en línea.
- Ambos se envían en segundo plano después de confirmar la operación (si el correo falla, el pago o el inicio de sesión no
  se afectan). Necesitan `MAIL_USERNAME` y `MAIL_PASSWORD` (contraseña de aplicación de Gmail); sin ellos el contenido se
  muestra en la consola del backend. Se pueden desactivar con `AVISO_INICIO_SESION=false` o `ENVIAR_RECIBO=false`.

### 9. Asistente de operación del administrador y panel profesional
- **Panel con barra lateral** (solo ADMIN): Operación (Dashboard, Reservaciones, Nueva reservación, Habitaciones), Catálogo
  (Sucursales, Tipos), Análisis (Reportes, Consultas) y Administración (Usuarios, Centro de control IA). La barra superior queda
  con «Panel de administración», «Sitio del hotel» y «Habitaciones». Misma tipografía del navbar en todo el panel.
- **Asistente dentro del panel:** tarjeta «Pregunte al asistente de operación» en el Dashboard y página **Centro de control IA**
  (`/asistente`) con ejemplos por área; un clic envía la pregunta. También se puede dictar por voz.
- **Más eficiente:** el prompt del administrador incluye un **resumen en vivo** de la operación de hoy (llegadas, salidas,
  hospedados, ocupación por sucursal, ingresos del mes), así lo más frecuente se responde sin llamar herramientas; además se le
  indica usar la herramienta más específica una sola vez y responder con la conclusión primero y tablas para 3+ registros.
- **Nuevas herramientas de control** (`AdminControlTool`, solo ADMIN y verificadas en el servidor):
  `movimientosDelDia` (llegadas/salidas/en casa de cualquier fecha), `estadoHabitaciones` (quién ocupa cada habitación),
  `cobrosRecientes` (Stripe, con motivos de rechazo) y las **acciones** `registrarCheckIn`, `registrarCheckOut`,
  `confirmarReservacion` y `cambiarEstadoHabitacion`, que exigen `confirmado=true` después de que el administrador dice «sí».
- El chat ahora muestra **tablas**, **preguntas sugeridas** por rol y se puede **ampliar** para ver resultados largos.


---

## Proyecto 09 — Registro de llegada y recepción, 4 roles, Machine Learning para el gerente y 2,000 registros históricos

> Documento completo para el reporte (problema, arquitectura, flujos, máquinas de estado, base de datos, roles y
> modelo de ML con resultados): **[`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md)**.

### Qué problema resuelve
Automatiza la entrada del huésped (registro desde su celular → código → recepción), **controla los pagos pendientes**
(nadie hace check-in sin pagar; los registros sin pago expiran y liberan la habitación), **reduce y mide el tiempo en
recepción** y da al gerente **decisiones basadas en datos** (analítica 2020–2026 y segmentación de clientes con K-Means).

### Flujo de llegada
`Registro (huésped o mostrador) → Pendiente de pago → [asignar habitación lista] → Pagado → Hospedado → Finalizado`
· `Cancelado` · `Expirado`. El tiempo de estancia empieza a contar en el registro. Habitaciones:
`Disponible → Reservada → Ocupada → Limpieza → Disponible` (+ `Mantenimiento`). Todas las transiciones se validan en
`service/MaquinaEstados.java`.

### Roles
| Rol | Entra a | Puede |
|---|---|---|
| Huésped | `/llegada`, reservar | Registro de llegada «Pendiente de pago», pagar en línea, ver lo suyo |
| Recepcionista | `/recepcion` | Validar códigos, asignar habitaciones listas, cobrar en mostrador, check-in/out, limpieza |
| Gerente | `/gerencia/analitica` | Dashboard, reportes, consultas, analítica histórica y segmentación ML (solo lectura de la operación) |
| Administrador | `/admin` | Todo + usuarios y roles, configuración en caliente y catálogo |

Cuentas demo: `recepcion@hotelparaiso.mx / Recepcion#2026` · `gerencia@hotelparaiso.mx / Gerente#2026` (además de
admin y huésped). El personal entra por **Acceso personal**.

### Machine Learning (Gerente → Segmentación de clientes)
K-Means++ propio en Java (`backend/.../ml/`) sobre 9 variables por cliente (frecuencia, gasto, tarifa, noches,
anticipación, personas, % entre semana, % cancelación, correo corporativo). Con el histórico encuentra 5 segmentos
(Corporativos, Frecuentes leales, Alta gama, Familias vacacionales, Ocasionales) con silueta 0.60 y 98.96 % de pureza
contra los perfiles simulados. La pantalla muestra perfiles, % del ingreso, acciones sugeridas, mapa PCA, curvas de
silueta y codo, y la tabla de clientes exportable a CSV.

### Datos históricos
`database/generador/generar_historico.py` genera **2,000 reservaciones (2020-01-01 a 2026-09-30)** sin traslapes →
`backend/src/main/resources/historico/reservaciones_2020_2026.csv` (el backend lo carga solo la primera vez;
`app.cargar-datos-historicos=false` para desactivarlo) y `database/datos_historicos.sql` (alternativa para MySQL).

### Configuración, seguridad y migración
- **Configuración** (`/admin/configuracion`): tolerancia de pago (30 min), expiración del registro (6 h), retención de
  pago en línea (15 min), k y corridas del modelo. Se aplican sin reiniciar.
- **Base existente:** Hibernate crea las tablas nuevas y `MigracionEsquema` quita las CHECK viejas al arrancar; si usas
  MySQL creado con el script anterior y algo falla, ejecuta la sección *MIGRACIÓN* de `database/script.sql`.
  Con H2 puedes borrar `backend/data` para empezar con datos demo + históricos.
- **Clave de IA:** `application.properties` ya no trae una clave de Groq por defecto; ponla en `backend/.env`
  (`GROQ_API_KEY=...`).

### Pruebas nuevas
`RecepcionApiTests` (flujo completo con sesiones reales de los 4 roles, máquina de estados, expiración, permisos,
alta de personal, configuración) · `GerenciaApiTests` (carga de los 2,000 registros, analítica, K-Means por API) ·
`SegmentacionClientesTests` (K-Means y pureza sin Spring) · `ReservacionesApiTests` actualizado (check-out → Limpieza).
```bash
cd backend && mvn test
```
