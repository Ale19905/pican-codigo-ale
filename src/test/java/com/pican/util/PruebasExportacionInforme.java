package com.pican.util;

import com.pican.model.Informe;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.List;

/** Prueba real de formatos; requiere las dependencias del pom, no PostgreSQL. */
public final class PruebasExportacionInforme {
    public static void main(String[] args) throws Exception {
        Path carpeta=Files.createTempDirectory("pican-prueba-informe");
        Path pdf=carpeta.resolve("informe.pdf"),xlsx=carpeta.resolve("informe.xlsx");
        try {
            Informe informe=new Informe("Eficiencia productiva","UEB de prueba | 2026-11-01 a 2026-11-02","Resultado parcial.",List.of("Indicador","Unidad","Resultado"),
                List.of(Informe.fila("Producción de huevos","U",new BigDecimal("100")),Informe.fila("Carne","kg",null)),"",List.of());
            ExportadorInforme.exportar(informe,pdf,true); ExportadorInforme.exportar(informe,xlsx,false);
            try(PDDocument doc=PDDocument.load(pdf.toFile())) {
                String texto=new PDFTextStripper().getText(doc);
                if(!texto.contains("Producción de huevos")||!texto.contains("Sin información")||!texto.contains("Resultado parcial"))throw new AssertionError("Contenido PDF incorrecto.");
            }
            try(var entrada=Files.newInputStream(xlsx);var libro=new XSSFWorkbook(entrada)) {
                var hoja=libro.getSheetAt(0);
                if(hoja.getRow(6).getCell(2).getNumericCellValue()!=100||!hoja.getRow(7).getCell(2).getStringCellValue().equals("Sin información"))throw new AssertionError("Contenido Excel incorrecto.");
            }
            System.out.println("PDF y Excel verificados correctamente.");
        } finally { Files.deleteIfExists(pdf);Files.deleteIfExists(xlsx);Files.deleteIfExists(carpeta); }
    }
}
