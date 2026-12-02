package com.pican.service;

import com.pican.dto.*;
import com.pican.model.*;
import com.pican.util.ArchivosJson;
import java.math.BigDecimal;
import java.util.*;

/** Reglas de datos y de protocolo; no requieren una base de datos. */
public final class PruebasIntercambio {
    private static final Ueb UEB = new Ueb("TEST", "Unidad", "PINAR", true, true, 2, 1, 50, 0, 0, 0);
    private static final List<DestinoProducto> CATALOGO = List.of(new DestinoProducto("HUEVOS", "Huevos", "U", "TURISMO", "Turismo"));
    private static final UUID ID = UUID.randomUUID();
    private static int pruebas;
    private static RegistroIntercambio parte(int version, long huevos, String fecha) {
        return new RegistroIntercambio(ID,version,"PRODUCCION",fecha,null,null,51L,1L,huevos,20L,
                BigDecimal.ONE,BigDecimal.ONE,null,null,"jefe","2026-11-29T10:00:00Z");
    }
    private static RegistroIntercambio distribucion(String cantidad) {
        return new RegistroIntercambio(ID,1,"DISTRIBUCION","2030-01-01","HUEVOS","TURISMO",null,null,null,null,null,null,
                new BigDecimal(cantidad),null,"jefe","2026-11-29T10:00:00Z");
    }
    private static ArchivoIntercambio envio(int formato, List<RegistroIntercambio> registros) {
        return new ArchivoIntercambio(formato,UUID.randomUUID(),"DATOS",UEB,registros,List.of());
    }
    private static ArchivoIntercambio respuesta(DecisionIntercambio... decisiones) {
        return new ArchivoIntercambio(1,UUID.randomUUID(),"RESPUESTA",UEB,List.of(),List.of(decisiones));
    }
    private static void validar(RegistroIntercambio r) { IntercambioService.validarRegistro(UEB,r,CATALOGO); }
    private static void acepta(Runnable r) { r.run(); pruebas++; }
    private static void rechaza(Runnable r) { try { r.run(); throw new AssertionError("Debía rechazar"); } catch(IllegalArgumentException correcto) { pruebas++; } }
    public static void main(String[] args) {
        RegistroIntercambio p=parte(1,10,"2030-01-01");
        acepta(() -> validar(p)); // fecha futura, sobreocupación y rotos > producidos permitidos
        rechaza(() -> validar(parte(1,-1,"2030-01-01")));
        rechaza(() -> validar(parte(1,10,"fecha")));
        acepta(() -> validar(distribucion("3")));
        rechaza(() -> validar(distribucion("-1")));
        rechaza(() -> validar(distribucion("2.5")));
        acepta(() -> ArchivosJson.validar(envio(1,List.of(p)),"DATOS"));
        rechaza(() -> ArchivosJson.validar(envio(2,List.of(p)),"DATOS"));
        rechaza(() -> ArchivosJson.validar(envio(1,List.of()),"DATOS"));
        rechaza(() -> ArchivosJson.validar(envio(1,List.of(p,p)),"DATOS"));
        rechaza(() -> ArchivosJson.validar(envio(1,List.of(parte(0,10,"2030-01-01"))),"DATOS"));
        rechaza(() -> ArchivosJson.validar(envio(1,List.of(p)),"RESPUESTA"));
        acepta(() -> ArchivosJson.validar(respuesta(new DecisionIntercambio(ID,1,"ACEPTADO",null)),"RESPUESTA"));
        acepta(() -> ArchivosJson.validar(respuesta(new DecisionIntercambio(ID,1,"RECHAZADO","Revisar")),"RESPUESTA"));
        rechaza(() -> ArchivosJson.validar(respuesta(new DecisionIntercambio(ID,1,"RECHAZADO"," ")),"RESPUESTA"));
        rechaza(() -> ArchivosJson.validar(respuesta(new DecisionIntercambio(ID,1,"EXPORTADO",null)),"RESPUESTA"));
        acepta(() -> {if(!IntercambioService.mismaIdentidad(p,parte(2,90,"2030-01-01"))) throw new AssertionError();});
        acepta(() -> {if(IntercambioService.mismaIdentidad(p,parte(2,90,"2030-01-02"))) throw new AssertionError();});
        System.out.println("Correcto: "+pruebas+" comprobaciones de intercambio superadas.");
    }
}
