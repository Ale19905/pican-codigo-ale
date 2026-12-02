package com.pican.model;

import java.math.BigDecimal;
import java.util.List;

/** Datos de planificación global. Las cantidades se almacenan en unidades o kg. */
public final class Planificacion {
    private Planificacion() { }

    public record Producto(String codigo, String nombre, String unidad) {
        @Override public String toString() { return nombre; }
    }

    public record DestinoPlan(DestinoProducto destino, BigDecimal cantidad,
                              String observaciones, String origen) { }

    public record Meta(Producto producto, BigDecimal valor, BigDecimal base2019,
                       String observaciones, String origen) { }

    public record Referencia(int tabla, int anio, String renglon, String unidad,
                             BigDecimal valor, String naturaleza, boolean conciliado,
                             String fuente, String nota) { }

    public record Infraestructura(List<Ueb> unidades, List<Municipio> municipios) { }
}
