-- PICAN 1.0.0 - Carga inicial: UEB
-- Ejecutar el archivo COMPLETO una sola vez en una base NUEVA, vacia,
-- con propietario pican_app. Conectarse como postgres o pican_app.
-- No ejecutar en postgres ni en una base que ya tenga datos.
-- La modalidad y el administrador se crean desde PICAN, no desde SQL.
-- Fuente: scripts originales de PICAN 1.0.0, reunidos en una transaccion.
BEGIN;
SET LOCAL ROLE pican_app;
SET LOCAL search_path = public;

DO $$
BEGIN
    IF current_database() IN ('postgres', 'template0', 'template1') THEN
        RAISE EXCEPTION 'Seleccione una base nueva de PICAN, no una base del sistema.';
    END IF;
    IF EXISTS (SELECT 1 FROM pg_catalog.pg_tables WHERE schemaname = 'public') THEN
        RAISE EXCEPTION 'La base ya contiene tablas. No se modifica ninguna informacion.';
    END IF;
END $$;

-- ===== 01_schema.sql =====
-- PICAN - Esquema común para UEB y central (PostgreSQL 17).
-- Ejecutar en cada base de datos nueva, no en la base postgres del sistema.


-- 1. Configuración, usuarios y catálogos.
CREATE TABLE municipio (
    codigo_municipio VARCHAR(30) PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL UNIQUE
);

CREATE TABLE ueb (
    codigo_ueb VARCHAR(40) PRIMARY KEY,
    nombre VARCHAR(150) NOT NULL,
    codigo_municipio VARCHAR(30) NOT NULL REFERENCES municipio,
    produce_huevos BOOLEAN NOT NULL,
    produce_carne BOOLEAN NOT NULL,
    naves_totales INTEGER NOT NULL CHECK (naves_totales >= 0),
    naves_ponedoras INTEGER NOT NULL CHECK (naves_ponedoras >= 0),
    capacidad_gallinas INTEGER NOT NULL CHECK (capacidad_gallinas >= 0),
    equipos_bombeo INTEGER NOT NULL CHECK (equipos_bombeo >= 0),
    tractores INTEGER NOT NULL CHECK (tractores >= 0),
    camiones INTEGER NOT NULL CHECK (camiones >= 0),
    fecha_alta DATE NOT NULL DEFAULT CURRENT_DATE,
    CHECK (produce_huevos OR produce_carne),
    CHECK (naves_ponedoras <= naves_totales)
);

CREATE TABLE instalacion (
    id_instalacion UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    modalidad VARCHAR(10) NOT NULL CHECK (modalidad IN ('UEB', 'CENTRAL')),
    codigo_ueb VARCHAR(40) REFERENCES ueb,
    fecha_configuracion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((modalidad = 'UEB' AND codigo_ueb IS NOT NULL)
        OR (modalidad = 'CENTRAL' AND codigo_ueb IS NULL))
);
-- La base puede estar sin configurar, pero nunca tener dos instalaciones.
CREATE UNIQUE INDEX uq_instalacion_unica ON instalacion ((1));

CREATE TABLE usuario (
    id_usuario UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_instalacion UUID NOT NULL REFERENCES instalacion,
    nombre VARCHAR(150) NOT NULL,
    nombre_usuario VARCHAR(80) NOT NULL,
    rol VARCHAR(30) NOT NULL CHECK (rol IN (
        'JEFE_UEB', 'ESPECIALISTA_PRODUCCION', 'ESPECIALISTA_ESTADISTICA', 'ADMINISTRADOR')),
    hash_contrasena TEXT NOT NULL CHECK (length(hash_contrasena) > 0),
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (id_instalacion, nombre_usuario)
);

CREATE TABLE producto (
    codigo_producto VARCHAR(20) PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    unidad VARCHAR(10) NOT NULL CHECK (unidad IN ('U', 'kg'))
);

CREATE TABLE destino (
    codigo_destino VARCHAR(40) PRIMARY KEY,
    nombre VARCHAR(150) NOT NULL UNIQUE
);

