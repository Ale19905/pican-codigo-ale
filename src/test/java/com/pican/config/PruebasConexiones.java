package com.pican.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Pruebas locales sin PostgreSQL ni JavaFX. Ejecutar main desde IntelliJ. */
public final class PruebasConexiones {
    public static void main(String[] args) throws Exception {
        PerfilConexion central = new PerfilConexion("Dirección Central", "pican_central");
        PerfilConexion ueb = new PerfilConexion("Briones I", "pican_ueb_01");
        Path carpeta = Files.createTempDirectory("pican-pruebas-");
        Path archivo = carpeta.resolve("instalaciones.properties");
        try {
            CatalogoConexiones catalogo = new CatalogoConexiones(archivo);
            catalogo.guardar(List.of(central, ueb));
            comprobar(catalogo.cargar().equals(List.of(central, ueb)), "Guardar y recuperar conexiones");
            rechazar(() -> catalogo.guardar(List.of(central, central)), "Bases duplicadas");
            comprobar(catalogo.cargar().equals(List.of(central, ueb)), "Conservar lista tras error");
            rechazar(() -> catalogo.guardar(List.of()), "Lista vacía");
            rechazar(() -> new PerfilConexion("Error", "base?user=otro"), "Nombre de base inválido");
            catalogo.guardar(List.of(ueb));
            comprobar(catalogo.cargar().equals(List.of(ueb)), "Configuración de una sola instalación");

            ContextoConexion.seleccionar(central);
            PerfilConexion perfilAnterior = ContextoConexion.actual();
            ContextoConexion.seleccionar(ueb);
            comprobar(perfilAnterior.equals(central) && ContextoConexion.actual().equals(ueb),
                    "El perfil anterior permanece independiente");
            ContextoConexion.limpiar();
            try {
                ContextoConexion.actual();
                throw new AssertionError("No debe haber conexión activa después de salir");
            } catch (IllegalStateException esperado) {
                System.out.println("Correcto: contexto limpio");
            }

            ConfiguracionBaseDatos original = new ConfiguracionBaseDatos(
                    "jdbc:postgresql://localhost:5432/pican_central?sslmode=disable", "pican_app", "clave-prueba");
            ConfiguracionBaseDatos configuracionUeb = original.paraPerfil(ueb);
            comprobar(configuracionUeb.getUrl().equals("jdbc:postgresql://localhost:5432/pican_ueb_01?sslmode=disable"),
                    "Cambiar solamente la base de la URL");
            comprobar(configuracionUeb.getUsuario().equals(original.getUsuario())
                    && configuracionUeb.getContrasena().equals(original.getContrasena()), "Conservar credenciales");
            comprobar(original.getBaseDatos().equals("pican_central"), "No modificar configuración original");
            String propiedad = System.getProperty("pican.distribucion");
            try {
                System.clearProperty("pican.distribucion");
                comprobar(RutasConfiguracion.archivo("configuracion.properties")
                        .equals(Path.of("configuracion.properties")), "Ruta de desarrollo");
                System.setProperty("pican.distribucion", "true");
                comprobar(RutasConfiguracion.archivo("configuracion.properties")
                        .equals(Path.of(System.getProperty("user.home"), "PICAN", "configuracion.properties")),
                        "Ruta de la distribución portátil");
                comprobar(RutasConfiguracion.archivo("instalaciones.properties").getParent()
                        .equals(RutasConfiguracion.archivo("configuracion.properties").getParent()),
                        "Ambos archivos permanecen en la misma carpeta");
            } finally {
                if (propiedad == null) System.clearProperty("pican.distribucion");
                else System.setProperty("pican.distribucion", propiedad);
            }
            System.out.println("Todas las pruebas de conexiones han finalizado correctamente.");
        } finally {
            Files.deleteIfExists(archivo);
            Files.deleteIfExists(carpeta);
        }
    }

    private static void comprobar(boolean condicion, String descripcion) {
        if (!condicion) throw new AssertionError(descripcion);
        System.out.println("Correcto: " + descripcion);
    }

    private static void rechazar(Operacion operacion, String descripcion) throws Exception {
        try {
            operacion.ejecutar();
            throw new AssertionError("Debía rechazarse: " + descripcion);
        } catch (IllegalArgumentException esperado) {
            System.out.println("Correcto: " + descripcion);
        }
    }

    @FunctionalInterface
    private interface Operacion {
        void ejecutar() throws Exception;
    }
}
