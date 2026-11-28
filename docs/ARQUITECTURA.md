# Hotel Paraíso — Arquitectura, procesos y datos (Proyecto 09)

Documento de referencia para el reporte: qué problema resuelve el sistema, cómo está construido, cómo fluyen los
procesos de llegada y recepción, qué puede hacer cada rol, cómo funciona el módulo de Machine Learning y de dónde salen
los datos históricos. Los diagramas están en Mermaid (GitHub, VS Code e IntelliJ los dibujan solos).

---

## 1. Definición del problema

### 1.1 Situación actual
En un hotel de dos sucursales (Acapulco y Ciudad de México), una parte importante de los huéspedes llega **sin
reservación** (en los datos históricos, 1 de cada 3 estancias entra por recepción). El proceso de llegada es manual:

| Problema | Consecuencia |
|---|---|
| El recepcionista captura todos los datos del huésped en el mostrador | Filas y **~23 min de espera promedio** entre que el huésped llega y recibe su llave (2020–2024, datos simulados) |
| No hay un estado claro del huésped entre «llegó» y «pagó» | Huéspedes que **ocupan habitación sin haber pagado** o habitaciones apartadas «de palabra» que nadie libera |
| El estado de la habitación es Disponible / Ocupada / Mantenimiento | Se asignan habitaciones **que aún no se limpian** (no existe el estado «Limpieza») |
| No se mide el tiempo de cada etapa | No se sabe dónde se atora la recepción ni si mejora |
| La gerencia solo ve reportes del mes (ocupación, ADR, RevPAR) | Decisiones comerciales **sin conocer qué tipos de clientes** tiene el hotel ni cuánto aporta cada uno |
| Un solo rol de personal (ADMIN) | Todo el personal tiene acceso total: riesgo de seguridad y de errores |

### 1.2 Qué resuelve la solución
1. **Automatiza el flujo de entrada.** El huésped hace su *registro de llegada* desde su celular o un kiosco; recibe un
   código `LLG-XXXXX` y queda automáticamente **«Pendiente de pago»**. En ese instante empieza a contar su tiempo de
   estancia. En recepción solo se valida el código.
2. **Controla los pagos pendientes.** Ningún huésped hace check-in sin pagar (regla en el servidor). Cada registro
   pendiente tiene un **semáforo** (verde / amarillo / rojo según la tolerancia) y un **límite de pago**: si se vence,
   el registro expira solo y la habitación asignada se libera.
3. **Reduce los tiempos de recepción.** El recepcionista ve la cola en tiempo real, las habitaciones **disponibles y
   listas** para ese huésped (con precio total) y asigna, cobra y hace check-in en tres clics. El sistema mide la espera
   (registro → check-in) por día, por 30 días y por año.
4. **Gestiona estados de huéspedes y habitaciones** con una máquina de estados única en el servidor
   (`MaquinaEstados.java`): nadie puede, por ejemplo, poner una habitación «Ocupada» a mano o asignar una en limpieza.
5. **Separa responsabilidades por rol:** Huésped, Recepcionista, Gerente y Administrador.
6. **Apoya las decisiones gerenciales con datos:** analítica histórica 2020–2026 y **segmentación de clientes con
   K-Means** que identifica Corporativos, Frecuentes leales, Alta gama, Familias vacacionales y Ocasionales, con su peso
   en el ingreso y acciones sugeridas.

### 1.3 Indicadores para evaluar la solución
| Indicador | Dónde se ve | Meta |
|---|---|---|
| Espera promedio en recepción (registro → check-in) | Recepción (hoy / 30 días) y Analítica (por año) | < 10 min (histórico simulado: 23 → 7 min) |
| Registros fuera de tolerancia de pago | Recepción (KPI «fuera de tolerancia») | 0 al cierre del turno |
| Check-ins sin pago | Imposible por regla del servidor | 0 |
| Asignaciones de habitaciones no listas | Imposible por regla del servidor | 0 |
| Ingreso por segmento de cliente | Segmentación (ML) | Base para campañas y convenios |

