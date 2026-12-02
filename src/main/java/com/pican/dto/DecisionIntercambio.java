package com.pican.dto;

import java.util.UUID;

/** Resultado definitivo de la revisión de una versión concreta. */
public record DecisionIntercambio(UUID id, int version, String estado, String motivo) { }
