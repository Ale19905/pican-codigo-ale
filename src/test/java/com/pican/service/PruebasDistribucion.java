package com.pican.service;

import com.pican.model.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Comprueba reglas de distribución sin requerir una base de datos. */
public final class PruebasDistribucion {
    private static int pruebas;
    private static final Ueb MIXTA = unidad(true, true);
    private static final Ueb HUEVOS = unidad(true, false);
    private static final Ueb CARNE = unidad(false, true);
    private static final DestinoProducto H = new DestinoProducto("HUEVOS", "Huevos", "U", "TURISMO", "Turismo");
    private static final DestinoProducto C = new DestinoProducto("CARNE", "Carne de ave", "kg", "MERCADO_MLC", "Mercado MLC");
    private static final List<DestinoProducto> CATALOGO = List.of(H, C);
    private static final LocalDate FECHA = LocalDate.of(2030, 1, 1);

    public static void main(String[] args) {
        aceptar(() -> validar(MIXTA, H, "100"));
        aceptar(() -> validar(HUEVOS, H, "0"));
        aceptar(() -> validar(HUEVOS, H, "10.000"));
        aceptar(() -> validar(CARNE, C, "1.125"));
        aceptar(() -> validar(MIXTA, C, "0"));
        aceptar(() -> validar(MIXTA, H, "99999999999999999"));
        rechazar(() -> validar(HUEVOS, C, "1"));
        rechazar(() -> validar(CARNE, H, "1"));
        rechazar(() -> validar(MIXTA, null, "1"));
        rechazar(() -> validar(MIXTA, H, "-1"));
        rechazar(() -> validar(MIXTA, H, "1.5"));
        rechazar(() -> validar(MIXTA, C, "0.0001"));
        rechazar(() -> validar(MIXTA, H, "100000000000000000"));
        rechazar(() -> validar(MIXTA, C, null));
        rechazar(() -> validar(MIXTA, new DestinoProducto("CARNE", "Carne de ave", "kg", "TURISMO", "Turismo"), "1"));
        rechazar(() -> DistribucionService.validarDatos(MIXTA, null, H, datos("1"), CATALOGO));
        rechazar(() -> DistribucionService.validarDatos(MIXTA, FECHA, H, null, CATALOGO));
        mensaje(() -> DistribucionService.validarSeleccion(MIXTA, null, null, CATALOGO),
                "Seleccione un producto correspondiente a la actividad de la UEB.");
        mensaje(() -> DistribucionService.validarSeleccion(MIXTA, "HUEVOS", null, CATALOGO),
                "Seleccione un destino válido.");
        mensaje(() -> DistribucionService.validarSeleccion(MIXTA, "HUEVOS", C, CATALOGO),
                "El destino seleccionado no corresponde al producto indicado.");
        mensaje(() -> validar(MIXTA, H, "-1"), "La cantidad distribuida no puede ser negativa.");
        mensaje(() -> validar(MIXTA, H, "2.5"), "La cantidad de huevos debe ser un número entero.");
        mensaje(() -> validar(MIXTA, H, null), "Introduzca la cantidad distribuida.");
        UUID id = UUID.randomUUID();
        OffsetDateTime hora = OffsetDateTime.now();
        RegistroDistribucion pendiente = registro(id, 1, EstadoRegistro.PENDIENTE_ENVIO, hora);
        RegistroDistribucion rechazado = registro(id, 1, EstadoRegistro.RECHAZADO, hora);
        aceptar(() -> DistribucionService.comprobarEdicion(pendiente, pendiente));
        aceptar(() -> DistribucionService.comprobarEdicion(rechazado, rechazado));
        rechazar(() -> DistribucionService.comprobarEdicion(pendiente, null));
        rechazar(() -> DistribucionService.comprobarEdicion(pendiente, registro(id, 1, EstadoRegistro.EXPORTADO, hora)));
        rechazar(() -> DistribucionService.comprobarEdicion(pendiente, registro(id, 1, EstadoRegistro.ACEPTADO, hora)));
        rechazar(() -> DistribucionService.comprobarEdicion(pendiente, registro(id, 1, EstadoRegistro.PENDIENTE_REVISION, hora)));
        rechazar(() -> DistribucionService.comprobarEdicion(rechazado, registro(id, 2, EstadoRegistro.PENDIENTE_ENVIO, hora)));
        rechazar(() -> DistribucionService.comprobarEdicion(pendiente, registro(id, 1, EstadoRegistro.PENDIENTE_ENVIO, hora.plusSeconds(1))));
        rechazar(() -> DistribucionService.comprobarEdicion(pendiente, registro(UUID.randomUUID(), 1, EstadoRegistro.PENDIENTE_ENVIO, hora)));
        System.out.println("Correcto: " + pruebas + " comprobaciones de distribución superadas.");
    }

    private static Ueb unidad(boolean huevos, boolean carne) {
        return new Ueb("TEST", "Unidad", "PINAR", huevos, carne, 1, 1, 90, 0, 0, 0);
    }
    private static DatosDistribucion datos(String cantidad) {
        return new DatosDistribucion(cantidad == null ? null : new BigDecimal(cantidad), null);
    }
    private static void validar(Ueb ueb, DestinoProducto destino, String cantidad) {
        DistribucionService.validarDatos(ueb, FECHA, destino, datos(cantidad), CATALOGO);
    }
    private static RegistroDistribucion registro(UUID id, int version, EstadoRegistro estado, OffsetDateTime hora) {
        return new RegistroDistribucion(id, FECHA, H, version, datos("10"), estado, "jefe", hora, null);
    }
    private static void aceptar(Runnable accion) { accion.run(); pruebas++; }
    private static void mensaje(Runnable accion, String esperado) {
        try { accion.run(); throw new AssertionError("Se esperaba un rechazo."); }
        catch (IllegalArgumentException error) {
            if (!esperado.equals(error.getMessage())) throw new AssertionError(error.getMessage());
            pruebas++;
        }
    }
    private static void rechazar(Runnable accion) {
        try { accion.run(); throw new AssertionError("Se esperaba un rechazo."); }
        catch (IllegalArgumentException esperado) { pruebas++; }
    }
}
