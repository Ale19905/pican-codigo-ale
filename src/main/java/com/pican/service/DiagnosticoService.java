package com.pican.service;

import com.pican.config.ConexionBaseDatos;
import com.pican.config.ConfiguracionBaseDatos;
import com.pican.config.ContextoConexion;
import com.pican.config.PerfilConexion;
import com.pican.dao.DiagnosticoDAO;
import com.pican.dto.DiagnosticoBaseDatos;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

/** Coordina la lectura de configuración y la comprobación JDBC. */
public final class DiagnosticoService {
    private final DiagnosticoDAO diagnosticoDAO = new DiagnosticoDAO();

    private final PerfilConexion perfil;

    public DiagnosticoService() {
        this(ContextoConexion.actual());
    }

    public DiagnosticoService(PerfilConexion perfil) {
        this.perfil = perfil;
    }

    public DiagnosticoBaseDatos comprobar() throws IOException, SQLException {
        ConfiguracionBaseDatos configuracion = ConfiguracionBaseDatos.cargar(perfil);
        ConexionBaseDatos conexiones = new ConexionBaseDatos(configuracion);
        try (Connection conexion = conexiones.abrir()) {
            conexion.setReadOnly(true);
            return diagnosticoDAO.consultar(conexion);
        }
    }
}
