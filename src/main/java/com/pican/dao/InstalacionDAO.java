package com.pican.dao;

import com.pican.model.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class InstalacionDAO {
    public Instalacion consultar(Connection conexion) throws SQLException {
        String sql = """
                SELECT i.id_instalacion, i.modalidad, i.codigo_ueb, u.nombre
                FROM instalacion i LEFT JOIN ueb u ON i.codigo_ueb = u.codigo_ueb
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql);
             ResultSet filas = consulta.executeQuery()) {
            if (!filas.next()) return null;
            return new Instalacion(filas.getObject(1, UUID.class), Modalidad.valueOf(filas.getString(2)),
                    filas.getString(3), filas.getString(4));
        }
    }

    public List<Municipio> consultarMunicipios(Connection conexion) throws SQLException {
        List<Municipio> municipios = new ArrayList<>();
        try (PreparedStatement consulta = conexion.prepareStatement(
                "SELECT codigo_municipio, nombre FROM municipio ORDER BY nombre");
             ResultSet filas = consulta.executeQuery()) {
            while (filas.next()) municipios.add(new Municipio(filas.getString(1), filas.getString(2)));
        }
        return municipios;
    }

    public Ueb buscarUeb(Connection conexion, String codigo) throws SQLException {
        String sql = """
                SELECT codigo_ueb, nombre, codigo_municipio, produce_huevos, produce_carne,
                       naves_totales, naves_ponedoras, capacidad_gallinas, equipos_bombeo,
                       tractores, camiones
                FROM ueb WHERE codigo_ueb = ?
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setString(1, codigo);
            try (ResultSet fila = consulta.executeQuery()) {
                if (!fila.next()) return null;
                return new Ueb(fila.getString(1), fila.getString(2), fila.getString(3),
                        fila.getBoolean(4), fila.getBoolean(5), fila.getInt(6), fila.getInt(7),
                        fila.getInt(8), fila.getInt(9), fila.getInt(10), fila.getInt(11));
            }
        }
    }

    public void insertarUeb(Connection conexion, Ueb ueb) throws SQLException {
        String sql = """
                INSERT INTO ueb (codigo_ueb, nombre, codigo_municipio, produce_huevos, produce_carne,
                naves_totales, naves_ponedoras, capacidad_gallinas, equipos_bombeo, tractores, camiones)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setString(1, ueb.codigo());
            consulta.setString(2, ueb.nombre());
            consulta.setString(3, ueb.municipio());
            consulta.setBoolean(4, ueb.produceHuevos());
            consulta.setBoolean(5, ueb.produceCarne());
            consulta.setInt(6, ueb.navesTotales());
            consulta.setInt(7, ueb.navesPonedoras());
            consulta.setInt(8, ueb.capacidadGallinas());
            consulta.setInt(9, ueb.equiposBombeo());
            consulta.setInt(10, ueb.tractores());
            consulta.setInt(11, ueb.camiones());
            consulta.executeUpdate();
        }
    }

    public UUID insertar(Connection conexion, Modalidad modalidad, String codigoUeb) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement consulta = conexion.prepareStatement(
                "INSERT INTO instalacion (id_instalacion, modalidad, codigo_ueb) VALUES (?, ?, ?)")) {
            consulta.setObject(1, id);
            consulta.setString(2, modalidad.name());
            consulta.setString(3, codigoUeb);
            consulta.executeUpdate();
        }
        return id;
    }
}
