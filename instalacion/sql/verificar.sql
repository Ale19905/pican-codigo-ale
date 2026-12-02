-- Ejecutar como pican_app, con ON_ERROR_STOP=1. No modifica datos.
DO $$
DECLARE
    tabla text;
BEGIN
    IF current_user <> 'pican_app' THEN
        RAISE EXCEPTION 'La conexion no utiliza el usuario tecnico pican_app';
    END IF;
    IF NOT has_schema_privilege(current_user, 'public', 'USAGE') THEN
        RAISE EXCEPTION 'Sin permiso USAGE en public';
    END IF;
    FOREACH tabla IN ARRAY ARRAY['municipio','ueb','instalacion','usuario','producto',
      'destino','producto_destino','auditoria','registro','version_registro',
      'archivo_intercambio','detalle_intercambio','plan_destino','meta','referencia_historica']
    LOOP
        IF to_regclass(format('public.%I', tabla)) IS NULL THEN
            RAISE EXCEPTION 'Falta la tabla %', tabla;
        END IF;
        IF NOT (has_table_privilege(current_user, format('public.%I', tabla), 'SELECT')
          AND has_table_privilege(current_user, format('public.%I', tabla), 'INSERT')
          AND has_table_privilege(current_user, format('public.%I', tabla), 'UPDATE')
          AND has_table_privilege(current_user, format('public.%I', tabla), 'DELETE')) THEN
            RAISE EXCEPTION 'Permisos incompletos en %', tabla;
        END IF;
    END LOOP;
    IF EXISTS (SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
        WHERE n.nspname='public' AND c.relkind='S'
        AND NOT has_sequence_privilege(current_user,c.oid,'USAGE')) THEN
        RAISE EXCEPTION 'Permisos incompletos en secuencias';
    END IF;
    IF (SELECT count(*) FROM municipio) <> 11 OR (SELECT count(*) FROM producto) <> 2
      OR (SELECT count(*) FROM destino) <> 6 OR (SELECT count(*) FROM producto_destino) <> 8 THEN
        RAISE EXCEPTION 'Catalogos iniciales incompletos o diferentes';
    END IF;
END $$;
SELECT current_database() AS base, current_user AS usuario_tecnico,
       (SELECT count(*) FROM instalacion) AS instalaciones,
       (SELECT count(*) FROM usuario) AS usuarios_internos,
       (SELECT count(*) FROM referencia_historica) AS historicos,
       (SELECT count(*) FROM plan_destino) AS planes,
       (SELECT count(*) FROM meta) AS metas;