---

## 2. Arquitectura

### 2.1 Vista general (cliente-servidor en capas)

```mermaid
flowchart LR
  subgraph Navegador["Frontend · React 18 + Vite"]
    H[Huésped<br/>Mi llegada · Reservar · Pagar]
    R[Recepcionista<br/>Cola de llegadas · Habitaciones]
    G[Gerente<br/>Analítica · Segmentación ML · Reportes]
    A[Administrador<br/>Usuarios · Configuración · Catálogo]
  end
  subgraph Backend["Backend · Spring Boot 3.5 (Java 21)"]
    SEC[SecurityConfig + JwtFiltro<br/>JWT · permisos por rol]
    CTRL[Controladores REST<br/>/api/llegadas · /api/recepcion · /api/gerencia · /api/admin/configuracion · …]
    SRV[Servicios de negocio<br/>RecepcionService · ReservacionService · GerenciaService · SegmentacionService · ConfiguracionService]
    MAQ[MaquinaEstados<br/>transiciones huésped / habitación]
    ML[ml/ · K-Means++ · Silueta · PCA<br/>Java puro, sin librerías]
    JOB[Tareas programadas<br/>expirar registros y retenciones]
    REPO[Repositorios Spring Data JPA]
  end
  DB[(MySQL 8 / H2<br/>hoteles_db)]
  CSV[[historico/reservaciones_2020_2026.csv<br/>2,000 registros]]
  EXT[Stripe (modo prueba) · Gmail SMTP · Proveedores de IA]
  H & R & G & A -->|HTTPS + Bearer JWT| SEC --> CTRL --> SRV
  SRV --> MAQ
  SRV --> ML
  JOB --> SRV
  SRV --> REPO --> DB
  CSV -->|DatosHistoricos al arrancar| REPO
  SRV --> EXT
```

**Principios:**
- *El servidor decide.* La interfaz oculta botones por comodidad, pero cada permiso y cada transición se valida en el
  backend (SecurityConfig por ruta + servicios por regla).
- *Una sola fuente de verdad por regla.* Fechas, capacidad, traslapes e impuestos solo están en `ReservacionService`;
  la recepción **reutiliza** esas reglas (crea una reservación de origen «Recepción») en vez de duplicarlas.
- *El modelo de ML es código propio en Java puro* (`com.hoteles.gestion.ml`): se puede probar sin Spring ni base de
  datos y explicar línea por línea en el reporte.

### 2.2 Paquetes del backend (lo nuevo en **negritas**)

```
com.hoteles.gestion
├── entity/          Hotel, TipoHabitacion, Habitacion, Reservacion, Pago, Usuario,
│                    **RegistroHuesped, ParametroSistema, SegmentoCliente**, enums (**EstadoHuesped**, **OrigenRegistro**,
│                    EstadoHabitacion +Reservada +Limpieza, RolUsuario +GERENTE +RECEPCIONISTA, OrigenReservacion +Recepción)
├── repository/      … + **RegistroHuespedRepository, ParametroSistemaRepository, SegmentoClienteRepository**
├── service/         ReservacionService (permisos por rol, Limpieza tras check-out), **MaquinaEstados**
├── **recepcion/**   **RecepcionService, RecepcionDtos** — flujo de llegada, cola, tiempos, tablero de habitaciones
├── **gerencia/**    **GerenciaService** (analítica histórica) · **SegmentacionService** (ML + persistencia)
├── **ml/**          **KMeans, Metricas (silueta), Estandarizador, Pca, SegmentacionClientes** (Java puro)
├── **configuracion/** **ConfiguracionService** — parámetros editables en caliente
├── controller/      … + **LlegadaController, RecepcionController, GerenciaController, ConfiguracionController**
├── config/          UsuariosIniciales (usuarios demo por rol), DatosDemo, **DatosHistoricos**, **MigracionEsquema**
└── security/        SecurityConfig (4 roles), SesionActual (esOperativo, esAnalista, veTodo…)
```

