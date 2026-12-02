package com.pican.dao;

import java.sql.*;
import java.util.UUID;

public final class AuditoriaDAO {
    public void registrar(Connection conexion, UUID usuario, String accion, String entidad,
                          String referencia, String resultado) throws SQLException {
        String sql = """
                INSERT INTO auditoria (id_usuario, accion, entidad, referencia, resultado)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, usuario);
            consulta.setString(2, accion);
            consulta.setString(3, entidad);
            consulta.setString(4, referencia);
            consulta.setString(5, resultado);
            consulta.executeUpdate();
        }
    }
    /** Conserva los valores anteriores y nuevos de las modificaciones de planificación. */
    public void registrarPlanificacion(Connection conexion, UUID usuario, String accion,
                                       String entidad, String referencia, java.math.BigDecimal anterior,
                                       java.math.BigDecimal nuevo, String notaAnterior, String notaNueva) throws SQLException {
        String sql = """
                INSERT INTO auditoria (id_usuario, accion, entidad, referencia, resultado, detalle)
                VALUES (?, ?, ?, ?, 'CORRECTO', jsonb_build_object('anterior', CAST(? AS numeric),
                    'nuevo', CAST(? AS numeric), 'observacion_anterior', CAST(? AS text), 'observacion_nueva', CAST(? AS text)))
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, usuario);
            consulta.setString(2, accion);
            consulta.setString(3, entidad);
            consulta.setString(4, referencia);
            consulta.setBigDecimal(5, anterior);
            consulta.setBigDecimal(6, nuevo);
            consulta.setString(7, notaAnterior);
            consulta.setString(8, notaNueva);
            consulta.executeUpdate();
        }
    }
    public java.util.List<com.pican.model.EventoAuditoria> consultar(Connection c, java.time.LocalDate desde,
            java.time.LocalDate hasta, String usuario, String accion, long desplazamiento) throws SQLException {
        String sql = """
                SELECT a.id_evento, a.fecha_hora, COALESCE(u.nombre_usuario,'Sin usuario'), a.accion,
                       a.entidad, a.referencia, a.resultado, a.motivo, a.detalle::text
                FROM auditoria a LEFT JOIN usuario u ON a.id_usuario=u.id_usuario
                WHERE (CAST(? AS timestamptz) IS NULL OR a.fecha_hora >= CAST(? AS timestamptz))
                  AND (CAST(? AS timestamptz) IS NULL OR a.fecha_hora < CAST(? AS timestamptz))
                  AND (CAST(? AS text) IS NULL OR strpos(lower(COALESCE(u.nombre_usuario,'Sin usuario')),lower(?))>0)
                  AND (CAST(? AS text) IS NULL OR strpos(lower(a.accion),lower(?))>0)
                ORDER BY a.fecha_hora DESC,a.id_evento DESC LIMIT 501 OFFSET ?
                """;
        var eventos = new java.util.ArrayList<com.pican.model.EventoAuditoria>();
        try (PreparedStatement p=c.prepareStatement(sql)) {
            var zona=java.time.ZoneId.systemDefault();
            var inicio=desde==null?null:desde.atStartOfDay(zona).toOffsetDateTime();
            var fin=hasta==null?null:hasta.plusDays(1).atStartOfDay(zona).toOffsetDateTime();
            p.setObject(1,inicio);p.setObject(2,inicio);p.setObject(3,fin);p.setObject(4,fin);
            p.setString(5,usuario);p.setString(6,usuario);p.setString(7,accion);p.setString(8,accion);p.setLong(9,desplazamiento);
            try(ResultSet r=p.executeQuery()) {while(r.next()) eventos.add(new com.pican.model.EventoAuditoria(r.getLong(1),r.getObject(2,java.time.OffsetDateTime.class),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getString(8),r.getString(9)));}
        }
        return eventos;
    }
}