CREATE TABLE producto_destino (
    codigo_producto VARCHAR(20) REFERENCES producto,
    codigo_destino VARCHAR(40) REFERENCES destino,
    PRIMARY KEY (codigo_producto, codigo_destino)
);

CREATE TABLE auditoria (
    id_evento BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_usuario UUID REFERENCES usuario,
    fecha_hora TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    accion VARCHAR(80) NOT NULL,
    entidad VARCHAR(80) NOT NULL,
    referencia TEXT,
    resultado VARCHAR(40) NOT NULL,
    motivo TEXT,
    detalle JSONB
);

-- 2. Identidad y versiones de partes de producción y distribución.
CREATE TABLE registro (
    id_registro UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    codigo_ueb VARCHAR(40) NOT NULL REFERENCES ueb,
    tipo VARCHAR(15) NOT NULL CHECK (tipo IN ('PRODUCCION', 'DISTRIBUCION')),
    fecha DATE NOT NULL,
    codigo_producto VARCHAR(20),
    codigo_destino VARCHAR(40),
    FOREIGN KEY (codigo_producto, codigo_destino)
        REFERENCES producto_destino (codigo_producto, codigo_destino) MATCH FULL,
    CHECK ((tipo = 'PRODUCCION' AND codigo_producto IS NULL AND codigo_destino IS NULL)
        OR (tipo = 'DISTRIBUCION' AND codigo_producto IS NOT NULL AND codigo_destino IS NOT NULL))
);

CREATE UNIQUE INDEX uq_parte_diario ON registro (codigo_ueb, fecha)
    WHERE tipo = 'PRODUCCION';
CREATE UNIQUE INDEX uq_distribucion_diaria ON registro
    (codigo_ueb, fecha, codigo_producto, codigo_destino)
    WHERE tipo = 'DISTRIBUCION';

CREATE TABLE version_registro (
    id_registro UUID NOT NULL REFERENCES registro,
    numero_version INTEGER NOT NULL CHECK (numero_version > 0),
    gallinas_vivas BIGINT CHECK (gallinas_vivas >= 0),
    gallinas_muertas BIGINT CHECK (gallinas_muertas >= 0),
    huevos_producidos BIGINT CHECK (huevos_producidos >= 0),
    huevos_rotos BIGINT CHECK (huevos_rotos >= 0),
    pienso_kg NUMERIC(20, 3) CHECK (pienso_kg >= 0),
    carne_kg NUMERIC(20, 3) CHECK (carne_kg >= 0),
    cantidad_distribuida NUMERIC(20, 3) CHECK (cantidad_distribuida >= 0),
    observaciones TEXT,
    estado VARCHAR(30) NOT NULL CHECK (estado IN (
        'PENDIENTE_ENVIO', 'EXPORTADO', 'PENDIENTE_REVISION', 'ACEPTADO', 'RECHAZADO')),
    usuario_origen VARCHAR(150) NOT NULL,
    fecha_hora_origen TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    id_revisor UUID REFERENCES usuario,
    fecha_revision TIMESTAMPTZ,
    motivo_rechazo TEXT,
    datos_invalidos_json JSONB,
    PRIMARY KEY (id_registro, numero_version),
    CHECK (estado <> 'RECHAZADO' OR NULLIF(btrim(motivo_rechazo), '') IS NOT NULL),
    CHECK (datos_invalidos_json IS NULL OR estado = 'RECHAZADO')
);
-- Los informes solo pueden contar una versión aceptada de cada registro.
CREATE UNIQUE INDEX uq_version_aceptada ON version_registro (id_registro)
    WHERE estado = 'ACEPTADO';
CREATE INDEX ix_version_estado ON version_registro (estado);
CREATE INDEX ix_registro_fecha ON registro (fecha);