### 2.3 Frontend (lo nuevo)
| Ruta | Página | Roles |
|---|---|---|
| `/llegada` | `LlegadaPage` — registro de llegada, código grande, estado, tiempo, pagar en línea | Huésped |
| `/recepcion` | `RecepcionPage` + `RegistroDetalle` — cola con semáforo, buscar código, asignar / cobrar / check-in / check-out | Admin, Recepcionista |
| `/recepcion/habitaciones` | `TableroHabitacionesPage` — estado de cada habitación y cambios permitidos (Limpieza → Disponible) | Admin, Recepcionista |
| `/gerencia/analitica` | `AnaliticaPage` — 2020–2026 por año, estacionalidad, canales, espera en recepción | Admin, Gerente |
| `/gerencia/segmentacion` | `SegmentacionPage` — segmentos, mapa PCA, silueta y codo, tabla exportable | Admin, Gerente |
| `/admin/configuracion` | `ConfiguracionPage` — parámetros y transiciones de estado | Admin |
| `/usuarios` | Alta de **personal con rol** y cambio de rol (4 roles) | Admin |

La barra lateral (`AdminSidebar`) muestra a cada rol solo sus secciones; `Acceso personal` lleva a cada rol a su panel
(admin → Dashboard, recepcionista → Recepción, gerente → Analítica).

---

## 3. Roles y permisos

| Capacidad | Huésped | Recepcionista | Gerente | Administrador |
|---|:-:|:-:|:-:|:-:|
| Registro de llegada propio (`/api/llegadas`) | ✓ | — | — | — |
| Reservar y pagar en línea; ver / cancelar lo propio | ✓ | — | — | — |
| Capturar llegadas en mostrador, validar códigos | — | ✓ | — | ✓ |
| Asignar habitación lista, cobrar en mostrador | — | ✓ | — | ✓ |
| Check-in / check-out, confirmar reservaciones | — | ✓ | — | ✓ |
| Estado de limpieza / mantenimiento (manual, validado) | — | ✓ | — | ✓ |
| Ver reservaciones de todos | — | ✓ | ✓ (solo lectura) | ✓ |
| Dashboard, reportes, consultas | — | — | ✓ | ✓ |
| Analítica histórica y segmentación ML | — | — | ✓ | ✓ |
| Catálogo (hoteles, tipos, habitaciones con foto) | — | — | — | ✓ |
| Usuarios, roles y configuración | — | — | — | ✓ |
| Asistente de IA | herramientas de huésped | herramientas de personal (acciones sí) | herramientas de personal (solo consulta) | todas |

Implementación: `SecurityConfig` (rutas), `SesionActual.esOperativo()/esAnalista()/veTodo()` (servicios) y
`ReservacionService.puedeVer / puedeModificar` (el gerente ve todo pero no modifica). Pruebas: `RecepcionApiTests.permisosPorRol`.

**Cuentas de demostración** (se crean con `app.cargar-datos-demo=true`):
`admin@hotelparaiso.mx / Admin#2026` · `recepcion@hotelparaiso.mx / Recepcion#2026` ·
`gerencia@hotelparaiso.mx / Gerente#2026` · `maria.lopez@correo.mx / Huesped#2026`.

---

## 4. Flujo de registro y recepción

### 4.1 Proceso completo

