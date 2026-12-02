package com.pican.model;

/** Combinación permitida por el catálogo de productos y destinos. */
public record DestinoProducto(String codigoProducto, String producto, String unidad,
                              String codigoDestino, String destino) { }
