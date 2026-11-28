-- =====================================================================
--  Sistema de Gestión de Hoteles - Script MySQL
--  Opcional: la aplicación crea estas tablas sola (spring.jpa.hibernate.ddl-auto=update).
--  Úsalo si quieres crear la base de datos a mano o documentarla en el reporte.
-- =====================================================================
CREATE DATABASE IF NOT EXISTS hoteles_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE hoteles_db;

-- ---------------------------------------------------------------------
--  Tablas  (HOTEL 1:N HABITACION N:1 TIPO_HABITACION)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hotel (
    id_hotel   BIGINT       NOT NULL AUTO_INCREMENT,
    nombre     VARCHAR(120) NOT NULL,
    direccion  VARCHAR(200) NOT NULL,
    ciudad     VARCHAR(100) NOT NULL,
    telefono   VARCHAR(20)  NOT NULL,
    correo     VARCHAR(120) NOT NULL,
    activo     BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id_hotel)
);

CREATE TABLE IF NOT EXISTS tipo_habitacion (
    id_tipo      BIGINT        NOT NULL AUTO_INCREMENT,
    nombre       VARCHAR(80)   NOT NULL,
    capacidad    INT           NOT NULL,
    descripcion  VARCHAR(500)  NOT NULL,
    precio_base  DECIMAL(10,2) NOT NULL,
    PRIMARY KEY (id_tipo),
    CONSTRAINT uk_tipo_nombre        UNIQUE (nombre),
    CONSTRAINT ck_tipo_capacidad     CHECK (capacidad > 0),
    CONSTRAINT ck_tipo_precio_base   CHECK (precio_base >= 0)
);

CREATE TABLE IF NOT EXISTS habitacion (
    id_habitacion BIGINT      NOT NULL AUTO_INCREMENT,
    id_hotel      BIGINT      NOT NULL,
    id_tipo       BIGINT      NOT NULL,
    numero        VARCHAR(10) NOT NULL,
    piso          INT         NOT NULL,
    estado        VARCHAR(20) NOT NULL DEFAULT 'Disponible',
    precio_noche  DECIMAL(10,2) NULL,     -- tarifa propia (NULL = la del tipo)
    capacidad     INT          NULL,      -- capacidad propia (NULL = la del tipo)
    descripcion   VARCHAR(500) NULL,      -- descripción propia (NULL = la del tipo)
    imagen        VARCHAR(120) NULL,      -- archivo de la foto en app.uploads.dir/habitaciones
    PRIMARY KEY (id_habitacion),
    -- el número puede repetirse en distintos hoteles, pero no dentro del mismo hotel
    CONSTRAINT uk_habitacion_hotel_numero UNIQUE (id_hotel, numero),
    CONSTRAINT fk_habitacion_hotel FOREIGN KEY (id_hotel) REFERENCES hotel (id_hotel),
    CONSTRAINT fk_habitacion_tipo  FOREIGN KEY (id_tipo)  REFERENCES tipo_habitacion (id_tipo),
    CONSTRAINT ck_habitacion_piso   CHECK (piso >= 0),
    CONSTRAINT ck_habitacion_estado CHECK (estado IN ('Disponible', 'Reservada', 'Ocupada', 'Limpieza', 'Mantenimiento'))
);

-- USUARIO: cuentas de acceso (Proyecto 07). La contraseña se guarda SOLO como hash BCrypt.
CREATE TABLE IF NOT EXISTS usuario (
    id_usuario                BIGINT       NOT NULL AUTO_INCREMENT,
    nombre                    VARCHAR(80)  NOT NULL,
    apellidos                 VARCHAR(80)  NOT NULL,
    correo                    VARCHAR(120) NOT NULL,
    telefono                  VARCHAR(20)  NULL,
    password_hash             VARCHAR(100) NOT NULL,
    rol                       VARCHAR(20)  NOT NULL DEFAULT 'HUESPED',
    verificado                BOOLEAN      NOT NULL DEFAULT FALSE,
    activo                    BOOLEAN      NOT NULL DEFAULT TRUE,
    version_token             INT          NOT NULL DEFAULT 0,
    intentos_fallidos         INT          NOT NULL DEFAULT 0,
    bloqueado_hasta           DATETIME     NULL,
    token_verificacion        VARCHAR(64)  NULL,   -- SHA-256 del token del enlace
    token_verificacion_expira DATETIME     NULL,
    fecha_registro            DATETIME     NOT NULL,
    ultimo_acceso             DATETIME     NULL,
    PRIMARY KEY (id_usuario),
    CONSTRAINT uk_usuario_correo UNIQUE (correo),
    CONSTRAINT ck_usuario_rol CHECK (rol IN ('ADMIN', 'GERENTE', 'RECEPCIONISTA', 'HUESPED'))   -- HUESPED = CUSTOMER
);

