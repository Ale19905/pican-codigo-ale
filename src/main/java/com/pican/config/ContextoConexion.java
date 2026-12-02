package com.pican.config;

/** Mantiene la instalación elegida durante la navegación, nunca una sesión de usuario. */
public final class ContextoConexion {
    private static PerfilConexion activo;

    private ContextoConexion() { }

    public static void seleccionar(PerfilConexion perfil) {
        activo = java.util.Objects.requireNonNull(perfil);
    }

    public static PerfilConexion actual() {
        if (activo == null) {
            throw new IllegalStateException("Seleccione una instalación primero.");
        }
        return activo;
    }

    public static void limpiar() {
        activo = null;
    }
}
