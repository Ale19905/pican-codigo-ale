-- Prueba de restricciones básicas en una base de desarrollo con catálogos.
-- No deja registros de prueba: la transacción se revierte al final.
BEGIN;
DO $$
DECLARE
    id_parte UUID := gen_random_uuid();
    id_distribucion UUID := gen_random_uuid();
    codigo_prueba VARCHAR(40) := 'T-' || gen_random_uuid()::text;
    fecha_prueba DATE := CURRENT_DATE + 10;
BEGIN
    INSERT INTO ueb (codigo_ueb, nombre, codigo_municipio, produce_huevos,
        produce_carne, naves_totales, naves_ponedoras, capacidad_gallinas,
        equipos_bombeo, tractores, camiones)
    VALUES (codigo_prueba, 'Unidad de prueba', 'PINAR_DEL_RIO', TRUE, TRUE,
        2, 1, 100, 0, 0, 0);

    -- Una fecha futura, sobreocupación y huevos rotos > producidos son válidos.
    INSERT INTO registro (id_registro, codigo_ueb, tipo, fecha)
    VALUES (id_parte, codigo_prueba, 'PRODUCCION', fecha_prueba);
    INSERT INTO version_registro (id_registro, numero_version, gallinas_vivas,
        gallinas_muertas, huevos_producidos, huevos_rotos, pienso_kg, carne_kg,
        estado, usuario_origen)
    VALUES (id_parte, 1, 110, 2, 20, 30, 10.5, 0, 'PENDIENTE_ENVIO', 'prueba');

    BEGIN
        INSERT INTO registro (codigo_ueb, tipo, fecha)
        VALUES (codigo_prueba, 'PRODUCCION', fecha_prueba);
        RAISE EXCEPTION 'Fallo: se permitió un parte duplicado';
    EXCEPTION WHEN unique_violation THEN
        RAISE NOTICE 'Correcto: parte duplicado bloqueado';
    END;

    BEGIN
        UPDATE version_registro SET huevos_producidos = -1 WHERE id_registro = id_parte;
        RAISE EXCEPTION 'Fallo: se permitió una cantidad negativa';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'Correcto: cantidades negativas bloqueadas';
    END;

    BEGIN
        UPDATE version_registro SET estado = 'RECHAZADO' WHERE id_registro = id_parte;
        RAISE EXCEPTION 'Fallo: rechazo sin motivo';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'Correcto: rechazo sin motivo bloqueado';
    END;

    UPDATE version_registro SET estado = 'RECHAZADO', motivo_rechazo = 'Revisar datos'
        WHERE id_registro = id_parte AND numero_version = 1;
    INSERT INTO version_registro (id_registro, numero_version, gallinas_vivas,
        gallinas_muertas, huevos_producidos, huevos_rotos, pienso_kg, carne_kg,
        estado, usuario_origen)
    VALUES (id_parte, 2, 110, 2, 25, 30, 10.5, 0, 'ACEPTADO', 'prueba');

    BEGIN
        UPDATE version_registro SET estado = 'ACEPTADO' WHERE id_registro = id_parte AND numero_version = 1;
        RAISE EXCEPTION 'Fallo: dos versiones aceptadas';
    EXCEPTION WHEN unique_violation THEN
        RAISE NOTICE 'Correcto: solo una versión aceptada';
    END;

    BEGIN
        INSERT INTO registro (codigo_ueb, tipo, fecha, codigo_producto, codigo_destino)
        VALUES (codigo_prueba, 'DISTRIBUCION', fecha_prueba, 'CARNE', 'TURISMO');
        RAISE EXCEPTION 'Fallo: combinación producto/destino inválida';
    EXCEPTION WHEN foreign_key_violation THEN
        RAISE NOTICE 'Correcto: combinación inválida bloqueada';
    END;

    INSERT INTO registro (id_registro, codigo_ueb, tipo, fecha, codigo_producto, codigo_destino)
    VALUES (id_distribucion, codigo_prueba, 'DISTRIBUCION', fecha_prueba, 'HUEVOS', 'TURISMO');
    INSERT INTO version_registro (id_registro, numero_version, cantidad_distribuida, estado, usuario_origen)
    VALUES (id_distribucion, 1, 10, 'PENDIENTE_ENVIO', 'prueba');

    RAISE NOTICE 'Correcto: se permiten fechas futuras, sobreocupación, huevos rotos superiores a los producidos y distribución válida';
    RAISE NOTICE 'Pruebas de restricciones básicas completadas';
END $$;
ROLLBACK;