-- RESERVACION N:1 HABITACION  (una habitación puede tener muchas reservaciones en fechas distintas)
CREATE TABLE IF NOT EXISTS reservacion (
    id_reservacion   BIGINT        NOT NULL AUTO_INCREMENT,
    folio            VARCHAR(20)   NOT NULL,
    id_habitacion    BIGINT        NOT NULL,
    id_usuario       BIGINT        NULL,          -- cuenta que hizo la reservación
    nombre_huesped   VARCHAR(120)  NOT NULL,
    correo_huesped   VARCHAR(120)  NOT NULL,
    telefono_huesped VARCHAR(20)   NULL,
    huespedes        INT           NOT NULL,
    fecha_entrada    DATE          NOT NULL,
    fecha_salida     DATE          NOT NULL,
    noches           INT           NOT NULL,
    precio_noche     DECIMAL(10,2) NOT NULL,
    subtotal         DECIMAL(12,2) NULL,          -- tarifa × noches (sin impuestos)
    impuestos        DECIMAL(12,2) NULL,          -- IVA 16 % + ISH 3 %
    total            DECIMAL(12,2) NOT NULL,      -- precio final
    estado           VARCHAR(20)   NOT NULL DEFAULT 'Confirmada',
    codigo_confirmacion VARCHAR(20) NULL,         -- se genera al confirmar (pago aprobado o admin)
    retencion_expira DATETIME      NULL,          -- habitación retenida mientras se paga
    fecha_confirmacion DATETIME    NULL,
    fecha_check_in   DATETIME      NULL,
    fecha_check_out  DATETIME      NULL,
    fecha_cancelacion DATETIME     NULL,
    origen           VARCHAR(20)   NOT NULL DEFAULT 'Manual',
    notas            VARCHAR(300)  NULL,
    fecha_registro   DATETIME      NOT NULL,
    PRIMARY KEY (id_reservacion),
    CONSTRAINT uk_reservacion_folio UNIQUE (folio),
    CONSTRAINT uk_reservacion_confirmacion UNIQUE (codigo_confirmacion),
    CONSTRAINT fk_reservacion_habitacion FOREIGN KEY (id_habitacion) REFERENCES habitacion (id_habitacion),
    CONSTRAINT fk_reservacion_usuario FOREIGN KEY (id_usuario) REFERENCES usuario (id_usuario),
    CONSTRAINT ck_reservacion_fechas   CHECK (fecha_salida > fecha_entrada),
    CONSTRAINT ck_reservacion_huespedes CHECK (huespedes > 0),
    CONSTRAINT ck_reservacion_estado   CHECK (estado IN ('Pendiente de pago', 'Confirmada', 'Hospedada', 'Finalizada',
                                                         'Cancelada', 'Pago rechazado', 'Expirada')),
    CONSTRAINT ck_reservacion_origen   CHECK (origen IN ('Manual', 'Asistente IA', 'Recepción')),
    INDEX ix_reservacion_habitacion_fechas (id_habitacion, fecha_entrada, fecha_salida)
);