```mermaid
sequenceDiagram
  autonumber
  actor Hu as Huésped
  participant Ap as App (Mi llegada)
  participant Re as Recepcionista
  participant S as Backend
  participant DB as Base de datos
  Hu->>Ap: Sucursal, personas, noches, tipo (opcional)
  Ap->>S: POST /api/llegadas
  S->>DB: registro_huesped (estado = Pendiente de pago, fecha_registro = ahora, limite_pago = ahora + 6 h)
  S-->>Ap: Código LLG-7K2M9 · el tiempo de estancia empieza a contar
  Hu->>Re: Muestra el código en el mostrador
  Re->>S: GET /api/recepcion/buscar?codigo=LLG-7K2M9
  S-->>Re: Datos, semáforo de tiempo, perfil del cliente (ML), acciones permitidas
  Re->>S: GET /registros/{id}/habitaciones
  S-->>Re: Habitaciones DISPONIBLES y listas (con total) · las de Limpieza aparte
  Re->>S: PATCH /registros/{id}/asignar {idHabitacion}
  S->>DB: reservacion (origen Recepción, Pendiente de pago, retenida hasta limite_pago) · habitación → Reservada
  Re->>S: PATCH /registros/{id}/pago {Efectivo | Tarjeta en terminal | Transferencia}
  S->>DB: registro → Pagado · reservación → Confirmada (código HP-XXXXXXXX)
  Re->>S: PATCH /registros/{id}/check-in
  S->>DB: registro → Hospedado · reservación → Hospedada · habitación → Ocupada · se mide la espera
  Note over Hu,DB: … estancia …
  Re->>S: PATCH /registros/{id}/check-out
  S->>DB: registro → Finalizado · reservación → Finalizada · habitación → Limpieza
  Re->>S: PATCH /recepcion/habitaciones/{id}/estado {Disponible}
  S->>DB: habitación → Disponible (lista para el siguiente huésped)
```

Variantes:
- **Llegada sin cuenta:** el recepcionista la captura en *Registrar llegada en mostrador* (`POST /api/recepcion/registros`);
  nace igual «Pendiente de pago».
- **Pago en línea:** si el huésped tiene la habitación asignada puede pagar con Stripe desde *Mi llegada*; un evento
  (`ReservacionPagadaEnLinea`) pasa el registro a «Pagado» automáticamente.
- **Reservación en línea previa:** el buscador acepta `HP-…` / `RES-…` y muestra los botones de confirmar / check-in /
  check-out de esa reservación.
- **Cambiar habitación** antes del pago: *Cambiar habitación* (libera la reservación y la habitación vuelve a Disponible).
- **Sin pago a tiempo:** la tarea programada (cada minuto) marca el registro «Expirado» y libera la habitación.

### 4.2 Estados del huésped (registro de llegada)

```mermaid
stateDiagram-v2
  [*] --> PendienteDePago: registro (huésped o recepción)\nempieza a contar el tiempo
  PendienteDePago --> Pagado: pago en mostrador / en línea\n(requiere habitación asignada)
  PendienteDePago --> Cancelado: cancelar
  PendienteDePago --> Expirado: límite de pago vencido (automático)
  Pagado --> Hospedado: check-in
  Pagado --> Cancelado: cancelar
  Hospedado --> Finalizado: check-out
  Finalizado --> [*]
  Cancelado --> [*]
  Expirado --> [*]
```

### 4.3 Estados de la habitación

```mermaid
stateDiagram-v2
  Disponible --> Reservada: asignar en recepción (auto)
  Reservada --> Ocupada: check-in (auto)
  Disponible --> Ocupada: check-in de reservación en línea (auto)
  Reservada --> Disponible: liberar / cancelar / expirar (auto)
  Ocupada --> Limpieza: check-out (auto)
  Limpieza --> Disponible: limpieza terminada (manual)
  Disponible --> Limpieza: manual
  Disponible --> Mantenimiento: manual
  Limpieza --> Mantenimiento: manual
  Mantenimiento --> Limpieza: manual
  Mantenimiento --> Disponible: manual
```

«Disponible» significa **limpia, inspeccionada y lista**: solo esas se pueden asignar. «Reservada» y «Ocupada» solo las
pone el sistema. Para vender fechas futuras, una habitación en Limpieza sí cuenta como vendible (estará lista).

