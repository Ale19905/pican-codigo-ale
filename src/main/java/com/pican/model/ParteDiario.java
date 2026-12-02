package com.pican.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Identidad del parte y una versión concreta de sus datos. */
public record ParteDiario(UUID id, LocalDate fecha, int version, DatosProduccion datos,
                          EstadoRegistro estado, String usuarioOrigen,
                          OffsetDateTime fechaHoraOrigen, String motivoRechazo) {
    public boolean editable() {
        return estado == EstadoRegistro.PENDIENTE_ENVIO || estado == EstadoRegistro.RECHAZADO;
    }
}