-- PAGO N:1 RESERVACION: intentos de cobro con Stripe (modo de prueba) o con la simulación local.
-- Nunca se guarda el número de tarjeta: solo la marca y los últimos 4 dígitos.
CREATE TABLE IF NOT EXISTS pago (
    id_pago             BIGINT        NOT NULL AUTO_INCREMENT,
    id_reservacion      BIGINT        NOT NULL,
    proveedor           VARCHAR(20)   NOT NULL,           -- 'Stripe' | 'Simulación'
    referencia          VARCHAR(80)   NOT NULL,           -- id del PaymentIntent (pi_...) o sim_...
    monto               DECIMAL(12,2) NOT NULL,
    moneda              VARCHAR(3)    NOT NULL DEFAULT 'MXN',
    estado              VARCHAR(20)   NOT NULL,           -- PENDIENTE | APROBADO | RECHAZADO | CANCELADO | REEMBOLSADO
    marca_tarjeta       VARCHAR(20)   NULL,
    ultimos4            VARCHAR(4)    NULL,
    mensaje             VARCHAR(300)  NULL,
    numero_recibo       VARCHAR(30)   NULL,
    id_reembolso        VARCHAR(80)   NULL,
    fecha_creacion      DATETIME      NOT NULL,
    fecha_actualizacion DATETIME      NULL,
    PRIMARY KEY (id_pago),
    CONSTRAINT uk_pago_referencia UNIQUE (referencia),
    CONSTRAINT uk_pago_recibo UNIQUE (numero_recibo),
    CONSTRAINT fk_pago_reservacion FOREIGN KEY (id_reservacion) REFERENCES reservacion (id_reservacion),
    INDEX ix_pago_reservacion (id_reservacion)
);

-- =====================================================================
--  PROYECTO 09 — Recepción, roles, configuración y Machine Learning
-- =====================================================================

-- REGISTRO_HUESPED: llegada de un huésped (flujo de recepción). Nace 'Pendiente de pago' y en fecha_registro EMPIEZA
-- a contar el tiempo de estancia. Al asignar habitación se crea la RESERVACION (origen 'Recepción') que alimenta
-- ocupación, ingresos y reportes.
--   REGISTRO_HUESPED N:1 HOTEL · N:1 HABITACION · 1:1 RESERVACION · N:1 USUARIO (huésped) · N:1 USUARIO (recepcionista)
CREATE TABLE IF NOT EXISTS registro_huesped (
    id_registro       BIGINT        NOT NULL AUTO_INCREMENT,
    codigo            VARCHAR(20)   NOT NULL,             -- LLG-XXXXX, lo muestra el huésped en recepción
    id_usuario        BIGINT        NULL,                 -- cuenta del huésped (NULL si llegó sin cuenta)
    nombre_huesped    VARCHAR(120)  NOT NULL,
    correo_huesped    VARCHAR(120)  NOT NULL,
    telefono_huesped  VARCHAR(20)   NULL,
    empresa           VARCHAR(120)  NULL,
    huespedes         INT           NOT NULL,
    noches            INT           NOT NULL,
    id_hotel          BIGINT        NULL,
    tipo_solicitado   VARCHAR(60)   NULL,
    estado            VARCHAR(20)   NOT NULL DEFAULT 'Pendiente de pago',
    origen            VARCHAR(20)   NOT NULL DEFAULT 'AUTORREGISTRO',   -- AUTORREGISTRO | RECEPCION
    id_habitacion     BIGINT        NULL,
    id_reservacion    BIGINT        NULL,
    id_atendio        BIGINT        NULL,                 -- recepcionista
    metodo_pago       VARCHAR(30)   NULL,                 -- Efectivo | Tarjeta en terminal | Transferencia | Tarjeta en línea
    referencia_pago   VARCHAR(60)   NULL,
    monto_pagado      DECIMAL(12,2) NULL,
    notas             VARCHAR(300)  NULL,
    fecha_registro    DATETIME      NOT NULL,             -- inicio del tiempo de estancia
    limite_pago       DATETIME      NULL,                 -- sin pago a esta hora → 'Expirado'
    fecha_asignacion  DATETIME      NULL,
    fecha_pago        DATETIME      NULL,
    fecha_check_in    DATETIME      NULL,
    fecha_check_out   DATETIME      NULL,
    fecha_cancelacion DATETIME      NULL,
    PRIMARY KEY (id_registro),
    CONSTRAINT uk_registro_codigo UNIQUE (codigo),
    CONSTRAINT uk_registro_reservacion UNIQUE (id_reservacion),
    CONSTRAINT fk_registro_usuario FOREIGN KEY (id_usuario) REFERENCES usuario (id_usuario),
    CONSTRAINT fk_registro_hotel FOREIGN KEY (id_hotel) REFERENCES hotel (id_hotel),
    CONSTRAINT fk_registro_habitacion FOREIGN KEY (id_habitacion) REFERENCES habitacion (id_habitacion),
    CONSTRAINT fk_registro_reservacion FOREIGN KEY (id_reservacion) REFERENCES reservacion (id_reservacion),
    CONSTRAINT fk_registro_atendio FOREIGN KEY (id_atendio) REFERENCES usuario (id_usuario),
    CONSTRAINT ck_registro_estado CHECK (estado IN ('Pendiente de pago', 'Pagado', 'Hospedado', 'Finalizado', 'Cancelado', 'Expirado')),
    CONSTRAINT ck_registro_personas CHECK (huespedes BETWEEN 1 AND 10),
    CONSTRAINT ck_registro_noches CHECK (noches BETWEEN 1 AND 30),
    INDEX ix_registro_estado (estado),
    INDEX ix_registro_correo (correo_huesped)
);