### 4.4 Control de tiempos
| Medida | Cálculo | Uso |
|---|---|---|
| Tiempo desde el registro | `ahora − fecha_registro` (hasta check-out o cancelación) | Tiempo de estancia contado desde la llegada |
| Semáforo | Verde < ½ tolerancia ≤ Amarillo < tolerancia ≤ Rojo | Prioriza la cola (tolerancia configurable, 30 min) |
| Límite de pago | `fecha_registro + horas de expiración` (6 h) | Expiración automática y liberación de la habitación |
| Espera en recepción | `fecha_check_in − fecha_registro` | KPI de hoy, 30 días y por año (Analítica) |
| Salida vencida | Hospedado con salida ≤ hoy después de las 12:00 | Alerta en la cola y en el tablero de habitaciones |

### 4.5 Configuración (Administrador)
`/api/admin/configuracion` · tabla `parametro_sistema`. Cambios en caliente, con rango validado:

| Clave | Por defecto | Rango |
|---|---|---|
| `recepcion.minutos-tolerancia-pago` | 30 min | 5–240 |
| `recepcion.horas-expiracion-registro` | 6 h | 1–48 |
| `reservaciones.minutos-retencion` | 15 min | 5–60 |
| `ml.k-segmentos` | 5 | 2–8 |
| `ml.corridas` | 20 | 1–50 |

---

## 5. Base de datos

```mermaid
erDiagram
  HOTEL ||--o{ HABITACION : tiene
  TIPO_HABITACION ||--o{ HABITACION : clasifica
  HABITACION ||--o{ RESERVACION : "se reserva en"
  USUARIO ||--o{ RESERVACION : hace
  RESERVACION ||--o{ PAGO : "se cobra con"
  HOTEL ||--o{ REGISTRO_HUESPED : "recibe"
  HABITACION ||--o{ REGISTRO_HUESPED : "se asigna a"
  RESERVACION ||--o| REGISTRO_HUESPED : "nace de"
  USUARIO ||--o{ REGISTRO_HUESPED : "huésped / atendió"
  REGISTRO_HUESPED {
    bigint id_registro PK
    varchar codigo UK "LLG-XXXXX"
    varchar estado "Pendiente de pago … Finalizado"
    varchar origen "AUTORREGISTRO | RECEPCION"
    datetime fecha_registro "inicio del tiempo"
    datetime limite_pago
    datetime fecha_check_in
    varchar metodo_pago
  }
  PARAMETRO_SISTEMA {
    varchar clave PK
    varchar valor
  }
  SEGMENTO_CLIENTE {
    bigint id_segmento_cliente PK
    varchar correo UK
    varchar segmento
    int grupo
    decimal gasto
  }
```

Cambios en tablas existentes: `usuario.rol` acepta `GERENTE` y `RECEPCIONISTA`; `habitacion.estado` acepta `Reservada`
y `Limpieza`; `reservacion.origen` acepta `Recepción`. El script completo está en `database/script.sql`
(tablas nuevas, CHECK actualizadas, sección de MIGRACIÓN y consultas de recepción / gerencia). Con `ddl-auto=update`
Hibernate crea las tablas nuevas y `MigracionEsquema` quita las CHECK viejas al arrancar.

---

## 6. Datos históricos simulados (2,000 registros, 2020–2026)

- **Generador:** `database/generador/generar_historico.py` (Python, semilla fija → siempre el mismo resultado).
- **Salidas:** `backend/src/main/resources/historico/reservaciones_2020_2026.csv` (lo carga `DatosHistoricos.java` al
  arrancar, una sola vez) y `database/datos_historicos.sql` (carga directa en MySQL).
- **Reglas que respeta:** sin traslapes por habitación, tarifa histórica (precio actual deflactado ≈4.5 % anual,
  +18 % en temporada alta de Acapulco, −10 % convenio corporativo), IVA 16 % + ISH 3 %, estados válidos y fechas
  coherentes (registro → confirmación → check-in → check-out).
- **Realismo:** caída por la pandemia en 2020 y recuperación gradual, temporadas altas (verano, Semana Santa calculada
  por año, diciembre), el asistente de IA como canal solo desde 2024, y la espera en recepción baja de ~23 min a ~7 min
  cuando se adopta el registro digital (agosto de 2025, **simulado**).

