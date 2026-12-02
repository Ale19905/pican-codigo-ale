package com.pican.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Identidad de la distribución y una versión concreta de sus datos. */
public record RegistroDistribucion(UUID id, LocalDate fecha, DestinoProducto destino,
                                  int version, DatosDistribucion datos, EstadoRegistro estado,
                                  String usuarioOrigen, OffsetDateTime fechaHoraOrigen, String motivoRechazo) {
    public boolean editable() {
        return estado == EstadoRegistro.PENDIENTE_ENVIO || estado == EstadoRegistro.RECHAZADO;
    }
}
