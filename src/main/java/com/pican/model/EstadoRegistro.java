package com.pican.model;

public enum EstadoRegistro {
    PENDIENTE_ENVIO,
    EXPORTADO,
    PENDIENTE_REVISION,
    ACEPTADO,
    RECHAZADO;

    public String descripcion() {
        return switch (this) {
            case PENDIENTE_ENVIO -> "Pendiente de envío";
            case EXPORTADO -> "Exportado";
            case PENDIENTE_REVISION -> "Pendiente de revisión";
            case ACEPTADO -> "Aceptado";
            case RECHAZADO -> "Rechazado";
        };
    }
}