-- PARAMETRO_SISTEMA: configuración que el ADMINISTRADOR cambia en caliente (si falta, se usa el valor por defecto)
CREATE TABLE IF NOT EXISTS parametro_sistema (
    clave               VARCHAR(60)  NOT NULL,   -- recepcion.minutos-tolerancia-pago, ml.k-segmentos, ...
    valor               VARCHAR(120) NOT NULL,
    fecha_actualizacion DATETIME     NULL,
    actualizado_por     VARCHAR(120) NULL,
    PRIMARY KEY (clave)
);

-- SEGMENTO_CLIENTE: último segmento asignado por el modelo K-Means a cada cliente (por correo)
CREATE TABLE IF NOT EXISTS segmento_cliente (
    id_segmento_cliente BIGINT        NOT NULL AUTO_INCREMENT,
    correo              VARCHAR(120)  NOT NULL,
    nombre              VARCHAR(120)  NOT NULL,
    grupo               INT           NOT NULL,     -- 0..k-1
    segmento            VARCHAR(60)   NOT NULL,     -- Corporativos, Frecuentes leales, Alta gama, Familias vacacionales, Ocasionales
    estancias           INT           NOT NULL,
    gasto               DECIMAL(14,2) NOT NULL,
    fecha_calculo       DATETIME      NOT NULL,
    PRIMARY KEY (id_segmento_cliente),
    CONSTRAINT uk_segmento_correo UNIQUE (correo)
);

-- ---------------------------------------------------------------------
--  MIGRACIÓN (solo si creaste la base con una versión ANTERIOR de este script):
--  las CHECK viejas no aceptan los roles, estados y orígenes nuevos. El backend intenta quitarlas solo al arrancar
--  (MigracionEsquema.java); si no pudo, ejecuta estas líneas una vez.
-- ---------------------------------------------------------------------
-- ALTER TABLE usuario DROP CHECK ck_usuario_rol;
-- ALTER TABLE usuario ADD CONSTRAINT ck_usuario_rol CHECK (rol IN ('ADMIN', 'GERENTE', 'RECEPCIONISTA', 'HUESPED'));
-- ALTER TABLE habitacion DROP CHECK ck_habitacion_estado;
-- ALTER TABLE habitacion ADD CONSTRAINT ck_habitacion_estado CHECK (estado IN ('Disponible', 'Reservada', 'Ocupada', 'Limpieza', 'Mantenimiento'));
-- ALTER TABLE reservacion DROP CHECK ck_reservacion_origen;
-- ALTER TABLE reservacion ADD CONSTRAINT ck_reservacion_origen CHECK (origen IN ('Manual', 'Asistente IA', 'Recepción'));
-- ALTER TABLE reservacion DROP CHECK ck_reservacion_estado;
-- ALTER TABLE reservacion ADD CONSTRAINT ck_reservacion_estado CHECK (estado IN ('Pendiente de pago', 'Confirmada',
--     'Hospedada', 'Finalizada', 'Cancelada', 'Pago rechazado', 'Expirada'));

