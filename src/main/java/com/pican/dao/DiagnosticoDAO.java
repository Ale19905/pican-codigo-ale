package com.pican.dao;

import com.pican.dto.DiagnosticoBaseDatos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

/** Consultas de solo lectura para verificar la preparación de una base nueva. */
public final class DiagnosticoDAO {
    private static final Set<String> TABLAS = Set.of(
            "municipio", "ueb", "instalacion", "usuario", "auditoria",
            "producto", "destino", "producto_destino", "registro", "version_registro",
            "archivo_intercambio", "detalle_intercambio", "plan_destino", "meta",
            "referencia_historica");

    public DiagnosticoBaseDatos consultar(Connection conexion) throws SQLException {
        String baseDatos = texto(conexion, "SELECT current_database()");
        String version = texto(conexion, "SHOW server_version");
        int tablas = contarTablas(conexion);
        boolean esquemaCompleto = tablas == TABLAS.size();

        // Evitamos consultar catálogos que todavía no existen.
        boolean catalogos = false;
        String modalidad = "Sin configurar";
        long referencias = 0;
        if (esquemaCompleto) {
            catalogos = catalogosCompletos(conexion);
            modalidad = texto(conexion, "SELECT modalidad FROM instalacion");
            if (modalidad == null) {
                modalidad = "Sin configurar";
            }
            referencias = Long.parseLong(texto(conexion,
                    "SELECT count(*) FROM referencia_historica"));
        }
        return new DiagnosticoBaseDatos(baseDatos, version, tablas, TABLAS.size(),
                catalogos, modalidad, referencias);
    }

    private int contarTablas(Connection conexion) throws SQLException {
        String sql = """
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                """;
        Set<String> encontradas = new HashSet<>();
        try (PreparedStatement consulta = conexion.prepareStatement(sql);
             ResultSet filas = consulta.executeQuery()) {
            while (filas.next()) {
                encontradas.add(filas.getString("table_name"));
            }
        }
        encontradas.retainAll(TABLAS);
        return encontradas.size();
    }

    private boolean catalogosCompletos(Connection conexion) throws SQLException {
        String sql = """
                SELECT (SELECT count(*) FROM municipio) = 11
                   AND (SELECT count(*) FROM producto) = 2
                   AND (SELECT count(*) FROM destino) = 6
                   AND (SELECT count(*) FROM producto_destino) = 8
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql);
             ResultSet filas = consulta.executeQuery()) {
            return filas.next() && filas.getBoolean(1);
        }
    }

    private String texto(Connection conexion, String sql) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(sql);
             ResultSet filas = consulta.executeQuery()) {
            return filas.next() ? filas.getString(1) : null;
        }
    }
}
