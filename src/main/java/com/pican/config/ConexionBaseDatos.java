package com.pican.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Abre conexiones JDBC. El código que las utiliza es responsable de cerrarlas. */
public final class ConexionBaseDatos {
    private final ConfiguracionBaseDatos configuracion;

    public ConexionBaseDatos(ConfiguracionBaseDatos configuracion) {
        this.configuracion = configuracion;
    }

    public Connection abrir() throws SQLException {
        Properties opciones = new Properties();
        opciones.setProperty("user", configuracion.getUsuario());
        opciones.setProperty("password", configuracion.getContrasena());
        opciones.setProperty("connectTimeout", "5");
        opciones.setProperty("socketTimeout", "10");
        opciones.setProperty("currentSchema", "public");
        return DriverManager.getConnection(configuracion.getUrl(), opciones);
    }
}
