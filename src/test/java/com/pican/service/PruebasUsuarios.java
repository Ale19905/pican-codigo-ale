package com.pican.service;

import com.pican.model.Modalidad;
import com.pican.model.Rol;
import com.pican.security.Contrasenas;

/** Comprueba las validaciones puras, sin modificar ninguna base de datos. */
public final class PruebasUsuarios {
    public static void main(String[] args) {
        UsuarioService.validarDatos("Jefe de UEB", "jefe", Rol.JEFE_UEB, Modalidad.UEB);
        UsuarioService.validarDatos("Estadística", "estadistica", Rol.ESPECIALISTA_ESTADISTICA, Modalidad.CENTRAL);
        UsuarioService.validarDatos("Producción", "produccion", Rol.ESPECIALISTA_PRODUCCION, Modalidad.CENTRAL);
        UsuarioService.validarDatos("Admin", "admin", Rol.ADMINISTRADOR, Modalidad.UEB);
        UsuarioService.validarDatos("Admin", "admin", Rol.ADMINISTRADOR, Modalidad.CENTRAL);
        rechazar(() -> UsuarioService.validarDatos("Jefe", "jefe", Rol.JEFE_UEB, Modalidad.CENTRAL));
        rechazar(() -> UsuarioService.validarDatos("Estadística", "estadistica", Rol.ESPECIALISTA_ESTADISTICA, Modalidad.UEB));
        rechazar(() -> UsuarioService.validarDatos("Producción", "produccion", Rol.ESPECIALISTA_PRODUCCION, Modalidad.UEB));
        rechazar(() -> UsuarioService.validarDatos("", "admin", Rol.ADMINISTRADOR, Modalidad.CENTRAL));
        rechazar(() -> UsuarioService.validarDatos("Admin", "  ", Rol.ADMINISTRADOR, Modalidad.CENTRAL));
        rechazar(() -> UsuarioService.validarDatos("Admin", "a".repeat(81), Rol.ADMINISTRADOR, Modalidad.CENTRAL));
        rechazar(() -> UsuarioService.validarDatos("Admin", "admin", null, Modalidad.CENTRAL));
        Contrasenas.validar("Clave123");
        rechazar(() -> Contrasenas.validar("1234567"));
        rechazar(() -> Contrasenas.validar("á".repeat(37)));
        System.out.println("Correcto: las 15 comprobaciones de usuarios y contraseñas han pasado.");
    }

    private static void rechazar(Runnable operacion) {
        try {
            operacion.run();
            throw new AssertionError("La validación debía rechazar los datos.");
        } catch (IllegalArgumentException esperado) {
            // El dato no cumple las reglas de negocio.
        }
    }
}
