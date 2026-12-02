package com.pican.model;

import java.time.OffsetDateTime;

public record EventoAuditoria(long id, OffsetDateTime fecha, String usuario, String accion,
                              String entidad, String referencia, String resultado, String motivo, String detalle) { }