| | |
|---|---|
| Reservaciones | 2,000 (1,890 finalizadas, 110 canceladas) |
| Clientes distintos | 993 |
| Por año | 2020: 155 · 2021: 250 · 2022: 267 · 2023: 297 · 2024: 333 · 2025: 380 · 2026: 318 |
| Por canal | Manual 1,145 · Recepción (sin reservar) 633 · Asistente IA 222 |
| Perfiles ocultos | Ocasional 844 · Corporativo 541 · Frecuente 315 · Alta gama 154 · Familia 146 |

La columna `perfil_simulado` es la «verdad» con la que se generó cada cliente. **El modelo nunca la usa**: sirve para
medir qué tan bien la recupera (pureza).

---

## 7. Módulo de Machine Learning: segmentación de clientes con K-Means

### 7.1 Por qué K-Means
Es aprendizaje **no supervisado**: el hotel no tiene etiquetas de «tipo de cliente», solo su comportamiento. K-Means
agrupa clientes parecidos minimizando la distancia a su centroide; es rápido (~0.2 s con 960 clientes), interpretable
(cada centroide es un «cliente típico») y estándar en segmentación de mercados (RFM).

### 7.2 Pipeline (`ml/SegmentacionClientes.java`)
1. **Agregación por cliente** (correo). Solo reservaciones vendidas o canceladas; los clientes que solo cancelaron (33)
   se reportan aparte.
2. **9 variables** (RFM extendido para hotelería):

| Variable | Qué mide | Transformación | Peso |
|---|---|---|---|
| Frecuencia | estancias realizadas | log(1+x), z-score | 1.0 |
| Gasto total | ingreso por hospedaje (sin impuestos) | log(1+x), z-score | 1.0 |
| Tarifa promedio | gasto / noche (nivel de habitación) | z-score | 1.0 |
| Noches por estancia | duración promedio | z-score | 1.0 |
| Anticipación | días entre reservar y llegar | log(1+x), z-score | 1.0 |
| Personas | huéspedes por reservación | z-score | 1.0 |
| Llegadas entre semana | (lun–jue + 1) / (n + 2) — suavizado de Laplace | z-score | 0.6 |
| Cancelación | canceladas / (n + 1) — suavizado | z-score | 0.6 |
| Correo corporativo | 1 si no es Gmail, Hotmail, Outlook… | z-score | 1.0 |

   El logaritmo evita que unos pocos clientes de gasto muy alto dominen; la estandarización pone todas las variables en
   la misma escala; el suavizado evita que un cliente de una sola visita quede en 0 % o 100 % entre semana.
3. **K-Means++** (`ml/KMeans.java`): primer centroide al azar, los siguientes con probabilidad ∝ D(x)²; iteraciones de
   Lloyd (asignar → recalcular) hasta que nada cambie; **20 corridas** con semilla fija y se conserva la de menor inercia.
4. **Elección de k:** se prueban k = 2…8 y se calcula la **silueta** (`ml/Metricas.java`) y la inercia (codo).
   *k sugerido* = el mayor k cuya silueta queda a menos de 10 % de la mejor. Con los datos: silueta k=3 0.640,
   k=4 0.594, **k=5 0.601**, k=6 0.359 → k sugerido = 5 (la silueta se desploma después de 5).
5. **Interpretación automática:** cada centroide se compara con los demás (puntaje z entre grupos) y recibe el nombre
   de negocio con mayor puntaje (Corporativos, Frecuentes leales, Alta gama, Familias vacacionales, Ocasionales), con
   descripción y acciones de marketing.
6. **PCA 2D** (`ml/Pca.java`, método de la potencia) solo para dibujar el mapa: las dos componentes explican 78.4 %
   de la varianza (52.7 % + 25.7 %).
7. **Persistencia:** el segmento de cada cliente se guarda en `segmento_cliente`; recepción lo muestra al validar el
   código (por ejemplo, «Frecuentes leales» → bienvenida personalizada).

