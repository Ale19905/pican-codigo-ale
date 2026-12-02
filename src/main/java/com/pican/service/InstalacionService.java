package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.model.*;
import com.pican.security.Contrasenas;
import java.io.IOException;
import java.sql.*;
import java.util.List;
import java.util.UUID;

public final class InstalacionService {
    private final InstalacionDAO instalaciones = new InstalacionDAO();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AuditoriaDAO auditoria = new AuditoriaDAO();

    // El servicio conserva la base elegida incluso si luego cambia la navegación.
    private final PerfilConexion perfil = ContextoConexion.actual();

    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }

    public Instalacion consultar() throws IOException, SQLException {
        try (Connection conexion = abrir()) { return instalaciones.consultar(conexion); }
    }

    public List<Municipio> municipios() throws IOException, SQLException {
        try (Connection conexion = abrir()) { return instalaciones.consultarMunicipios(conexion); }
    }

    public void configurar(Modalidad modalidad, Ueb ueb, String nombre, String usuario,
                           String contrasena) throws IOException, SQLException {
        validarConfiguracion(modalidad, ueb, nombre, usuario);
        String hash = Contrasenas.generarHash(contrasena);
        try (Connection conexion = abrir()) {
            conexion.setAutoCommit(false);
            try {
                if (instalaciones.consultar(conexion) != null)
                    throw new IllegalArgumentException("Esta base ya tiene una instalación configurada.");
                if (modalidad == Modalidad.UEB) instalaciones.insertarUeb(conexion, ueb);
                UUID id = instalaciones.insertar(conexion, modalidad, ueb == null ? null : ueb.codigo());
                UUID admin = usuarios.insertar(conexion, id, nombre.strip(), usuario.strip(), Rol.ADMINISTRADOR, hash);
                auditoria.registrar(conexion, admin, "CONFIGURAR_INSTALACION", "INSTALACION", id.toString(), "CORRECTO");
                conexion.commit();
            } catch (SQLException | RuntimeException error) {
                conexion.rollback();
                throw error;
            }
        }
    }

    public static void validarConfiguracion(Modalidad modalidad, Ueb ueb, String nombre, String usuario) {
        if (modalidad == null || (modalidad == Modalidad.UEB) != (ueb != null))
            throw new IllegalArgumentException("Seleccione la modalidad y complete los datos correspondientes.");
        validarTexto(nombre, 150, "Nombre del administrador");
        validarTexto(usuario, 80, "Nombre de usuario");
        if (ueb != null) PlanificacionService.validarUebNueva(ueb);
    }

    public static void validarUeb(Ueb ueb) {
        validarTexto(ueb.codigo(), 40, "Código de UEB");
        validarTexto(ueb.nombre(), 150, "Nombre de UEB");
        validarTexto(ueb.municipio(), 30, "Municipio");
        if (!ueb.produceHuevos() && !ueb.produceCarne())
            throw new IllegalArgumentException("Seleccione al menos una actividad productiva.");
        if (ueb.navesTotales() < 0 || ueb.navesPonedoras() < 0 || ueb.capacidadGallinas() < 0
                || ueb.equiposBombeo() < 0 || ueb.tractores() < 0 || ueb.camiones() < 0)
            throw new IllegalArgumentException("Los recursos no pueden ser negativos.");
        if (ueb.navesPonedoras() > ueb.navesTotales())
            throw new IllegalArgumentException("Las naves de ponedoras no pueden superar las naves totales.");
    }

    private static void validarTexto(String valor, int maximo, String campo) {
        if (valor == null || valor.isBlank() || valor.strip().length() > maximo)
            throw new IllegalArgumentException(campo + ": introduzca entre 1 y " + maximo + " caracteres.");
    }
}
