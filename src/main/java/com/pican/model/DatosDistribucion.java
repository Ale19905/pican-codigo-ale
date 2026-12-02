package com.pican.model;

import java.math.BigDecimal;

/** Cantidad distribuida durante el día, en unidades o kilogramos. */
public record DatosDistribucion(BigDecimal cantidad, String observaciones) { }
