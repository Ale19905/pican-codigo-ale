-- Catálogos idénticos en las tres bases. Códigos internos estables.
BEGIN;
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
COMMIT;