### 7.3 Resultados con el histórico (k = 5)
| Segmento | Clientes | % del ingreso | Perfil (promedios) |
|---|---|---|---|
| Alta gama | 72 (7.5 %) | 33.0 % | 2.1 estancias, $3,056/noche, 4.4 noches, reserva 45 días antes |
| Corporativos | 70 (7.3 %) | 17.3 % | 7.4 estancias, 1 persona, 89 % entre semana, 100 % correo de empresa |
| Ocasionales | 682 (71 %) | 17.3 % | 1.2 estancias, 1.4 noches, sin anticipación (llegan a recepción) |
| Familias vacacionales | 84 (8.8 %) | 17.1 % | 3.7 personas, 4.3 noches, reserva 50 días antes |
| Frecuentes leales | 52 (5.4 %) | 15.3 % | 5.7 estancias, en pareja, fines de semana |

**Validación:** pureza de **98.96 %** contra los perfiles ocultos (solo 10 familias de 3 personas que eligieron suite
quedaron en «Alta gama», lo cual es razonable). El mismo análisis con scikit-learn da los mismos grupos.
Lectura para el gerente: el 15 % de los clientes (Alta gama + Corporativos) genera la mitad del ingreso, y el 71 % son
ocasionales que solo aportan 17 %: la mayor oportunidad es convertir ocasionales en frecuentes.

### 7.4 Pruebas
- `SegmentacionClientesTests` (unitarias, sin Spring): dos grupos evidentes, determinismo, pureza > 95 % y que
  «Corporativos» contenga solo corporativos.
- `GerenciaApiTests`: carga de las 2,000 filas, analítica por año/mes/canal/espera, endpoint con k = 5 (5 perfiles,
  silueta > 0.4), reentrenar con k = 3, k inválido → 400, permisos.

---

## 8. API nueva

| Método y ruta | Rol | Descripción |
|---|---|---|
| `POST /api/llegadas` | Huésped | Registro de llegada → Pendiente de pago + código |
| `GET /api/llegadas/mias` · `GET /api/llegadas/{codigo}` · `PATCH /api/llegadas/{id}/cancelar` | Huésped | Sus registros |
| `GET /api/recepcion/tablero?idHotel=` | Recep., Admin | Cola (pendientes, por ingresar, hospedados) + indicadores de tiempo |
| `GET /api/recepcion/buscar?codigo=` | Recep., Admin | LLG-… (registro) o HP-… / RES-… (reservación) |
| `POST /api/recepcion/registros` | Recep., Admin | Llegada capturada en mostrador |
| `GET /api/recepcion/registros/{id}/habitaciones` | Recep., Admin | Habitaciones listas (y en limpieza) para ese huésped |
| `PATCH /api/recepcion/registros/{id}/asignar · /liberar · /pago · /check-in · /check-out · /cancelar` | Recep., Admin | Transiciones (validadas) |
| `GET /api/recepcion/habitaciones` · `PATCH /api/recepcion/habitaciones/{id}/estado` | Recep., Admin | Tablero y cambios manuales |
| `GET /api/gerencia/analitica?idHotel=` | Gerente, Admin | Histórico por año, mes, canal, tipo, sucursal, día y espera |
| `GET /api/gerencia/segmentacion?k=` · `POST /api/gerencia/segmentacion/entrenar?k=` | Gerente, Admin | Modelo K-Means |
| `GET/PUT/DELETE /api/admin/configuracion[/{clave}]` · `GET /api/admin/configuracion/estados` | Admin | Parámetros y transiciones |
| `POST /api/usuarios/personal` | Admin | Alta de personal con rol |

---

## 9. Limitaciones y trabajo futuro
- Los datos 2020–2026 son **simulados**; con datos reales conviene revisar las variables y los pesos del modelo.
- El código QR del registro de llegada (en lugar del código de texto) y la firma digital del huésped quedan como mejora.
- Extender estancia y cambiar de habitación después del pago se hacen hoy cancelando y registrando de nuevo.
- El modelo se recalcula bajo demanda (botón *Reentrenar*); para miles de clientes conviene programarlo de noche.
