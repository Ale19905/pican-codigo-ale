package com.pican.service;

import com.pican.dto.*;
import com.pican.model.Ueb;
import com.pican.util.ArchivosJson;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.List;
import java.util.UUID;

/** Prueba de escritura y lectura con la biblioteca Jackson real, sin PostgreSQL. */
public final class PruebasJson {
    public static void main(String[] args) throws Exception {
        Path carpeta = Files.createTempDirectory("pican-json-");
        Path datos = carpeta.resolve("datos.json");
        Path respuesta = carpeta.resolve("respuesta.json");
        try {
            Ueb ueb = new Ueb("TEST", "Unidad", "PINAR", true, true, 2, 1, 50, 0, 0, 0);
            RegistroIntercambio registro = new RegistroIntercambio(UUID.randomUUID(), 1, "DISTRIBUCION",
                    "2030-01-01", "CARNE", "MERCADO_MLC", null, null, null, null, null, null,
                    new BigDecimal("1.125"), "Información de prueba", "jefe", "2026-11-29T10:00:00Z");
            ArchivoIntercambio envio = new ArchivoIntercambio(1, UUID.randomUUID(), "DATOS", ueb,
                    List.of(registro), List.of());
            ArchivosJson.publicar(ArchivosJson.preparar(datos, envio), datos);
            if (!envio.equals(ArchivosJson.leer(datos, "DATOS"))) throw new AssertionError("El envío cambió al leerlo.");
            ArchivoIntercambio decisiones = new ArchivoIntercambio(1, UUID.randomUUID(), "RESPUESTA", ueb,
                    List.of(), List.of(new DecisionIntercambio(registro.id(), 1, "RECHAZADO", "Revisar cantidad")));
            ArchivosJson.publicar(ArchivosJson.preparar(respuesta, decisiones), respuesta);
            if (!decisiones.equals(ArchivosJson.leer(respuesta, "RESPUESTA"))) throw new AssertionError("La respuesta cambió al leerla.");
            Files.writeString(datos, "{incompleto");
            try {
                ArchivosJson.leer(datos, "DATOS");
                throw new AssertionError("Se esperaba un error de formato.");
            } catch (IllegalArgumentException correcto) { }
            System.out.println("Correcto: escritura y lectura de datos y respuestas; JSON dañado rechazado.");
        } finally {
            Files.deleteIfExists(datos);
            Files.deleteIfExists(respuesta);
            Files.deleteIfExists(carpeta);
        }
    }
}
