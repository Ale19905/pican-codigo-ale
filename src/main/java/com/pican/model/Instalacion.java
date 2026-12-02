package com.pican.model;

import java.util.UUID;

public record Instalacion(UUID id, Modalidad modalidad, String codigoUeb, String nombreUeb) {
    public String descripcion() {
        return modalidad == Modalidad.CENTRAL ? "Dirección Central" : "UEB " + nombreUeb;
    }
}