-- ---------------------------------------------------------------------
--  Datos de ejemplo (solo si las tablas están vacías)
-- ---------------------------------------------------------------------
INSERT INTO hotel (nombre, direccion, ciudad, telefono, correo, activo)
SELECT * FROM (
    SELECT 'Hotel Paraíso' AS nombre, 'Av. Costera Miguel Alemán 120' AS direccion, 'Acapulco' AS ciudad, '7441234567' AS telefono, 'contacto@hotelparaiso.mx' AS correo, TRUE AS activo
    UNION ALL SELECT 'Hotel Paraíso Ejecutivo', 'Paseo de la Reforma 450', 'Ciudad de México', '5555123456', 'ejecutivo@hotelparaiso.mx', TRUE
    UNION ALL SELECT 'Hotel Paraíso Norte', 'Blvd. Aeropuerto 800', 'Monterrey', '8187654321', 'norte@hotelparaiso.mx', FALSE
) AS datos
WHERE NOT EXISTS (SELECT 1 FROM hotel);

INSERT INTO tipo_habitacion (nombre, capacidad, descripcion, precio_base)
SELECT * FROM (
    SELECT 'Sencilla' AS nombre, 1 AS capacidad, 'Una cama individual, baño privado y escritorio.' AS descripcion, 850.00 AS precio_base
    UNION ALL SELECT 'Doble', 2, 'Dos camas individuales o una matrimonial, aire acondicionado y TV.', 1250.00
    UNION ALL SELECT 'Familiar', 4, 'Dos camas matrimoniales, sala pequeña y frigobar.', 1800.00
    UNION ALL SELECT 'Suite', 3, 'Cama king size, sala, jacuzzi y vista panorámica.', 2900.00
) AS datos
WHERE NOT EXISTS (SELECT 1 FROM tipo_habitacion);

INSERT INTO habitacion (id_hotel, id_tipo, numero, piso, estado)
SELECT h.id_hotel, t.id_tipo, d.numero, d.piso, d.estado
FROM (
    SELECT 'Hotel Paraíso' AS hotel, 'Sencilla' AS tipo, '101' AS numero, 1 AS piso, 'Disponible' AS estado
    UNION ALL SELECT 'Hotel Paraíso', 'Doble',    '102', 1, 'Ocupada'
    UNION ALL SELECT 'Hotel Paraíso', 'Doble',    '201', 2, 'Disponible'
    UNION ALL SELECT 'Hotel Paraíso', 'Familiar', '202', 2, 'Mantenimiento'
    UNION ALL SELECT 'Hotel Paraíso', 'Suite',    '301', 3, 'Disponible'
    UNION ALL SELECT 'Hotel Paraíso Ejecutivo', 'Sencilla', '101', 1, 'Disponible'
    UNION ALL SELECT 'Hotel Paraíso Ejecutivo', 'Doble',    '102', 1, 'Disponible'
    UNION ALL SELECT 'Hotel Paraíso Ejecutivo', 'Suite',    '501', 5, 'Ocupada'
    UNION ALL SELECT 'Hotel Paraíso Ejecutivo', 'Suite',    '502', 5, 'Disponible'
    UNION ALL SELECT 'Hotel Paraíso Norte', 'Doble',    '101', 1, 'Disponible'
    UNION ALL SELECT 'Hotel Paraíso Norte', 'Familiar', '102', 1, 'Disponible'
) AS d
JOIN hotel h ON h.nombre = d.hotel
JOIN tipo_habitacion t ON t.nombre = d.tipo
WHERE NOT EXISTS (SELECT 1 FROM habitacion);

-- ---------------------------------------------------------------------
--  Historia 4: habitaciones disponibles (solo hoteles activos)
-- ---------------------------------------------------------------------
SELECT
    h.nombre AS hotel,
    ha.numero AS habitacion,
    ha.piso,
    t.nombre AS tipo,
    t.capacidad,
    t.precio_base
FROM habitacion ha
INNER JOIN hotel h
    ON ha.id_hotel = h.id_hotel
INNER JOIN tipo_habitacion t
    ON ha.id_tipo = t.id_tipo
