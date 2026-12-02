package com.pican.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee la configuración local sin guardar credenciales en el código fuente. */
public final class ConfiguracionBaseDatos {
    private static final Pattern FORMATO_URL = Pattern.compile("(jdbc:postgresql://[^/]+/)([A-Za-z0-9_]{1,63})(\\?.*)?");
    private final String url;
    private final String usuario;
    private final String contrasena;

    ConfiguracionBaseDatos(String url, String usuario, String contrasena) {
        this.url = url;
        this.usuario = usuario;
        this.contrasena = contrasena;
    }

    public static ConfiguracionBaseDatos cargar() throws IOException {
        Path archivo = RutasConfiguracion.archivo("configuracion.properties");
        Properties propiedades = new Properties();
        if (Files.isRegularFile(archivo)) {
            try (Reader lector = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
                propiedades.load(lector);
            }
        }

        // Las variables de entorno permiten usar credenciales sin escribirlas en un archivo.
        String url = obtenerValor(propiedades, "db.url", "PICAN_DB_URL");
        String usuario = obtenerValor(propiedades, "db.usuario", "PICAN_DB_USUARIO");
        String contrasena = obtenerValor(propiedades, "db.contrasena", "PICAN_DB_CONTRASENA");

        if (url.isBlank() || usuario.isBlank() || contrasena.isBlank()) {
            throw new IOException("Complete configuracion.properties o las variables PICAN_DB_*.");
        }
        if (!FORMATO_URL.matcher(url.strip()).matches()) {
            throw new IOException("Use una URL JDBC como jdbc:postgresql://localhost:5432/pican_central.");
        }
        return new ConfiguracionBaseDatos(url.strip(), usuario.strip(), contrasena);
    }

    /** Conserva el servidor y las credenciales; sustituye solamente la base de datos. */
    public static ConfiguracionBaseDatos cargar(PerfilConexion perfil) throws IOException {
        return cargar().paraPerfil(perfil);
    }

    ConfiguracionBaseDatos paraPerfil(PerfilConexion perfil) {
        Matcher partes = FORMATO_URL.matcher(url);
        if (!partes.matches()) throw new IllegalStateException("URL JDBC inválida.");
        String opciones = partes.group(3) == null ? "" : partes.group(3);
        return new ConfiguracionBaseDatos(partes.group(1) + perfil.baseDatos() + opciones,
                usuario, contrasena);
    }

    public String getBaseDatos() {
        Matcher partes = FORMATO_URL.matcher(url);
        if (!partes.matches()) throw new IllegalStateException("URL JDBC inválida.");
        return partes.group(2);
    }

    private static String obtenerValor(Properties propiedades, String clave, String variable) {
        String valor = System.getenv(variable);
        return valor != null ? valor : propiedades.getProperty(clave, "");
    }

    public String getUrl() {
        return url;
    }

    public String getUsuario() {
        return usuario;
    }

    public String getContrasena() {
        return contrasena;
    }
}