-- 3. Historial de archivos USB. El ID externo puede repetirse en reenvíos.
CREATE TABLE archivo_intercambio (
    id_operacion BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_archivo UUID,
    tipo VARCHAR(10) NOT NULL CHECK (tipo IN ('DATOS', 'RESPUESTA')),
    sentido VARCHAR(10) NOT NULL CHECK (sentido IN ('EXPORTAR', 'IMPORTAR')),
    codigo_ueb VARCHAR(40) REFERENCES ueb,
    id_usuario UUID NOT NULL REFERENCES usuario,
    fecha_hora TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ruta TEXT NOT NULL,
    version_formato INTEGER CHECK (version_formato > 0),
    resultado VARCHAR(40) NOT NULL,
    motivo TEXT
);
CREATE INDEX ix_archivo_id_externo ON archivo_intercambio (id_archivo);

CREATE TABLE detalle_intercambio (
    id_detalle BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_operacion BIGINT NOT NULL REFERENCES archivo_intercambio,
    id_registro_externo UUID NOT NULL,
    version_externa INTEGER NOT NULL CHECK (version_externa > 0),
    id_registro UUID,
    numero_version INTEGER,
    resultado VARCHAR(40) NOT NULL,
    decision VARCHAR(10) CHECK (decision IN ('ACEPTADO', 'RECHAZADO')),
    motivo TEXT,
    datos_invalidos_json JSONB,
    FOREIGN KEY (id_registro, numero_version)
        REFERENCES version_registro (id_registro, numero_version) MATCH FULL,
    CHECK (decision IS DISTINCT FROM 'RECHAZADO' OR NULLIF(btrim(motivo), '') IS NOT NULL),
    CHECK (id_registro IS NULL OR (id_registro = id_registro_externo AND numero_version = version_externa))
);
CREATE INDEX ix_detalle_operacion ON detalle_intercambio (id_operacion);
CREATE INDEX ix_detalle_identidad ON detalle_intercambio (id_registro_externo, version_externa);

-- 4. Planificación global y referencias históricas independientes.
CREATE TABLE plan_destino (
    anio INTEGER CHECK (anio BETWEEN 1 AND 9999),
    codigo_producto VARCHAR(20),
    codigo_destino VARCHAR(40),
    cantidad_planificada NUMERIC(20, 3) NOT NULL CHECK (cantidad_planificada >= 0),
    observaciones TEXT,
    id_usuario UUID REFERENCES usuario,
    fecha_hora TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    origen VARCHAR(20) NOT NULL CHECK (origen IN ('PROGRAMA_AVICOLA', 'MANUAL')),
    PRIMARY KEY (anio, codigo_producto, codigo_destino),
    FOREIGN KEY (codigo_producto, codigo_destino) REFERENCES producto_destino,
    CHECK (codigo_producto <> 'HUEVOS' OR cantidad_planificada = trunc(cantidad_planificada))
);

CREATE TABLE meta (
    anio INTEGER CHECK (anio BETWEEN 1 AND 9999),
    codigo_producto VARCHAR(20) REFERENCES producto,
    valor_meta NUMERIC(20, 3) NOT NULL CHECK (valor_meta >= 0),
    observaciones TEXT,
    id_usuario UUID REFERENCES usuario,
    fecha_hora TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    origen VARCHAR(20) NOT NULL CHECK (origen IN ('PROGRAMA_AVICOLA', 'MANUAL')),
    PRIMARY KEY (anio, codigo_producto),
    CHECK (codigo_producto <> 'HUEVOS' OR valor_meta = trunc(valor_meta))
);

CREATE TABLE referencia_historica (
    id_referencia BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tabla_origen SMALLINT NOT NULL CHECK (tabla_origen BETWEEN 1 AND 4),
    anio INTEGER NOT NULL CHECK (anio BETWEEN 1 AND 9999),
    renglon VARCHAR(200) NOT NULL,
    unidad_fuente VARCHAR(100) NOT NULL,
    valor NUMERIC(24, 6) NOT NULL,
    naturaleza VARCHAR(15) NOT NULL CHECK (naturaleza IN ('HISTORICO', 'PROYECCION')),
    conciliado BOOLEAN NOT NULL,
    fuente TEXT NOT NULL,
    nota TEXT,
    UNIQUE (tabla_origen, anio, renglon)
);