WHERE ha.estado = 'Disponible'
  AND h.activo = TRUE;

-- ---------------------------------------------------------------------
--  Historia 5: habitaciones por hotel y tipo
-- ---------------------------------------------------------------------
SELECT
    h.nombre AS hotel,
    ha.numero AS habitacion,
    ha.piso,
    ha.estado,
    t.nombre AS tipo,
    t.capacidad,
    t.precio_base
FROM habitacion ha
INNER JOIN hotel h
    ON ha.id_hotel = h.id_hotel
INNER JOIN tipo_habitacion t
    ON ha.id_tipo = t.id_tipo
ORDER BY h.nombre, ha.numero;

-- ---------------------------------------------------------------------
--  Consulta opcional: habitaciones disponibles por hotel
-- ---------------------------------------------------------------------
SELECT
    h.nombre AS hotel,
    COUNT(ha.id_habitacion) AS habitaciones_disponibles
FROM hotel h
INNER JOIN habitacion ha
    ON h.id_hotel = ha.id_hotel
WHERE ha.estado = 'Disponible'
GROUP BY h.id_hotel, h.nombre;

-- ---------------------------------------------------------------------
--  Reservaciones: ¿la habitación está libre del :entrada al :salida?
--  (dos rangos se cruzan si entrada_existente < salida_nueva Y salida_existente > entrada_nueva)
-- ---------------------------------------------------------------------
SELECT COUNT(*) AS reservaciones_que_se_cruzan
FROM reservacion r
WHERE r.id_habitacion = 3
  AND (r.estado IN ('Confirmada', 'Hospedada')
       OR (r.estado = 'Pendiente de pago' AND r.retencion_expira > NOW()))   -- retención vigente
  AND r.fecha_entrada < '2026-11-05'
  AND r.fecha_salida  > '2026-11-02';

-- ---------------------------------------------------------------------
--  Reservaciones: habitaciones libres para un rango de fechas
-- ---------------------------------------------------------------------
SELECT h.nombre AS hotel, ha.numero AS habitacion, t.nombre AS tipo, t.capacidad,
       t.precio_base, DATEDIFF('2026-11-05', '2026-11-02') * t.precio_base AS total_estancia
FROM habitacion ha
INNER JOIN hotel h ON ha.id_hotel = h.id_hotel
INNER JOIN tipo_habitacion t ON ha.id_tipo = t.id_tipo
WHERE h.activo = TRUE
  AND ha.estado <> 'Mantenimiento'
  AND t.capacidad >= 2
  AND NOT EXISTS (
      SELECT 1 FROM reservacion r
      WHERE r.id_habitacion = ha.id_habitacion
        AND (r.estado IN ('Confirmada', 'Hospedada')
             OR (r.estado = 'Pendiente de pago' AND r.retencion_expira > NOW()))
        AND r.fecha_entrada < '2026-11-05'
        AND r.fecha_salida  > '2026-11-02')
ORDER BY t.precio_base, h.nombre, ha.numero;

-- ---------------------------------------------------------------------
--  Consulta nueva: reservaciones vigentes por hotel (JOIN + WHERE + COUNT + SUM + GROUP BY)
-- ---------------------------------------------------------------------
SELECT h.nombre AS hotel,
       COUNT(r.id_reservacion) AS reservaciones,
       SUM(r.noches) AS noches,
       SUM(r.total) AS ingresos
FROM reservacion r
INNER JOIN habitacion ha ON r.id_habitacion = ha.id_habitacion
INNER JOIN hotel h ON ha.id_hotel = h.id_hotel
WHERE r.estado IN ('Confirmada', 'Hospedada', 'Finalizada')
GROUP BY h.id_hotel, h.nombre
ORDER BY h.nombre;

-- ---------------------------------------------------------------------
--  Indicadores (Reportes): ocupación, ADR y RevPAR de un periodo por sucursal
--  (el sistema los calcula en AdminService por noche hospedada; esta es la versión simplificada en SQL)
-- ---------------------------------------------------------------------
SELECT h.nombre AS sucursal,
       SUM(r.noches)                                    AS noches_vendidas,
       SUM(COALESCE(r.subtotal, r.total))               AS ingreso_habitaciones,
       SUM(COALESCE(r.subtotal, r.total)) / SUM(r.noches) AS adr
