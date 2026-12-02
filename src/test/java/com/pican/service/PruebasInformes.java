package com.pican.service;
import com.pican.model.*;
import com.pican.model.Informe.Dato;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static com.pican.service.CalculosInforme.*;

public final class PruebasInformes {
    private static int pruebas;
    private static BigDecimal n(long x){return BigDecimal.valueOf(x);}
    private static Dato parte(String u,int dia,long vivas,long huevos,EstadoRegistro estado){
        return new Dato(u,LocalDate.of(2026,11,dia),"PRODUCCION",null,null,estado,n(vivas),n(1),n(huevos),n(0),n(10),null,null);
    }
    private static void igual(BigDecimal real, String esperado){
        if(esperado==null?real!=null:real==null||real.compareTo(new BigDecimal(esperado))!=0)throw new AssertionError(real+" != "+esperado);pruebas++;
    }
    private static void comprobar(boolean b){if(!b)throw new AssertionError();pruebas++;}
    private static void rechazar(Runnable r){try{r.run();throw new AssertionError("Debía rechazar");}catch(IllegalArgumentException e){pruebas++;}}
    public static void main(String[] args){
        var datos=List.of(parte("A",1,100,80,EstadoRegistro.ACEPTADO),parte("A",2,80,60,EstadoRegistro.ACEPTADO),parte("B",1,50,40,EstadoRegistro.ACEPTADO),parte("B",2,70,50,EstadoRegistro.RECHAZADO));
        var aceptados=operativos(datos,true);
        var unidades=List.of(new Ueb("A","A","X",true,false,1,1,100,0,0,0),new Ueb("B","B","X",true,false,1,1,50,0,0,0));
        comprobar(aceptados.size()==3);comprobar(operativos(datos,false).size()==4);
        igual(suma(aceptados,Dato::huevos),"180");igual(suma(aceptados,Dato::muertas),"3");igual(suma(aceptados,Dato::rotos),"0");
        igual(promedioGallinas(aceptados),"140");igual(promedioGallinas(datos),"150");
        igual(aprovechamiento(aceptados,unidades),"92");igual(dividir(n(180),n(140)),"1.285714");
        igual(dividir(suma(aceptados,Dato::pienso),n(180).movePointLeft(1)),"1.666667");
        igual(porcentaje(n(120),n(100)),"120");igual(porcentaje(n(0),n(10)),"0");igual(porcentaje(n(1),n(0)),null);
        igual(suma(List.of(),Dato::huevos),null);igual(suma(aceptados,Dato::carne),null);igual(promedioGallinas(List.of()),null);igual(aprovechamiento(List.of(),unidades),null);
        igual(dividir(null,n(1)),null);igual(dividir(n(1),null),null);igual(dividir(n(1),n(0)),null);
        comprobar(Informe.texto(null).equals("Sin información"));comprobar(Informe.texto(new BigDecimal("1000.000")).equals("1000"));
        InformeService.validarPeriodo(LocalDate.of(2026,1,1),LocalDate.of(2026,12,31));pruebas++;
        rechazar(()->InformeService.validarPeriodo(null,LocalDate.now()));rechazar(()->InformeService.validarPeriodo(LocalDate.now(),LocalDate.now().minusDays(1)));rechazar(()->InformeService.validarPeriodo(LocalDate.of(2000,1,1),LocalDate.now()));
        var filtro=new Informe.Filtro(Informe.Tipo.EFICIENCIA,LocalDate.of(2026,11,1),LocalDate.of(2026,11,2),null);
        comprobar(InformeService.cobertura(unidades,aceptados,filtro).contains("3 de 4 esperados"));
        comprobar(InformeService.cobertura(unidades,aceptados,filtro).contains("Resultado parcial"));
        comprobar(InformeService.cobertura(unidades,datos,filtro).contains("Cobertura completa"));
        comprobar(InformeService.cobertura(List.of(),List.of(),filtro).contains("Sin información"));
        System.out.println("Pruebas de informes: "+pruebas+" superadas.");
    }
}
