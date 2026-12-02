package com.pican.dto;

/** Resultado de la comprobación inicial que se muestra en la ventana. */
public record DiagnosticoBaseDatos(
        String baseDatos,
        String versionPostgresql,
        int tablasEncontradas,
        int tablasEsperadas,
        boolean catalogosPreparados,
        String modalidad,
        long referenciasHistoricas) {

    public boolean esquemaCompleto() {
        return tablasEncontradas == tablasEsperadas;
    }

    public boolean basePreparada() {
        return esquemaCompleto() && catalogosPreparados;
    }
}
