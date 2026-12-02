package com.pican.util;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.JsonParser;
import com.pican.dto.*;
import com.pican.service.InstalacionService;
import java.io.IOException;
import java.nio.file.*;
import java.util.HashSet;
import java.util.Set;

/** El contrato JSON se valida antes de realizar cambios en PostgreSQL. */
public final class ArchivosJson {
    private static final long MAX_BYTES = 25L * 1024 * 1024;
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS);
    private ArchivosJson() { }

    public static ArchivoIntercambio leer(Path ruta, String tipo) throws IOException {
        if (Files.size(ruta) > MAX_BYTES) throw new IllegalArgumentException("El archivo supera los 25 MB.");
        try {
            ArchivoIntercambio archivo = JSON.readValue(ruta.toFile(), ArchivoIntercambio.class);
            validar(archivo, tipo);
            return archivo;
        } catch (com.fasterxml.jackson.core.JsonProcessingException error) {
            throw new IllegalArgumentException("El archivo JSON está dañado o tiene un formato incorrecto.", error);
        }
    }

    public static void validar(ArchivoIntercambio archivo, String tipo) {
        if (archivo == null || archivo.formato() != 1 || archivo.idArchivo() == null
                || !tipo.equals(archivo.tipo()) || archivo.ueb() == null
                || archivo.registros() == null || archivo.decisiones() == null)
            throw new IllegalArgumentException("El archivo no corresponde al tipo o versión esperados.");
        InstalacionService.validarUeb(archivo.ueb());
        Set<String> identidades = new HashSet<>();
        if (tipo.equals("DATOS")) {
            if (!archivo.decisiones().isEmpty() || archivo.registros().isEmpty())
                throw new IllegalArgumentException("El envío no contiene registros válidos para transportar.");
            for (RegistroIntercambio r : archivo.registros()) {
                if (r == null || r.id() == null || r.version() < 1 || !identidades.add(r.id().toString()))
                    throw new IllegalArgumentException("Identificador o versión inválidos, o registro repetido en el archivo.");
            }
        } else {
            if (!archivo.registros().isEmpty() || archivo.decisiones().isEmpty())
                throw new IllegalArgumentException("El archivo no contiene respuestas.");
            for (DecisionIntercambio d : archivo.decisiones()) {
                if (d == null || d.id() == null || d.version() < 1
                        || !identidades.add(d.id() + "/" + d.version())
                        || !("ACEPTADO".equals(d.estado()) || "RECHAZADO".equals(d.estado()))
                        || ("RECHAZADO".equals(d.estado()) && (d.motivo() == null || d.motivo().isBlank())))
                    throw new IllegalArgumentException("El archivo contiene una decisión inválida o repetida.");
            }
        }
    }

    public static String texto(Object valor) throws IOException { return JSON.writeValueAsString(valor); }

    public static Path preparar(Path destino, ArchivoIntercambio archivo) throws IOException {
        Path carpeta = destino.toAbsolutePath().getParent();
        Path temporal = Files.createTempFile(carpeta, ".pican-", ".tmp");
        try {
            JSON.writerWithDefaultPrettyPrinter().writeValue(temporal.toFile(), archivo);
            if (Files.size(temporal) > MAX_BYTES) throw new IllegalArgumentException("El envío supera los 25 MB.");
            return temporal;
        } catch (IOException | RuntimeException error) {
            Files.deleteIfExists(temporal);
            throw error;
        }
    }

    public static void publicar(Path temporal, Path destino) throws IOException {
        try { Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException error) { Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING); }
    }
}