FROM reservacion r
INNER JOIN habitacion ha ON r.id_habitacion = ha.id_habitacion
INNER JOIN hotel h ON ha.id_hotel = h.id_hotel
WHERE r.estado IN ('Confirmada', 'Hospedada', 'Finalizada')
  AND r.fecha_entrada >= DATE_SUB(CURDATE(), INTERVAL 30 DAY)
GROUP BY h.id_hotel, h.nombre;

-- =====================================================================
--  Proyecto 09 — consultas de recepción y gerencia
-- =====================================================================

-- Cola de recepción: registros activos con minutos desde el registro (control de tiempos)
SELECT g.codigo, g.nombre_huesped, g.estado, h.nombre AS hotel, ha.numero AS habitacion,
       TIMESTAMPDIFF(MINUTE, g.fecha_registro, NOW()) AS minutos_desde_registro,
       g.limite_pago
FROM registro_huesped g
LEFT JOIN hotel h ON h.id_hotel = g.id_hotel
LEFT JOIN habitacion ha ON ha.id_habitacion = g.id_habitacion
WHERE g.estado IN ('Pendiente de pago', 'Pagado', 'Hospedado')
ORDER BY g.fecha_registro;

-- Espera promedio en recepción por año (registro → check-in): mide la reducción de tiempos
SELECT YEAR(g.fecha_registro) AS anio, COUNT(*) AS llegadas,
       ROUND(AVG(TIMESTAMPDIFF(MINUTE, g.fecha_registro, g.fecha_check_in)), 1) AS espera_promedio_min
FROM registro_huesped g
WHERE g.fecha_check_in IS NOT NULL
GROUP BY YEAR(g.fecha_registro)
ORDER BY anio;

-- Ingreso por año (sin impuestos, por fecha de llegada; el sistema lo reconoce por noche)
SELECT YEAR(r.fecha_entrada) AS anio, COUNT(*) AS reservaciones, SUM(r.noches) AS noches,
       SUM(COALESCE(r.subtotal, r.total)) AS ingreso,
       SUM(COALESCE(r.subtotal, r.total)) / SUM(r.noches) AS adr
FROM reservacion r
WHERE r.estado IN ('Confirmada', 'Hospedada', 'Finalizada')
GROUP BY YEAR(r.fecha_entrada)
ORDER BY anio;

-- Variables del modelo K-Means por cliente (lo que agrega SegmentacionClientes.java antes de estandarizar)
SELECT r.correo_huesped AS cliente,
       SUM(r.estado <> 'Cancelada')                                               AS frecuencia,
       SUM(CASE WHEN r.estado <> 'Cancelada' THEN COALESCE(r.subtotal, r.total) END) AS gasto,
       SUM(CASE WHEN r.estado <> 'Cancelada' THEN COALESCE(r.subtotal, r.total) END)
         / NULLIF(SUM(CASE WHEN r.estado <> 'Cancelada' THEN r.noches END), 0)       AS tarifa_promedio,
       AVG(r.noches)                                                              AS noches_promedio,
       AVG(GREATEST(DATEDIFF(r.fecha_entrada, DATE(r.fecha_registro)), 0))        AS anticipacion,
       AVG(r.huespedes)                                                           AS personas,
       (SUM(WEEKDAY(r.fecha_entrada) <= 3) + 1) / (COUNT(*) + 2)                 AS entre_semana,
       SUM(r.estado = 'Cancelada') / (COUNT(*) + 1)                               AS cancelacion
FROM reservacion r
WHERE r.estado IN ('Confirmada', 'Hospedada', 'Finalizada', 'Cancelada')
GROUP BY r.correo_huesped
HAVING frecuencia > 0;

-- Perfiles encontrados por el modelo (después de entrenarlo en la pantalla del gerente)
SELECT segmento, COUNT(*) AS clientes, SUM(gasto) AS ingreso, ROUND(AVG(estancias), 2) AS estancias_promedio
FROM segmento_cliente
GROUP BY segmento
ORDER BY ingreso DESC;
