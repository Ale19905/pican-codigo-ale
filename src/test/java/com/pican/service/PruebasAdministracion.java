package com.pican.service;

import com.pican.config.ContextoConexion;
import com.pican.config.PerfilConexion;
import com.pican.model.*;
import com.pican.security.Sesion;
import java.time.LocalDate;
import java.util.UUID;

/** Comprueba permisos y filtros inválidos antes de abrir una conexión. */
public final class PruebasAdministracion {
    public static void main(String[] args) throws Exception {
        ContextoConexion.seleccionar(new PerfilConexion("Prueba", "pican_prueba"));
        try {
            for (Modalidad modalidad : Modalidad.values()) {
                Instalacion i = new Instalacion(UUID.randomUUID(), modalidad,
                        modalidad == Modalidad.UEB ? "UEB01" : null, "Prueba");
                for (Rol rol : Rol.values()) {
                    Sesion s = new Sesion(UUID.randomUUID(), "Prueba", "prueba", rol, i);
                    if (rol == Rol.ADMINISTRADOR) {
                        AdministracionService servicio = new AdministracionService(s);
                        rechazar(() -> servicio.historial(LocalDate.of(2026, 2, 1),
                                LocalDate.of(2026, 1, 1), null, null, 0));
                        rechazar(() -> servicio.historial(null, null, null, null, -1));
                    } else {
                        rechazar(() -> new AdministracionService(s));
                    }
                }
            }
            rechazar(() -> new AdministracionService(null));
            System.out.println("Correcto: 11 comprobaciones de administración.");
        } finally {
            ContextoConexion.limpiar();
        }
    }

    private static void rechazar(Operacion operacion) throws Exception {
        try {
            operacion.ejecutar();
        } catch (IllegalArgumentException esperado) {
            return;
        }
        throw new AssertionError("La operación debía ser rechazada.");
    }

    @FunctionalInterface
    private interface Operacion { void ejecutar() throws Exception; }
}
