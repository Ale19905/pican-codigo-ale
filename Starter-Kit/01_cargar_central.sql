-- PICAN 1.0.0 - Carga inicial: CENTRAL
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

-- ===== 03_historicos.sql =====
-- Datos de referencia para la central. No representan partes diarios.
-- Fuente: tablas 1 a 4 del DCUS actualizado. Las proyecciones de carne
-- de la Tabla 3 se conservan como referencia, no como planes operativos.

INSERT INTO referencia_historica
    (tabla_origen, anio, renglon, unidad_fuente, valor, naturaleza, conciliado, fuente, nota)
VALUES
    (1, 2015, 'Naves', 'unidad', 221, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2015, 'Naves para ponedoras', 'unidad', 104, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2015, 'Equipos de bombeo', 'unidad', 31, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2015, 'Tractores', 'unidad', 41, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2015, 'Camiones', 'unidad', 56, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2016, 'Naves', 'unidad', 221, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2016, 'Naves para ponedoras', 'unidad', 104, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2016, 'Equipos de bombeo', 'unidad', 31, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2016, 'Tractores', 'unidad', 42, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2016, 'Camiones', 'unidad', 58, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2017, 'Naves', 'unidad', 221, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2017, 'Naves para ponedoras', 'unidad', 104, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2017, 'Equipos de bombeo', 'unidad', 31, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2017, 'Tractores', 'unidad', 43, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2017, 'Camiones', 'unidad', 58, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2018, 'Naves', 'unidad', 221, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2018, 'Naves para ponedoras', 'unidad', 104, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2018, 'Equipos de bombeo', 'unidad', 31, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2018, 'Tractores', 'unidad', 43, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2018, 'Camiones', 'unidad', 58, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2019, 'Naves', 'unidad', 222, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2019, 'Naves para ponedoras', 'unidad', 105, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2019, 'Equipos de bombeo', 'unidad', 31, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2019, 'Tractores', 'unidad', 44, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (1, 2019, 'Camiones', 'unidad', 58, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 1', NULL),
    (2, 2015, 'Aprovechamiento de las capacidades', '%', 68.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Aprovechamiento de las capacidades', '%', 69.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Aprovechamiento de las capacidades', '%', 69.5, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Aprovechamiento de las capacidades', '%', 65.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Aprovechamiento de las capacidades', '%', 67.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Producción total de huevos', 'millón', 197.4, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Producción total de huevos', 'millón', 198.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Producción total de huevos', 'millón', 198.4, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Producción total de huevos', 'millón', 195.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Producción total de huevos', 'millón', 211.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'De ponedoras', 'millón', 146.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'De ponedoras', 'millón', 146.7, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'De ponedoras', 'millón', 145.4, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'De ponedoras', 'millón', 140.1, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'De ponedoras', 'millón', 159.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'De reemplazos', 'millón', 7.7, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'De reemplazos', 'millón', 9.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'De reemplazos', 'millón', 7.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'De reemplazos', 'millón', 12.4, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'De reemplazos', 'millón', 9.5, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'De reproductores', 'millón', 10.7, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'De reproductores', 'millón', 10.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'De reproductores', 'millón', 10.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'De reproductores', 'millón', 11.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'De reproductores', 'millón', 10.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'De codorniz', 'millón', 1.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'De codorniz', 'millón', 1.3, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'De codorniz', 'millón', 2.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'De codorniz', 'millón', 2.1, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'De codorniz', 'millón', 3.0, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Producción de huevos de avicultura alternativa', 'millón', 30.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Producción de huevos de avicultura alternativa', 'millón', 30.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Producción de huevos de avicultura alternativa', 'millón', 31.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Producción de huevos de avicultura alternativa', 'millón', 29.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Producción de huevos de avicultura alternativa', 'millón', 28.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Gallinas promedio', 'miles', 583.4, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Gallinas promedio', 'miles', 594.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Gallinas promedio', 'miles', 591.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Gallinas promedio', 'miles', 560.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Gallinas promedio', 'miles', 615.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Huevo/ave', 'unidad', 251.28, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Huevo/ave', 'unidad', 246.73, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Huevo/ave', 'unidad', 246.37, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Huevo/ave', 'unidad', 249.70, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Huevo/ave', 'unidad', 259.62, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Conversión', 'kg/dc', 1.61, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Conversión', 'kg/dc', 1.63, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Conversión', 'kg/dc', 1.61, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Conversión', 'kg/dc', 1.63, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Conversión', 'kg/dc', 1.54, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Viabilidad', '%', 71.52, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Viabilidad', '%', 68.92, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Viabilidad', '%', 62.32, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Viabilidad', '%', 70.14, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Viabilidad', '%', 74.44, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Producción de carne (avicultura especializada)', 't', 512.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Producción de carne (avicultura especializada)', 't', 526.3, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Producción de carne (avicultura especializada)', 't', 860.6, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Producción de carne (avicultura especializada)', 't', 855.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Producción de carne (avicultura especializada)', 't', 903.1, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Producción de carne (avicultura alternativa)', 't', 320.0, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Producción de carne (avicultura alternativa)', 't', 324.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Producción de carne (avicultura alternativa)', 't', 225.4, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Producción de carne (avicultura alternativa)', 't', 214.5, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Producción de carne (avicultura alternativa)', 't', 305.7, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Producción de carne total', 't', 832.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Producción de carne total', 't', 850.5, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Producción de carne total', 't', 1086.0, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Producción de carne total', 't', 1070.3, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Producción de carne total', 't', 1208.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2015, 'Ventas netas', 'miles/CUP', 91398.4, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2016, 'Ventas netas', 'miles/CUP', 121726.1, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2017, 'Ventas netas', 'miles/CUP', 121788.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2018, 'Ventas netas', 'miles/CUP', 120546.2, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (2, 2019, 'Ventas netas', 'miles/CUP', 130880.5, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 2', NULL),
    (3, 2021, 'Huevos de ponedoras comerciales / Total', 'MM/U', 153.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos de ponedoras comerciales / Total', 'MM/U', 160.7, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos de ponedoras comerciales / Total', 'MM/U', 163.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos de ponedoras comerciales / Total', 'MM/U', 175.8, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos de ponedoras comerciales / Total', 'MM/U', 173.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 119.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 126.5, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 129.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 141.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 139.1, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos marrones / Total', 'MM/U', 30.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos marrones / Total', 'MM/U', 31.2, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos marrones / Total', 'MM/U', 32.1, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos marrones / Total', 'MM/U', 33.2, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos marrones / Total', 'MM/U', 34.2, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 30.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2022, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 31.2, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2023, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 32.1, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2024, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 33.2, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2025, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 34.2, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2021, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 740.9, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2022, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 734.8, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2023, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 3608.7, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2024, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 4090.8, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2025, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 4577.1, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2021, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 690.9, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2022, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 674.8, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2023, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 3538.7, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2024, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 4011, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2025, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 5377.1, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2021, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 50, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2022, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 60, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2023, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 70, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2024, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 80, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2025, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 100, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2021, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 311.8, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2022, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 315.4, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2023, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 319, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2024, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 322.5, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2025, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 324.6, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2021, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 311.8, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2022, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 315.4, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2023, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 319, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2024, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 322.5, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2025, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 324.6, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2026, 'Huevos de ponedoras comerciales / Total', 'MM/U', 176.5, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos de ponedoras comerciales / Total', 'MM/U', 179.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos de ponedoras comerciales / Total', 'MM/U', 177, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos de ponedoras comerciales / Total', 'MM/U', 179.8, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos de ponedoras comerciales / Total', 'MM/U', 182.2, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 142.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 145.1, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 142.8, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 145.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos de ponedoras comerciales / Balance nacional', 'MM/U', 148, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos de ponedoras comerciales / Autoabastecimiento municipal', 'MM/U', 1.3, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos de ponedoras comerciales / Industria local', 'MM/U', 1.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos de ponedoras comerciales / Turismo', 'MM/U', 11.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos de ponedoras comerciales / Consumo social', 'MM/U', 9.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos de ponedoras comerciales / Mercado interno en MLC', 'MM/U', 10, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos marrones / Total', 'MM/U', 34.8, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos marrones / Total', 'MM/U', 35, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos marrones / Total', 'MM/U', 35.7, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos marrones / Total', 'MM/U', 36.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos marrones / Total', 'MM/U', 37, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 34.8, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2027, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 35, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2028, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 35.7, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2029, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 36.6, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2030, 'Huevos marrones / Autoabastecimiento municipal', 'MM/U', 37, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 3', NULL),
    (3, 2026, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 5186.9, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2027, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 5800.5, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2028, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 6953.2, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2029, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 8185.9, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2030, 'Carne avícola especializada / Total', 'Unidad según Tabla 7: MM/U*', 9714.9, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2026, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 5076.9, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2027, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 5671, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2028, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 6803.2, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2029, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 8025.9, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2030, 'Carne avícola especializada / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 9525, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2026, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 110, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2027, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 130, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2028, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 150, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2029, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 160, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2030, 'Carne avícola especializada / Mercado interno en MLC', 'Unidad según Tabla 7: MM/U*', 190, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2026, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 327.7, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2027, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 330.5, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2028, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 332.6, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2029, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 335, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2030, 'Carne avícola alternativa / Total', 'Unidad según Tabla 7: MM/U*', 337, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2026, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 327.7, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2027, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 330.5, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2028, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 332.6, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2029, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 335, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (3, 2030, 'Carne avícola alternativa / Autoabastecimiento municipal', 'Unidad según Tabla 7: MM/U*', 337, 'PROYECCION', FALSE, 'Programa Avícola / DCUS actualizado, Tabla 3', 'Unidad o cantidades pendientes de conciliación.'),
    (4, 2019, 'Producción de Huevos', 'millón', 211.9, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 4', NULL),
    (4, 2030, 'Producción de Huevos', 'millón', 241.4, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 4', NULL),
    (4, 2019, 'Producción de Carne de Ave', 't', 1208.8, 'HISTORICO', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 4', NULL),
    (4, 2030, 'Producción de Carne de Ave', 't', 10051.9, 'PROYECCION', TRUE, 'Programa Avícola / DCUS actualizado, Tabla 4', NULL)
ON CONFLICT (tabla_origen, anio, renglon) DO NOTHING;

-- Planes de huevos en unidades. El destino municipal reúne ambas líneas.
INSERT INTO plan_destino (anio, codigo_producto, codigo_destino, cantidad_planificada, origen)
VALUES
    (2021, 'HUEVOS', 'BALANCE_NACIONAL', 119400000.0, 'PROGRAMA_AVICOLA'),
    (2021, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 31700000.0, 'PROGRAMA_AVICOLA'),
    (2021, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2021, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2021, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2021, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2022, 'HUEVOS', 'BALANCE_NACIONAL', 126500000.0, 'PROGRAMA_AVICOLA'),
    (2022, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 32500000.0, 'PROGRAMA_AVICOLA'),
    (2022, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2022, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2022, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2022, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2023, 'HUEVOS', 'BALANCE_NACIONAL', 129400000.0, 'PROGRAMA_AVICOLA'),
    (2023, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 33400000.0, 'PROGRAMA_AVICOLA'),
    (2023, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2023, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2023, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2023, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2024, 'HUEVOS', 'BALANCE_NACIONAL', 141600000.0, 'PROGRAMA_AVICOLA'),
    (2024, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 34500000.0, 'PROGRAMA_AVICOLA'),
    (2024, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2024, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2024, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2024, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2025, 'HUEVOS', 'BALANCE_NACIONAL', 139100000.0, 'PROGRAMA_AVICOLA'),
    (2025, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 35500000.0, 'PROGRAMA_AVICOLA'),
    (2025, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2025, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2025, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2025, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2026, 'HUEVOS', 'BALANCE_NACIONAL', 142300000.0, 'PROGRAMA_AVICOLA'),
    (2026, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 36100000.0, 'PROGRAMA_AVICOLA'),
    (2026, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2026, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2026, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2026, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2027, 'HUEVOS', 'BALANCE_NACIONAL', 145100000.0, 'PROGRAMA_AVICOLA'),
    (2027, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 36300000.0, 'PROGRAMA_AVICOLA'),
    (2027, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2027, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2027, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2027, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2028, 'HUEVOS', 'BALANCE_NACIONAL', 142800000.0, 'PROGRAMA_AVICOLA'),
    (2028, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 37000000.0, 'PROGRAMA_AVICOLA'),
    (2028, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2028, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2028, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2028, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2029, 'HUEVOS', 'BALANCE_NACIONAL', 145600000.0, 'PROGRAMA_AVICOLA'),
    (2029, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 37900000.0, 'PROGRAMA_AVICOLA'),
    (2029, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2029, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2029, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2029, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA'),
    (2030, 'HUEVOS', 'BALANCE_NACIONAL', 148000000, 'PROGRAMA_AVICOLA'),
    (2030, 'HUEVOS', 'AUTOABASTECIMIENTO_MUNICIPAL', 38300000.0, 'PROGRAMA_AVICOLA'),
    (2030, 'HUEVOS', 'INDUSTRIA_LOCAL', 1900000.0, 'PROGRAMA_AVICOLA'),
    (2030, 'HUEVOS', 'TURISMO', 11400000.0, 'PROGRAMA_AVICOLA'),
    (2030, 'HUEVOS', 'CONSUMO_SOCIAL', 9600000.0, 'PROGRAMA_AVICOLA'),
    (2030, 'HUEVOS', 'MERCADO_MLC', 10000000, 'PROGRAMA_AVICOLA')
ON CONFLICT (anio, codigo_producto, codigo_destino) DO NOTHING;

-- Metas estratégicas confirmadas para 2030, en unidades y kg.
INSERT INTO meta (anio, codigo_producto, valor_meta, origen) VALUES
    (2030, 'HUEVOS', 241400000, 'PROGRAMA_AVICOLA'),
    (2030, 'CARNE', 10051900, 'PROGRAMA_AVICOLA')
ON CONFLICT (anio, codigo_producto) DO NOTHING;

-- Comprobar el resultado antes de confirmar la carga.
DO $$
BEGIN
    IF (SELECT count(*) FROM pg_catalog.pg_tables WHERE schemaname = 'public') <> 15
       OR (SELECT count(*) FROM municipio) <> 11
       OR (SELECT count(*) FROM producto) <> 2
       OR (SELECT count(*) FROM destino) <> 6
       OR (SELECT count(*) FROM producto_destino) <> 8
       OR (SELECT count(*) FROM referencia_historica) <> 244
       OR (SELECT count(*) FROM plan_destino) <> 60
       OR (SELECT count(*) FROM meta) <> 2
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
