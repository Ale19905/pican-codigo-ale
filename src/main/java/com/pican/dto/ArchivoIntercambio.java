package com.pican.dto;

import com.pican.model.Ueb;
import java.util.List;
import java.util.UUID;

public record ArchivoIntercambio(int formato, UUID idArchivo, String tipo, Ueb ueb,
        List<RegistroIntercambio> registros, List<DecisionIntercambio> decisiones) { }
