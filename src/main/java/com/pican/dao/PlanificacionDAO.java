package com.pican.dao;

import com.pican.model.Planificacion.*;
import com.pican.model.DestinoProducto;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

/** Consultas y persistencia de planes, metas y referencias del Programa Avícola. */
public final class PlanificacionDAO {
    public List<Producto> productos(Connection conexion) throws SQLException {
        List<Producto> resultado = new ArrayList<>();
        try (PreparedStatement consulta = conexion.prepareStatement(
                "SELECT codigo_producto, nombre, unidad FROM producto ORDER BY nombre DESC");
             ResultSet filas = consulta.executeQuery()) {
            while (filas.next()) resultado.add(new Producto(filas.getString(1), filas.getString(2), filas.getString(3)));
        }
        return resultado;
    }

    public List<DestinoPlan> plan(Connection conexion, int anio, String producto) throws SQLException {
        String sql = """
                SELECT p.codigo_producto, p.nombre, p.unidad, d.codigo_destino, d.nombre,
                       pl.cantidad_planificada, pl.observaciones, pl.origen
                FROM producto_destino pd JOIN producto p USING (codigo_producto)
                JOIN destino d USING (codigo_destino)
                LEFT JOIN plan_destino pl ON pl.codigo_producto = pd.codigo_producto
                    AND pl.codigo_destino = pd.codigo_destino AND pl.anio = ?
                WHERE p.codigo_producto = ? ORDER BY d.nombre
                """;
        List<DestinoPlan> resultado = new ArrayList<>();
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setInt(1, anio);
            consulta.setString(2, producto);
            try (ResultSet f = consulta.executeQuery()) {
                while (f.next()) {
                    DestinoProducto destino = new DestinoProducto(f.getString(1), f.getString(2), f.getString(3), f.getString(4), f.getString(5));
                    resultado.add(new DestinoPlan(destino, f.getBigDecimal(6), f.getString(7), f.getString(8)));
                }
            }
        }
        return resultado;
    }

    public void guardarDestino(Connection conexion, int anio, DestinoPlan fila, UUID usuario) throws SQLException {
        String sql = """
                INSERT INTO plan_destino (anio, codigo_producto, codigo_destino, cantidad_planificada,
                    observaciones, id_usuario, origen) VALUES (?, ?, ?, ?, ?, ?, 'MANUAL')
                ON CONFLICT (anio, codigo_producto, codigo_destino) DO UPDATE SET
                    cantidad_planificada = EXCLUDED.cantidad_planificada, observaciones = EXCLUDED.observaciones,
                    id_usuario = EXCLUDED.id_usuario, fecha_hora = CURRENT_TIMESTAMP, origen = 'MANUAL'
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setInt(1, anio);
            consulta.setString(2, fila.destino().codigoProducto());
            consulta.setString(3, fila.destino().codigoDestino());
            consulta.setBigDecimal(4, fila.cantidad());
            consulta.setString(5, fila.observaciones());
            consulta.setObject(6, usuario);
            consulta.executeUpdate();
        }
    }

    public List<Meta> metas(Connection conexion, int anio) throws SQLException {
        String sql = """
                SELECT p.codigo_producto, p.nombre, p.unidad, m.valor_meta, m.observaciones, m.origen,
                       (SELECT CASE WHEN h.unidad_fuente = 'millón' THEN h.valor * 1000000
                                    WHEN h.unidad_fuente = 't' THEN h.valor * 1000 END
                        FROM referencia_historica h WHERE h.tabla_origen = 4 AND h.anio = 2019
                          AND h.naturaleza = 'HISTORICO' AND h.conciliado
                          AND h.renglon = CASE p.codigo_producto WHEN 'HUEVOS' THEN 'Producción de Huevos'
                                            WHEN 'CARNE' THEN 'Producción de Carne de Ave' END
                          AND h.unidad_fuente = CASE p.codigo_producto WHEN 'HUEVOS' THEN 'millón' WHEN 'CARNE' THEN 't' END)
                FROM producto p LEFT JOIN meta m ON m.codigo_producto = p.codigo_producto AND m.anio = ?
                ORDER BY p.nombre DESC
                """;
        List<Meta> resultado = new ArrayList<>();
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setInt(1, anio);
            try (ResultSet f = consulta.executeQuery()) {
                while (f.next()) resultado.add(new Meta(new Producto(f.getString(1), f.getString(2), f.getString(3)),
                        f.getBigDecimal(4), f.getBigDecimal(7), f.getString(5), f.getString(6)));
            }
        }
        return resultado;
    }

    public void guardarMeta(Connection conexion, int anio, String producto, BigDecimal valor,
                            String observaciones, UUID usuario) throws SQLException {
        String sql = """
                INSERT INTO meta (anio, codigo_producto, valor_meta, observaciones, id_usuario, origen)
                VALUES (?, ?, ?, ?, ?, 'MANUAL') ON CONFLICT (anio, codigo_producto) DO UPDATE SET
                    valor_meta = EXCLUDED.valor_meta, observaciones = EXCLUDED.observaciones,
                    id_usuario = EXCLUDED.id_usuario, fecha_hora = CURRENT_TIMESTAMP, origen = 'MANUAL'
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setInt(1, anio);
            consulta.setString(2, producto);
            consulta.setBigDecimal(3, valor);
            consulta.setString(4, observaciones);
            consulta.setObject(5, usuario);
            consulta.executeUpdate();
        }
    }

    public List<Referencia> referencias(Connection conexion) throws SQLException {
        List<Referencia> resultado = new ArrayList<>();
        String sql = """
                SELECT tabla_origen, anio, renglon, unidad_fuente, valor, naturaleza, conciliado, fuente, nota
                FROM referencia_historica ORDER BY tabla_origen, anio, renglon
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql); ResultSet f = consulta.executeQuery()) {
            while (f.next()) resultado.add(new Referencia(f.getInt(1), f.getInt(2), f.getString(3), f.getString(4),
                    f.getBigDecimal(5), f.getString(6), f.getBoolean(7), f.getString(8), f.getString(9)));
        }
        return resultado;
    }
}
