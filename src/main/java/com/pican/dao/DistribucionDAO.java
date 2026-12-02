package com.pican.dao;

import com.pican.model.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Utiliza las mismas tablas de identidad y versiones que los partes de producción. */
public final class DistribucionDAO {
    private static final String VERSIONES = """
            SELECT r.id_registro, r.fecha, p.codigo_producto, p.nombre AS producto, p.unidad,
                   d.codigo_destino, d.nombre AS destino, v.numero_version, v.cantidad_distribuida,
                   v.observaciones, v.estado, v.usuario_origen, v.fecha_hora_origen, v.motivo_rechazo
            FROM registro r JOIN version_registro v ON r.id_registro = v.id_registro
            JOIN producto p ON p.codigo_producto = r.codigo_producto
            JOIN destino d ON d.codigo_destino = r.codigo_destino
            WHERE r.codigo_ueb = ? AND r.tipo = 'DISTRIBUCION'
            """;
    private static final String ULTIMA = """
             AND v.numero_version = (SELECT max(x.numero_version) FROM version_registro x
                                     WHERE x.id_registro = r.id_registro)
            """;

    public List<DestinoProducto> catalogo(Connection conexion) throws SQLException {
        String sql = """
                SELECT p.codigo_producto, p.nombre AS producto, p.unidad,
                       d.codigo_destino, d.nombre AS destino
                FROM producto_destino pd JOIN producto p USING (codigo_producto)
                JOIN destino d USING (codigo_destino)
                ORDER BY p.nombre, d.nombre
                """;
        List<DestinoProducto> destinos = new ArrayList<>();
        try (PreparedStatement consulta = conexion.prepareStatement(sql); ResultSet fila = consulta.executeQuery()) {
            while (fila.next()) destinos.add(leerDestino(fila));
        }
        return destinos;
    }

    public List<RegistroDistribucion> listar(Connection conexion, String ueb) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES + ULTIMA
                + " ORDER BY r.fecha DESC, p.nombre, d.nombre")) {
            consulta.setString(1, ueb);
            return leerLista(consulta);
        }
    }

    public RegistroDistribucion buscar(Connection conexion, String ueb, LocalDate fecha,
                                       DestinoProducto destino) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES + ULTIMA
                + " AND r.fecha = ? AND r.codigo_producto = ? AND r.codigo_destino = ?")) {
            consulta.setString(1, ueb);
            consulta.setObject(2, fecha);
            consulta.setString(3, destino.codigoProducto());
            consulta.setString(4, destino.codigoDestino());
            return primero(consulta);
        }
    }

    public List<RegistroDistribucion> historial(Connection conexion, String ueb, UUID id) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES
                + " AND r.id_registro = ? ORDER BY v.numero_version DESC")) {
            consulta.setString(1, ueb);
            consulta.setObject(2, id);
            return leerLista(consulta);
        }
    }

    public RegistroDistribucion bloquearActual(Connection conexion, String ueb, UUID id) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(VERSIONES + ULTIMA
                + " AND r.id_registro = ? FOR UPDATE OF r, v")) {
            consulta.setString(1, ueb);
            consulta.setObject(2, id);
            return primero(consulta);
        }
    }

    public UUID insertarRegistro(Connection conexion, String ueb, LocalDate fecha,
                                  DestinoProducto destino) throws SQLException {
        UUID id = UUID.randomUUID();
        String sql = """
                INSERT INTO registro (id_registro, codigo_ueb, tipo, fecha, codigo_producto, codigo_destino)
                VALUES (?, ?, 'DISTRIBUCION', ?, ?, ?)
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, id);
            consulta.setString(2, ueb);
            consulta.setObject(3, fecha);
            consulta.setString(4, destino.codigoProducto());
            consulta.setString(5, destino.codigoDestino());
            consulta.executeUpdate();
        }
        return id;
    }

    public void insertarVersion(Connection conexion, UUID id, int version, DatosDistribucion datos,
                                 String usuario) throws SQLException {
        String sql = """
                INSERT INTO version_registro (cantidad_distribuida, observaciones, usuario_origen,
                    id_registro, numero_version, estado)
                VALUES (?, ?, ?, ?, ?, 'PENDIENTE_ENVIO')
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            asignarDatos(consulta, datos, usuario);
            consulta.setObject(4, id);
            consulta.setInt(5, version);
            consulta.executeUpdate();
        }
    }

    public void actualizarPendiente(Connection conexion, RegistroDistribucion registro, DatosDistribucion datos,
                                     String usuario) throws SQLException {
        String sql = """
                UPDATE version_registro SET cantidad_distribuida = ?, observaciones = ?, usuario_origen = ?,
                    fecha_hora_origen = CURRENT_TIMESTAMP
                WHERE id_registro = ? AND numero_version = ? AND estado = 'PENDIENTE_ENVIO'
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            asignarDatos(consulta, datos, usuario);
            consulta.setObject(4, registro.id());
            consulta.setInt(5, registro.version());
            if (consulta.executeUpdate() != 1)
                throw new IllegalArgumentException("El registro ya no está pendiente de envío. Actualice la lista.");
        }
    }

    private void asignarDatos(PreparedStatement consulta, DatosDistribucion datos, String usuario) throws SQLException {
        consulta.setBigDecimal(1, datos.cantidad());
        consulta.setString(2, datos.observaciones());
        consulta.setString(3, usuario);
    }

    private DestinoProducto leerDestino(ResultSet fila) throws SQLException {
        return new DestinoProducto(fila.getString("codigo_producto"), fila.getString("producto"),
                fila.getString("unidad"), fila.getString("codigo_destino"), fila.getString("destino"));
    }

    private RegistroDistribucion primero(PreparedStatement consulta) throws SQLException {
        List<RegistroDistribucion> registros = leerLista(consulta);
        return registros.isEmpty() ? null : registros.getFirst();
    }

    private List<RegistroDistribucion> leerLista(PreparedStatement consulta) throws SQLException {
        List<RegistroDistribucion> registros = new ArrayList<>();
        try (ResultSet fila = consulta.executeQuery()) {
            while (fila.next()) {
                DatosDistribucion datos = new DatosDistribucion(fila.getBigDecimal("cantidad_distribuida"),
                        fila.getString("observaciones"));
                registros.add(new RegistroDistribucion(fila.getObject("id_registro", UUID.class),
                        fila.getObject("fecha", LocalDate.class), leerDestino(fila), fila.getInt("numero_version"),
                        datos, EstadoRegistro.valueOf(fila.getString("estado")), fila.getString("usuario_origen"),
                        fila.getObject("fecha_hora_origen", OffsetDateTime.class), fila.getString("motivo_rechazo")));
            }
        }
        return registros;
    }
}
