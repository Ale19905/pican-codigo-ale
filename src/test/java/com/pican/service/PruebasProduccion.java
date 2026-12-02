package com.pican.service;

import com.pican.model.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Pruebas de reglas de negocio sin conexión a PostgreSQL. */
public final class PruebasProduccion {
    private static int pruebas;
    public static void main(String[] args) {
        Ueb huevos = unidad(true, false);
        Ueb carne = unidad(false, true);
        Ueb mixta = unidad(true, true);
        LocalDate fecha = LocalDate.of(2030, 1, 1);
        DatosProduccion normal = datos(100L, 0L, 50L, 60L, "12.345", null);
        aceptar(() -> ProduccionService.validarDatos(huevos, fecha, normal));
        aceptar(() -> ProduccionService.validarDatos(huevos, fecha, datos(0L, 0L, 0L, 0L, "0", null)));
        aceptar(() -> ProduccionService.validarDatos(carne, fecha, datos(null, null, null, null, null, "10.25")));
        aceptar(() -> ProduccionService.validarDatos(mixta, fecha, datos(100L, 2L, 50L, 60L, "12.345", "0")));
        comprobar(ProduccionService.superaCapacidad(huevos, normal));
        comprobar(!ProduccionService.superaCapacidad(huevos, datos(90L, 0L, 0L, 0L, "0", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, null, normal));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(null, 0L, 50L, 60L, "12", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, -1L, 50L, 60L, "12", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, 0L, -1L, 60L, "12", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, 0L, 50L, -1L, "12", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, 0L, 50L, 60L, "-1", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, 0L, 50L, 60L, "1.2345", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, 0L, 50L, 60L, "100000000000000000", null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, 0L, 50L, 60L, null, null)));
        rechazar(() -> ProduccionService.validarDatos(huevos, fecha, datos(100L, 0L, 50L, 60L, "12", "2")));
        rechazar(() -> ProduccionService.validarDatos(carne, fecha, normal));
        rechazar(() -> ProduccionService.validarDatos(mixta, fecha, normal));
        rechazar(() -> ProduccionService.validarDatos(carne, fecha, datos(null, null, null, null, null, "-1")));
        UUID id = UUID.randomUUID();
        OffsetDateTime hora = OffsetDateTime.now();
        ParteDiario pendiente = parte(id, fecha, 1, normal, EstadoRegistro.PENDIENTE_ENVIO, hora);
        ParteDiario rechazado = parte(id, fecha, 1, normal, EstadoRegistro.RECHAZADO, hora);
        aceptar(() -> ProduccionService.comprobarEdicion(pendiente, pendiente));
        aceptar(() -> ProduccionService.comprobarEdicion(rechazado, rechazado));
        rechazar(() -> ProduccionService.comprobarEdicion(pendiente, null));
        rechazar(() -> ProduccionService.comprobarEdicion(pendiente, parte(id, fecha, 1, normal, EstadoRegistro.EXPORTADO, hora)));
        rechazar(() -> ProduccionService.comprobarEdicion(pendiente, parte(id, fecha, 1, normal, EstadoRegistro.ACEPTADO, hora)));
        rechazar(() -> ProduccionService.comprobarEdicion(pendiente, parte(id, fecha, 1, normal, EstadoRegistro.PENDIENTE_REVISION, hora)));
        rechazar(() -> ProduccionService.comprobarEdicion(rechazado, parte(id, fecha, 2, normal, EstadoRegistro.PENDIENTE_ENVIO, hora)));
        rechazar(() -> ProduccionService.comprobarEdicion(pendiente, parte(id, fecha, 1, normal, EstadoRegistro.PENDIENTE_ENVIO, hora.plusSeconds(1))));
        System.out.println("Correcto: " + pruebas + " comprobaciones de producción superadas.");
    }

    private static Ueb unidad(boolean huevos, boolean carne) {
        return new Ueb("TEST", "Unidad", "PINAR", huevos, carne, 1, huevos ? 1 : 0, 90, 0, 0, 0);
    }
    private static DatosProduccion datos(Long vivas, Long muertas, Long huevos, Long rotos, String pienso, String carne) {
        return new DatosProduccion(vivas, muertas, huevos, rotos, pienso == null ? null : new BigDecimal(pienso),
                carne == null ? null : new BigDecimal(carne), null);
    }
    private static ParteDiario parte(UUID id, LocalDate fecha, int version, DatosProduccion datos,
                                     EstadoRegistro estado, OffsetDateTime hora) {
        return new ParteDiario(id, fecha, version, datos, estado, "jefe", hora, null);
    }
    private static void aceptar(Runnable accion) { accion.run(); pruebas++; }
    private static void comprobar(boolean condicion) {
        if (!condicion) throw new AssertionError("La condición no se cumple.");
        pruebas++;
    }
    private static void rechazar(Runnable accion) {
        try { accion.run(); throw new AssertionError("Se esperaba un rechazo."); }
        catch (IllegalArgumentException esperado) { pruebas++; }
    }
}
