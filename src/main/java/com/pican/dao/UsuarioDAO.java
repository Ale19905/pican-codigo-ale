package com.pican.dao;

import com.pican.model.Rol;
import com.pican.model.Usuario;
import java.util.ArrayList;
import java.util.List;
import java.sql.*;
import java.util.UUID;

public final class UsuarioDAO {
    public record Cuenta(UUID id, String nombre, String usuario, Rol rol, String hash, boolean activo) { }

    public Cuenta buscar(Connection conexion, UUID idInstalacion, String usuario) throws SQLException {
        String sql = """
                SELECT id_usuario, nombre, nombre_usuario, rol, hash_contrasena, activo
                FROM usuario WHERE id_instalacion = ? AND nombre_usuario = ?
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, idInstalacion);
            consulta.setString(2, usuario);
            try (ResultSet filas = consulta.executeQuery()) {
                if (!filas.next()) return null;
                return new Cuenta(filas.getObject(1, UUID.class), filas.getString(2), filas.getString(3),
                        Rol.valueOf(filas.getString(4)), filas.getString(5), filas.getBoolean(6));
            }
        }
    }

    public UUID insertar(Connection conexion, UUID instalacion, String nombre, String usuario,
                         Rol rol, String hash) throws SQLException {
        UUID id = UUID.randomUUID();
        String sql = """
                INSERT INTO usuario (id_usuario, id_instalacion, nombre, nombre_usuario, rol, hash_contrasena)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, id);
            consulta.setObject(2, instalacion);
            consulta.setString(3, nombre);
            consulta.setString(4, usuario);
            consulta.setString(5, rol.name());
            consulta.setString(6, hash);
            consulta.executeUpdate();
        }
        return id;
    }
    public List<Usuario> listar(Connection conexion, UUID instalacion) throws SQLException {
        String sql = """
                SELECT id_usuario, nombre, nombre_usuario, rol, activo
                FROM usuario WHERE id_instalacion = ? ORDER BY nombre_usuario
                """;
        List<Usuario> resultado = new ArrayList<>();
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, instalacion);
            try (ResultSet filas = consulta.executeQuery()) {
                while (filas.next()) resultado.add(leerUsuario(filas));
            }
        }
        return resultado;
    }

    public Usuario buscarPorId(Connection conexion, UUID instalacion, UUID id) throws SQLException {
        String sql = """
                SELECT id_usuario, nombre, nombre_usuario, rol, activo
                FROM usuario WHERE id_instalacion = ? AND id_usuario = ?
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, instalacion);
            consulta.setObject(2, id);
            try (ResultSet filas = consulta.executeQuery()) {
                return filas.next() ? leerUsuario(filas) : null;
            }
        }
    }

    private Usuario leerUsuario(ResultSet fila) throws SQLException {
        return new Usuario(fila.getObject(1, UUID.class), fila.getString(2), fila.getString(3),
                Rol.valueOf(fila.getString(4)), fila.getBoolean(5));
    }

    public void modificar(Connection conexion, UUID instalacion, UUID id, String nombre,
                          String usuario, Rol rol) throws SQLException {
        String sql = """
                UPDATE usuario SET nombre = ?, nombre_usuario = ?, rol = ?
                WHERE id_instalacion = ? AND id_usuario = ?
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setString(1, nombre);
            consulta.setString(2, usuario);
            consulta.setString(3, rol.name());
            consulta.setObject(4, instalacion);
            consulta.setObject(5, id);
            comprobarActualizacion(consulta);
        }
    }

    public void cambiarEstado(Connection conexion, UUID instalacion, UUID id, boolean activo) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(
                "UPDATE usuario SET activo = ? WHERE id_instalacion = ? AND id_usuario = ?")) {
            consulta.setBoolean(1, activo);
            consulta.setObject(2, instalacion);
            consulta.setObject(3, id);
            comprobarActualizacion(consulta);
        }
    }

    public void cambiarContrasena(Connection conexion, UUID instalacion, UUID id, String hash) throws SQLException {
        try (PreparedStatement consulta = conexion.prepareStatement(
                "UPDATE usuario SET hash_contrasena = ? WHERE id_instalacion = ? AND id_usuario = ?")) {
            consulta.setString(1, hash);
            consulta.setObject(2, instalacion);
            consulta.setObject(3, id);
            comprobarActualizacion(consulta);
        }
    }

    public long contarAdministradoresActivos(Connection conexion, UUID instalacion) throws SQLException {
        String sql = "SELECT count(*) FROM usuario WHERE id_instalacion = ? AND rol = 'ADMINISTRADOR' AND activo";
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setObject(1, instalacion);
            try (ResultSet filas = consulta.executeQuery()) {
                filas.next();
                return filas.getLong(1);
            }
        }
    }

    private void comprobarActualizacion(PreparedStatement consulta) throws SQLException {
        if (consulta.executeUpdate() != 1) throw new IllegalArgumentException("La cuenta ya no está disponible.");
    }
}
