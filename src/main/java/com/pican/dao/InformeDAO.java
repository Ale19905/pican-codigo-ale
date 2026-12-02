package com.pican.dao;

import com.pican.model.EstadoRegistro;
import com.pican.model.Informe.Dato;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Consulta exclusivamente la última versión de cada identidad. */
public final class InformeDAO {
    public List<Dato> datos(Connection c, LocalDate desde, LocalDate hasta, String ueb) throws SQLException {
        String sql = """
                SELECT r.codigo_ueb, r.fecha, r.tipo, r.codigo_producto, r.codigo_destino,
                    v.estado, v.gallinas_vivas, v.gallinas_muertas, v.huevos_producidos,
                    v.huevos_rotos, v.pienso_kg, v.carne_kg, v.cantidad_distribuida
                FROM registro r JOIN LATERAL (
                    SELECT * FROM version_registro v WHERE v.id_registro = r.id_registro
                    ORDER BY numero_version DESC LIMIT 1
                ) v ON true
                WHERE r.fecha BETWEEN ? AND ? AND (CAST(? AS varchar) IS NULL OR r.codigo_ueb = ?)
                ORDER BY r.codigo_ueb, r.fecha, r.tipo
                """;
        List<Dato> datos = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setObject(1, desde); p.setObject(2, hasta); p.setString(3, ueb); p.setString(4, ueb);
            try (ResultSet f = p.executeQuery()) {
                while (f.next()) datos.add(new Dato(f.getString(1), f.getObject(2, LocalDate.class),
                        f.getString(3), f.getString(4), f.getString(5), EstadoRegistro.valueOf(f.getString(6)),
                        f.getBigDecimal(7), f.getBigDecimal(8), f.getBigDecimal(9), f.getBigDecimal(10),
                        f.getBigDecimal(11), f.getBigDecimal(12), f.getBigDecimal(13)));
            }
        }
        return datos;
    }
}
