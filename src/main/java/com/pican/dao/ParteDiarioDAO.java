package com.pican.dao;

import com.pican.model.DatosProduccion;
import com.pican.model.EstadoRegistro;
import com.pican.model.ParteDiario;

import java.sql.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Persiste los partes en las tablas compartidas registro y version_registro. */
public final class ParteDiarioDAO {
    private static final String VERSIONES = """
            SELECT r.id_registro, r.fecha, v.numero_version, v.gallinas_vivas,
                   v.gallinas_muertas, v.huevos_producidos, v.huevos_rotos, v.pienso_kg,
                   v.carne_kg, v.observaciones, v.estado, v.usuario_origen,
                   v.fecha_hora_origen, v.motivo_rechazo
            FROM registro r JOIN version_registro v ON r.id_registro = v.id_registro
            WHERE r.codigo_ueb = ? AND r.tipo = 'PRODUCCION'
            """;
    private static final String ULTIMA = """
             AND v.numero_version = (SELECT max(x.numero_version) FROM version_registro x
                                     WHERE x.id_registro = r.id_registro)
            """;

    public List<ParteDiario> listar(Connection conexion, String ueb) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES + ULTIMA + " ORDER BY r.fecha DESC")) {
            consulta.setString(1, ueb);
            return leerLista(consulta);
        }
    }

    public ParteDiario buscarPorFecha(Connection conexion, String ueb, LocalDate fecha) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES + ULTIMA + " AND r.fecha = ?")) {
            consulta.setString(1, ueb);
            consulta.setObject(2, fecha);
            List<ParteDiario> partes = leerLista(consulta);
            return partes.isEmpty() ? null : partes.getFirst();
        }
    }

    public List<ParteDiario> historial(Connection conexion, String ueb, UUID id) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES + " AND r.id_registro = ? ORDER BY v.numero_version DESC")) {
            consulta.setString(1, ueb);
            consulta.setObject(2, id);
            return leerLista(consulta);
        }
    }

    /** Bloquea identidad y versión actual durante una corrección. */
    public ParteDiario bloquearActual(Connection conexion, String ueb, UUID id) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES + ULTIMA + " AND r.id_registro = ? FOR UPDATE OF r, v")) {
            consulta.setString(1, ueb);
            consulta.setObject(2, id);
            List<ParteDiario> partes = leerLista(consulta);
            return partes.isEmpty() ? null : partes.getFirst();
        }
    }

    public UUID insertarRegistro(Connection conexion, String ueb, LocalDate fecha) throws SQLException {
        UUID id = UUID.randomUUID();
        String sql = "INSERT INTO registro (id_registro, codigo_ueb, tipo, fecha) VALUES (?, ?, 'PRODUCCION', ?)";
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, id);
            consulta.setString(2, ueb);
            consulta.setObject(3, fecha);
            consulta.executeUpdate();
        }
        return id;
    }

    public void insertarVersion(Connection conexion, UUID id, int version, DatosProduccion datos,
                                 String usuario) throws SQLException {
        String sql = """
                INSERT INTO version_registro (gallinas_vivas, gallinas_muertas, huevos_producidos,
                    huevos_rotos, pienso_kg, carne_kg, observaciones, usuario_origen,
                    id_registro, numero_version, estado)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDIENTE_ENVIO')
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            asignarDatos(consulta, datos, usuario);
            consulta.setObject(9, id);
            consulta.setInt(10, version);
            consulta.executeUpdate();
        }
    }

    public void actualizarPendiente(Connection conexion, ParteDiario parte, DatosProduccion datos,
                                     String usuario) throws SQLException {
        String sql = """
                UPDATE version_registro SET gallinas_vivas = ?, gallinas_muertas = ?,
                    huevos_producidos = ?, huevos_rotos = ?, pienso_kg = ?, carne_kg = ?,
                    observaciones = ?, usuario_origen = ?, fecha_hora_origen = CURRENT_TIMESTAMP
                WHERE id_registro = ? AND numero_version = ? AND estado = 'PENDIENTE_ENVIO'
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            asignarDatos(consulta, datos, usuario);
            consulta.setObject(9, parte.id());
            consulta.setInt(10, parte.version());
            if (consulta.executeUpdate() != 1)
                throw new IllegalArgumentException("El parte ya no está pendiente de envío. Actualice la lista.");
        }
    }

    private void asignarDatos(PreparedStatement consulta, DatosProduccion datos, String usuario) throws SQLException {
        consulta.setObject(1, datos.gallinasVivas(), Types.BIGINT);
        consulta.setObject(2, datos.gallinasMuertas(), Types.BIGINT);
        consulta.setObject(3, datos.huevosProducidos(), Types.BIGINT);
        consulta.setObject(4, datos.huevosRotos(), Types.BIGINT);
        consulta.setBigDecimal(5, datos.piensoKg());
        consulta.setBigDecimal(6, datos.carneKg());
        consulta.setString(7, datos.observaciones());
        consulta.setString(8, usuario);
    }

    private List<ParteDiario> leerLista(PreparedStatement consulta) throws SQLException {
        List<ParteDiario> partes = new ArrayList<>();
        try (ResultSet fila = consulta.executeQuery()) {
            while (fila.next()) {
                DatosProduccion datos = new DatosProduccion(fila.getObject("gallinas_vivas", Long.class),
                        fila.getObject("gallinas_muertas", Long.class), fila.getObject("huevos_producidos", Long.class),
                        fila.getObject("huevos_rotos", Long.class), fila.getBigDecimal("pienso_kg"),
                        fila.getBigDecimal("carne_kg"), fila.getString("observaciones"));
                partes.add(new ParteDiario(fila.getObject("id_registro", UUID.class),
                        fila.getObject("fecha", LocalDate.class), fila.getInt("numero_version"), datos,
                        EstadoRegistro.valueOf(fila.getString("estado")), fila.getString("usuario_origen"),
                        fila.getObject("fecha_hora_origen", OffsetDateTime.class), fila.getString("motivo_rechazo")));
            }
        }
        return partes;
    }
}