-- La fecha puede ser futura y los huevos rotos pueden superar a los producidos.
-- Las reglas que dependen de varias entidades (actividad, modalidad, permisos,
-- versiones consecutivas, transiciones y bloqueo) se implementan en Service.

-- ===== 02_catalogos.sql =====
-- Catálogos idénticos en las tres bases. Códigos internos estables.

INSERT INTO municipio (codigo_municipio, nombre) VALUES
    ('PINAR_DEL_RIO', 'Pinar del Río'),
    ('CONSOLACION_DEL_SUR', 'Consolación del Sur'),
    ('GUANE', 'Guane'),
    ('LA_PALMA', 'La Palma'),
    ('LOS_PALACIOS', 'Los Palacios'),
    ('MANTUA', 'Mantua'),
    ('MINAS_DE_MATAHAMBRE', 'Minas de Matahambre'),
    ('SAN_JUAN_Y_MARTINEZ', 'San Juan y Martínez'),
    ('SAN_LUIS', 'San Luis'),
    ('SANDINO', 'Sandino'),
    ('VINALES', 'Viñales')
ON CONFLICT (codigo_municipio) DO NOTHING;

INSERT INTO producto (codigo_producto, nombre, unidad) VALUES
    ('HUEVOS', 'Huevos', 'U'),
    ('CARNE', 'Carne de ave', 'kg')
ON CONFLICT (codigo_producto) DO NOTHING;

INSERT INTO destino (codigo_destino, nombre) VALUES
    ('BALANCE_NACIONAL', 'Balance Nacional'),
    ('CONSUMO_SOCIAL', 'Consumo Social (Salud y Educación)'),
    ('TURISMO', 'Turismo'),
    ('MERCADO_MLC', 'Mercado interno en MLC'),
    ('INDUSTRIA_LOCAL', 'Industria local'),
    ('AUTOABASTECIMIENTO_MUNICIPAL', 'Autoabastecimiento municipal')
ON CONFLICT (codigo_destino) DO NOTHING;

INSERT INTO producto_destino (codigo_producto, codigo_destino) VALUES
    ('HUEVOS', 'BALANCE_NACIONAL'),
    ('HUEVOS', 'CONSUMO_SOCIAL'),
    ('HUEVOS', 'TURISMO'),
    ('HUEVOS', 'MERCADO_MLC'),
    ('HUEVOS', 'INDUSTRIA_LOCAL'),
    ('HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL'),
    ('CARNE', 'AUTOABASTECIMIENTO_MUNICIPAL'),
    ('CARNE', 'MERCADO_MLC')
ON CONFLICT DO NOTHING;

-- Comprobar el resultado antes de confirmar la carga.
DO $$
BEGIN
    IF (SELECT count(*) FROM pg_catalog.pg_tables WHERE schemaname = 'public') <> 15
       OR (SELECT count(*) FROM municipio) <> 11
       OR (SELECT count(*) FROM producto) <> 2
       OR (SELECT count(*) FROM destino) <> 6
       OR (SELECT count(*) FROM producto_destino) <> 8
       OR (SELECT count(*) FROM referencia_historica) <> 0
       OR (SELECT count(*) FROM plan_destino) <> 0
       OR (SELECT count(*) FROM meta) <> 0
       OR (SELECT count(*) FROM instalacion) <> 0
       OR (SELECT count(*) FROM usuario) <> 0 THEN
        RAISE EXCEPTION 'La carga inicial no coincide con los valores esperados.';
    END IF;
END $$;
COMMIT;

-- Resumen de comprobacion (no modifica datos).
SELECT current_database() AS base,
       (SELECT count(*) FROM pg_catalog.pg_tables WHERE schemaname = 'public') AS tablas,
       (SELECT count(*) FROM municipio) AS municipios,
       (SELECT count(*) FROM producto) AS productos,
       (SELECT count(*) FROM destino) AS destinos,
       (SELECT count(*) FROM producto_destino) AS combinaciones,
       (SELECT count(*) FROM referencia_historica) AS referencias,
       (SELECT count(*) FROM plan_destino) AS planes,
       (SELECT count(*) FROM meta) AS metas;
