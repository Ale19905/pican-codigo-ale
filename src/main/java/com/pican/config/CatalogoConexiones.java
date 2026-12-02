package com.pican.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/** Guarda únicamente nombres de instalaciones y bases; no guarda contraseñas. */
public final class CatalogoConexiones {
    private final Path archivo;

    public CatalogoConexiones() {
        this(RutasConfiguracion.archivo("instalaciones.properties"));
    }

    public CatalogoConexiones(Path archivo) {
        this.archivo = archivo.toAbsolutePath();
    }

    public List<PerfilConexion> cargar() throws IOException {
        if (!Files.exists(archivo)) {
            String baseOriginal = ConfiguracionBaseDatos.cargar().getBaseDatos();
            return perfilesIniciales(baseOriginal);
        }
        Properties datos = new Properties();
        try (Reader lector = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
            datos.load(lector);
        }
        try {
            int cantidad = Integer.parseInt(datos.getProperty("cantidad", "0"));
            if (cantidad < 1 || cantidad > 200) throw new IllegalArgumentException();
            List<PerfilConexion> perfiles = new ArrayList<>();
            for (int i = 1; i <= cantidad; i++) {
                perfiles.add(new PerfilConexion(datos.getProperty("perfil." + i + ".nombre"),
                        datos.getProperty("perfil." + i + ".base")));
            }
            validar(perfiles);
            return List.copyOf(perfiles);
        } catch (IllegalArgumentException error) {
            throw new IOException("El archivo instalaciones.properties no tiene un formato válido.", error);
        }
    }

    private List<PerfilConexion> perfilesIniciales(String baseOriginal) {
        List<PerfilConexion> desarrollo = List.of(
                new PerfilConexion("Dirección Central", "pican_central"),
                new PerfilConexion("UEB 01", "pican_ueb_01"),
                new PerfilConexion("UEB 02", "pican_ueb_02"));
        // Reconoce las tres bases del entorno de desarrollo de las versiones anteriores.
        if (desarrollo.stream().anyMatch(p -> p.baseDatos().equals(baseOriginal))) {
            return desarrollo;
        }
        return List.of(new PerfilConexion(baseOriginal, baseOriginal));
    }

    public void guardar(List<PerfilConexion> perfiles) throws IOException {
        validar(perfiles);
        Properties datos = new Properties();
        datos.setProperty("cantidad", String.valueOf(perfiles.size()));
        for (int i = 0; i < perfiles.size(); i++) {
            PerfilConexion perfil = perfiles.get(i);
            String prefijo = "perfil." + (i + 1) + ".";
            datos.setProperty(prefijo + "nombre", perfil.nombre());
            datos.setProperty(prefijo + "base", perfil.baseDatos());
        }
        // Escribimos primero en un archivo temporal para no perder la lista anterior.
        Path temporal = Files.createTempFile(archivo.getParent(), "pican-conexiones-", ".tmp");
        try {
            try (Writer escritor = Files.newBufferedWriter(temporal, StandardCharsets.UTF_8)) {
                datos.store(escritor, "Conexiones locales de PICAN");
            }
            try {
                Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporal);
        }
    }

    private void validar(List<PerfilConexion> perfiles) {
        if (perfiles.isEmpty() || perfiles.size() > 200) {
            throw new IllegalArgumentException("Debe haber entre 1 y 200 conexiones.");
        }
        Set<String> bases = new HashSet<>();
        for (PerfilConexion perfil : perfiles) {
            if (!bases.add(perfil.baseDatos())) {
                throw new IllegalArgumentException("La base " + perfil.baseDatos() + " ya está en la lista.");
            }
        }
    }
}
