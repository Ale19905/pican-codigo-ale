package com.pican.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Resultado de una consulta. Un valor nulo representa información no disponible. */
public record Informe(String titulo, String filtros, String nota, List<String> columnas,
                      List<List<Object>> filas, String unidadGrafico, List<Barra> barras) {
    public enum Tipo {
        INFRAESTRUCTURA("Infraestructura productiva"), EFICIENCIA("Eficiencia productiva"),
        DISTRIBUCION("Distribución de producción"), METAS("Cumplimiento de metas"),
        CONTROL("Control de partes recibidos");
        private final String texto;
        Tipo(String texto) { this.texto = texto; }
        @Override public String toString() { return texto; }
    }
    public record Filtro(Tipo tipo, LocalDate desde, LocalDate hasta, String ueb) { }
    public record Barra(String nombre, BigDecimal valor) { }
    public record Dato(String ueb, LocalDate fecha, String tipo, String producto, String destino,
                       EstadoRegistro estado, BigDecimal vivas, BigDecimal muertas, BigDecimal huevos,
                       BigDecimal rotos, BigDecimal pienso, BigDecimal carne, BigDecimal cantidad) { }
    public static List<Object> fila(Object... valores) {
        return Collections.unmodifiableList(Arrays.asList(valores));
    }
    public static String texto(Object valor) {
        if (valor == null) return "Sin información";
        if (valor instanceof BigDecimal numero) return numero.stripTrailingZeros().toPlainString();
        return valor.toString();
    }
}
