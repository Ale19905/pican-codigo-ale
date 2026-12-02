package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.model.Instalacion;
import com.pican.security.*;
import java.io.IOException;
import java.sql.*;

public final class AutenticacionService {
    private final InstalacionDAO instalaciones = new InstalacionDAO();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AuditoriaDAO auditoria = new AuditoriaDAO();

    // El servicio conserva la base elegida incluso si luego cambia la navegación.
    private final PerfilConexion perfil = ContextoConexion.actual();

    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }

    public Sesion iniciar(String usuario, String contrasena) throws IOException, SQLException {
        if (usuario == null || usuario.isBlank() || contrasena == null || contrasena.isEmpty())
            throw new IllegalArgumentException("Introduzca el usuario y la contraseña.");
        try (Connection conexion = abrir()) {
            Instalacion instalacion = instalaciones.consultar(conexion);
            if (instalacion == null) throw new IllegalArgumentException("Configure primero esta instalación.");
            UsuarioDAO.Cuenta cuenta = usuarios.buscar(conexion, instalacion.id(), usuario.strip());
            if (cuenta == null || !cuenta.activo() || !cuenta.rol().permitidoEn(instalacion.modalidad())
                    || !Contrasenas.coincide(contrasena, cuenta.hash())) {
                auditoria.registrar(conexion, cuenta == null ? null : cuenta.id(), "INICIAR_SESION", "USUARIO", null, "DENEGADO");
                throw new IllegalArgumentException("Usuario o contraseña incorrectos, o cuenta no disponible.");
            }
            auditoria.registrar(conexion, cuenta.id(), "INICIAR_SESION", "USUARIO", cuenta.id().toString(), "CORRECTO");
            return new Sesion(cuenta.id(), cuenta.nombre(), cuenta.usuario(), cuenta.rol(), instalacion);
        }
    }

    public void cerrar(Sesion sesion) throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            auditoria.registrar(conexion, sesion.idUsuario(), "CERRAR_SESION", "USUARIO", sesion.idUsuario().toString(), "CORRECTO");
        }
    }
}
