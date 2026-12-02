package com.pican.service;

import com.pican.model.*;
import com.pican.model.Planificacion.*;
import java.math.BigDecimal;
import java.util.List;

/** Pruebas de reglas de planificación, sin alterar las bases de desarrollo. */
public final class PruebasPlanificacion {
    private static int pruebas;
    private static final DestinoProducto TURISMO = new DestinoProducto("HUEVOS", "Huevos", "U", "TURISMO", "Turismo");
    private static final DestinoProducto BALANCE = new DestinoProducto("HUEVOS", "Huevos", "U", "BALANCE", "Balance Nacional");
    private static final List<DestinoPlan> CATALOGO = List.of(fila(TURISMO, null), fila(BALANCE, null));

    public static void main(String[] args) {
        aceptar(() -> PlanificacionService.validarAnio(2030));
        rechazar(() -> PlanificacionService.validarAnio(999));
        rechazar(() -> PlanificacionService.validarAnio(10000));
        aceptar(() -> cantidad("HUEVOS", "0", false));
        aceptar(() -> cantidad("HUEVOS", "100.000", true));
        aceptar(() -> cantidad("CARNE", "12.345", false));
        aceptar(() -> cantidad("CARNE", "0.001", true));
        rechazar(() -> cantidad("HUEVOS", "0", true));
        rechazar(() -> cantidad("CARNE", "-1", false));
        rechazar(() -> cantidad("HUEVOS", "2.5", false));
        rechazar(() -> cantidad("HUEVOS", "2.5", true));
        rechazar(() -> cantidad("CARNE", "0.0001", true));
        rechazar(() -> cantidad("HUEVOS", "100000000000000000", true));
        rechazar(() -> PlanificacionService.validarCantidad("OTRO", BigDecimal.ONE, true));
        rechazar(() -> PlanificacionService.validarCantidad("HUEVOS", null, false));
        rechazar(() -> PlanificacionService.leerCantidad(""));
        rechazar(() -> PlanificacionService.leerCantidad("a"));
        igual(PlanificacionService.leerCantidad("12,5"), "12.5");
        igual(PlanificacionService.incremento(new BigDecimal("241400000"), new BigDecimal("211900000")), "13.92");
        igual(PlanificacionService.incremento(new BigDecimal("10051900"), new BigDecimal("1208800")), "731.56");
        igual(PlanificacionService.incremento(new BigDecimal("5"), new BigDecimal("10")), "-50.00");
        aceptar(() -> { if (PlanificacionService.incremento(BigDecimal.ONE, BigDecimal.ZERO) != null) throw new AssertionError(); });
        aceptar(() -> { if (PlanificacionService.incremento(BigDecimal.ONE, null) != null) throw new AssertionError(); });
        aceptar(() -> PlanificacionService.validarPlan("HUEVOS", List.of(fila(TURISMO, "10"), fila(BALANCE, "0")), CATALOGO));
        rechazar(() -> PlanificacionService.validarPlan("HUEVOS", List.of(fila(TURISMO, "10")), CATALOGO));
        rechazar(() -> PlanificacionService.validarPlan("HUEVOS", List.of(fila(TURISMO, "10"), fila(TURISMO, "5")), CATALOGO));
        rechazar(() -> PlanificacionService.validarPlan("HUEVOS", List.of(fila(TURISMO, "10"), fila(BALANCE, null)), CATALOGO));
        aceptar(() -> PlanificacionService.validarUebNueva(ueb(true, false, 10, 2, 1)));
        aceptar(() -> PlanificacionService.validarUebNueva(ueb(false, true, 0, 2, 0)));
        rechazar(() -> PlanificacionService.validarUebNueva(ueb(true, false, 0, 2, 1)));
        rechazar(() -> PlanificacionService.validarUebNueva(ueb(false, false, 0, 2, 1)));
        rechazar(() -> PlanificacionService.validarUebNueva(ueb(true, false, 10, 1, 2)));
        rechazar(() -> PlanificacionService.validarUebNueva(ueb(true, false, -1, 2, 1)));
        System.out.println("Correcto: " + pruebas + " comprobaciones de planificación superadas.");
    }
    private static Ueb ueb(boolean huevos, boolean carne, int capacidad, int naves, int ponedoras) {
        return new Ueb("TEST", "Unidad", "PINAR", huevos, carne, naves, ponedoras, capacidad, 0, 0, 0);
    }
    private static DestinoPlan fila(DestinoProducto destino, String cantidad) {
        return new DestinoPlan(destino, cantidad == null ? null : new BigDecimal(cantidad), null, null);
    }
    private static void cantidad(String producto, String valor, boolean meta) { PlanificacionService.validarCantidad(producto, new BigDecimal(valor), meta); }
    private static void aceptar(Runnable prueba) { prueba.run(); pruebas++; }
    private static void rechazar(Runnable prueba) {
        try { prueba.run(); throw new AssertionError("Se esperaba rechazo."); } catch (IllegalArgumentException esperado) { pruebas++; }
    }
    private static void igual(BigDecimal actual, String esperado) {
        if (actual == null || actual.compareTo(new BigDecimal(esperado)) != 0) throw new AssertionError("Esperado " + esperado + ", obtenido " + actual);
        pruebas++;
    }
}
