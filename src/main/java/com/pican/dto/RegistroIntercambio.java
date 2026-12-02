package com.pican.dto;

import com.pican.model.DatosDistribucion;
import com.pican.model.DatosProduccion;
import java.math.BigDecimal;
import java.util.UUID;

/** Una versión de un registro, sin usuarios ni credenciales de la base de origen. */
public record RegistroIntercambio(UUID id, int version, String tipo, String fecha,
        String producto, String destino, Long gallinasVivas, Long gallinasMuertas,
        Long huevosProducidos, Long huevosRotos, BigDecimal piensoKg, BigDecimal carneKg,
        BigDecimal cantidad, String observaciones, String usuarioOrigen, String fechaHoraOrigen) {
    public DatosProduccion produccion() {
        return new DatosProduccion(gallinasVivas, gallinasMuertas, huevosProducidos,
                huevosRotos, piensoKg, carneKg, observaciones);
    }
    public DatosDistribucion distribucion() { return new DatosDistribucion(cantidad, observaciones); }
    public String resumen() {
        return tipo.equals("PRODUCCION") ? "Huevos: " + valor(huevosProducidos) + " · Carne (kg): " + valor(carneKg)
                : producto + " / " + destino + " · " + valor(cantidad);
    }
    private static String valor(Object dato) { return dato == null ? "—" : dato.toString(); }
}
