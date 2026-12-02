package com.pican.config;

/** Nombre visible y base de datos de una instalación del mismo servidor local. */
public record PerfilConexion(String nombre, String baseDatos) {
    public PerfilConexion {
        if (nombre == null || nombre.isBlank() || nombre.strip().length() > 100) {
            throw new IllegalArgumentException("Introduzca un nombre de instalación de hasta 100 caracteres.");
        }
        if (baseDatos == null || !baseDatos.strip().matches("[A-Za-z0-9_]{1,63}")) {
            throw new IllegalArgumentException("La base debe tener entre 1 y 63 letras, números o guiones bajos.");
        }
        nombre = nombre.strip();
        baseDatos = baseDatos.strip();
    }

    @Override
    public String toString() {
        return nombre + " — " + baseDatos;
    }
}
