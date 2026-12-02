package com.pican.model;

import java.math.BigDecimal;

/** Las cantidades no aplicables a la actividad de la UEB se guardan como null. */
public record DatosProduccion(Long gallinasVivas, Long gallinasMuertas,
                              Long huevosProducidos, Long huevosRotos,
                              BigDecimal piensoKg, BigDecimal carneKg,
                              String observaciones) { }
