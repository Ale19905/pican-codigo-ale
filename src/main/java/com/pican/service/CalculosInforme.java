package com.pican.service;

import com.pican.model.*;
import com.pican.model.Informe.Dato;
import java.math.*;
import java.util.*;
import java.util.function.Function;

/** Fórmulas del DCUS. No se convierte la ausencia de datos en cero. */
public final class CalculosInforme {
    private CalculosInforme() { }
    public static BigDecimal suma(List<Dato> datos, Function<Dato, BigDecimal> campo) {
        return datos.stream().map(campo).filter(Objects::nonNull).reduce(BigDecimal::add).orElse(null);
    }
    public static BigDecimal dividir(BigDecimal a, BigDecimal b) {
        return a == null || b == null || b.signum() == 0 ? null : a.divide(b, 6, RoundingMode.HALF_UP);
    }
    public static BigDecimal porcentaje(BigDecimal a, BigDecimal b) {
        return a == null ? null : dividir(a.multiply(BigDecimal.valueOf(100)), b);
    }
    public static BigDecimal promedioGallinas(List<Dato> partes) {
        Map<String,List<Dato>> porUeb = new HashMap<>();
        for (Dato p : partes) if (p.vivas() != null) porUeb.computeIfAbsent(p.ueb(), k -> new ArrayList<>()).add(p);
        return porUeb.values().stream().map(p -> dividir(suma(p, Dato::vivas), BigDecimal.valueOf(p.size())))
                .reduce(BigDecimal::add).orElse(null);
    }
    public static BigDecimal aprovechamiento(List<Dato> partes, List<Ueb> unidades) {
        Map<String,Integer> capacidad = new HashMap<>();
        unidades.forEach(u -> capacidad.put(u.codigo(), u.capacidadGallinas()));
        List<Dato> conVivas = partes.stream().filter(p -> p.vivas() != null).toList();
        BigDecimal totalCapacidad = conVivas.stream().map(p -> BigDecimal.valueOf(capacidad.getOrDefault(p.ueb(), 0)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return porcentaje(suma(conVivas, Dato::vivas), totalCapacidad);
    }
    public static List<Dato> operativos(List<Dato> datos, boolean central) {
        return datos.stream().filter(d -> !central || d.estado() == EstadoRegistro.ACEPTADO).toList();
    }
    public static List<Dato> partes(List<Dato> datos) {
        return datos.stream().filter(d -> d.tipo().equals("PRODUCCION")).toList();
    }
}
