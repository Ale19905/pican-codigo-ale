package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.model.*;
import com.pican.security.Contrasenas;
import com.pican.security.Sesion;

import java.io.IOException;
import java.sql.*;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Reglas de administración de cuentas de una sola instalación. */
public final class UsuarioService {
    private final PerfilConexion perfil = ContextoConexion.actual();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AuditoriaDAO auditoria = new AuditoriaDAO();
    private final InstalacionDAO instalaciones = new InstalacionDAO();
    private final Sesion sesion;

    public UsuarioService(Sesion sesion) {
        if (sesion == null || sesion.rol() != Rol.ADMINISTRADOR)
            throw new IllegalArgumentException("Solo el administrador puede gestionar usuarios.");
        this.sesion = sesion;
    }

    private UUID idInstalacion() { return sesion.instalacion().id(); }

    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }

    public List<Rol> rolesDisponibles() {
        return Arrays.stream(Rol.values()).filter(rol -> rol.permitidoEn(sesion.instalacion().modalidad())).toList();
    }

    public List<Usuario> listar() throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            verificarAdministrador(conexion);
            return usuarios.listar(conexion, idInstalacion());
        }
    }

    public void crear(String nombre, String usuario, Rol rol, String contrasena) throws IOException, SQLException {
        validarDatos(nombre, usuario, rol, sesion.instalacion().modalidad());
        String hash = Contrasenas.generarHash(contrasena);
        ejecutarCambio(conexion -> {
            comprobarNombreDisponible(conexion, usuario.strip(), null);
            UUID id = usuarios.insertar(conexion, idInstalacion(), nombre.strip(), usuario.strip(), rol, hash);
            registrar(conexion, "CREAR_USUARIO", id);
        });
    }

    public void editar(UUID id, String nombre, String usuario, Rol rol) throws IOException, SQLException {
        validarDatos(nombre, usuario, rol, sesion.instalacion().modalidad());
        ejecutarCambio(conexion -> {
            Usuario anterior = buscar(conexion, id);
            if (anterior.rol() == Rol.ADMINISTRADOR && rol != Rol.ADMINISTRADOR)
                comprobarRetiroAdministrador(conexion, anterior);
            comprobarNombreDisponible(conexion, usuario.strip(), id);
            usuarios.modificar(conexion, idInstalacion(), id, nombre.strip(), usuario.strip(), rol);
            registrar(conexion, "EDITAR_USUARIO", id);
        });
    }

    public void cambiarEstado(UUID id, boolean activo) throws IOException, SQLException {
        ejecutarCambio(conexion -> {
            Usuario anterior = buscar(conexion, id);
            if (anterior.activo() == activo) return;
            if (!activo && anterior.rol() == Rol.ADMINISTRADOR)
                comprobarRetiroAdministrador(conexion, anterior);
            usuarios.cambiarEstado(conexion, idInstalacion(), id, activo);
            registrar(conexion, activo ? "ACTIVAR_USUARIO" : "DESACTIVAR_USUARIO", id);
        });
    }

    public void restablecerContrasena(UUID id, String contrasena) throws IOException, SQLException {
        String hash = Contrasenas.generarHash(contrasena);
        ejecutarCambio(conexion -> {
            buscar(conexion, id);
            usuarios.cambiarContrasena(conexion, idInstalacion(), id, hash);
            registrar(conexion, "RESTABLECER_CONTRASENA", id);
        });
    }

    private void verificarAdministrador(Connection conexion) throws SQLException {
        Instalacion instalacion = instalaciones.consultar(conexion);
        if (instalacion == null || !instalacion.id().equals(idInstalacion())
                || instalacion.modalidad() != sesion.instalacion().modalidad())
            throw new IllegalArgumentException("La sesión no corresponde a esta instalación.");
        Usuario actual = buscar(conexion, sesion.idUsuario());
        if (!actual.activo() || actual.rol() != Rol.ADMINISTRADOR)
            throw new IllegalArgumentException("La cuenta ya no tiene permisos de administración.");
    }

    private Usuario buscar(Connection conexion, UUID id) throws SQLException {
        Usuario usuario = usuarios.buscarPorId(conexion, idInstalacion(), id);
        if (usuario == null) throw new IllegalArgumentException("La cuenta no pertenece a esta instalación.");
        return usuario;
    }

    private void comprobarNombreDisponible(Connection conexion, String nombre, UUID id) throws SQLException {
        UsuarioDAO.Cuenta existente = usuarios.buscar(conexion, idInstalacion(), nombre);
        if (existente != null && !existente.id().equals(id))
            throw new IllegalArgumentException("El nombre de usuario ya existe.");
    }

    private void comprobarRetiroAdministrador(Connection conexion, Usuario usuario) throws SQLException {
        if (usuario.id().equals(sesion.idUsuario()))
            throw new IllegalArgumentException("No puede desactivar su propia cuenta ni retirar su rol de administrador.");
        if (usuario.activo() && usuarios.contarAdministradoresActivos(conexion, idInstalacion()) <= 1)
            throw new IllegalArgumentException("Debe quedar al menos un administrador activo.");
    }

    private void registrar(Connection conexion, String accion, UUID id) throws SQLException {
        auditoria.registrar(conexion, sesion.idUsuario(), accion, "USUARIO", id.toString(), "CORRECTO");
    }

    public static void validarDatos(String nombre, String usuario, Rol rol, Modalidad modalidad) {
        if (nombre == null || nombre.isBlank() || nombre.strip().length() > 150)
            throw new IllegalArgumentException("Introduzca un nombre de hasta 150 caracteres.");
        if (usuario == null || usuario.isBlank() || usuario.strip().length() > 80)
            throw new IllegalArgumentException("Introduzca un nombre de usuario de hasta 80 caracteres.");
        if (rol == null || !rol.permitidoEn(modalidad))
            throw new IllegalArgumentException("Seleccione un rol permitido para esta instalación.");
    }

    @FunctionalInterface
    private interface Cambio { void ejecutar(Connection conexion) throws SQLException; }

    /** Serializa los cambios de cuentas y guarda la auditoría en la misma transacción. */
    private void ejecutarCambio(Cambio cambio) throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            conexion.setAutoCommit(false);
            try {
                try (PreparedStatement bloqueo = conexion.prepareStatement(
                        "SELECT id_instalacion FROM instalacion WHERE id_instalacion = ? FOR UPDATE")) {
                    bloqueo.setObject(1, idInstalacion());
                    try (ResultSet filas = bloqueo.executeQuery()) {
                        if (!filas.next()) throw new IllegalArgumentException("Instalación no disponible.");
                    }
                }
                verificarAdministrador(conexion);
                cambio.ejecutar(conexion);
                conexion.commit();
            } catch (SQLException | RuntimeException error) {
                conexion.rollback();
                if (error instanceof SQLException sql && "23505".equals(sql.getSQLState()))
                    throw new IllegalArgumentException("El nombre de usuario ya existe.");
                throw error;
            }
        }
    }
}
