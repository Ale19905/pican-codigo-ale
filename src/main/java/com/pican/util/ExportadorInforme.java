package com.pican.util;

import com.pican.model.Informe;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Exporta la misma consulta que se está mostrando, incluidos filtros y cobertura. */
public final class ExportadorInforme {
    private ExportadorInforme() { }
    private static String emision() { return LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")); }
    public static void exportar(Informe informe, Path destino, boolean pdf) throws IOException {
        Path temporal = Files.createTempFile(destino.toAbsolutePath().getParent(), "pican-informe-", ".tmp");
        try {
            if (pdf) pdf(informe,temporal); else excel(informe,temporal);
            Files.move(temporal,destino,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporal); }
    }
    private static void excel(Informe informe, Path destino) throws IOException {
        try (Workbook libro = new XSSFWorkbook(); OutputStream salida = Files.newOutputStream(destino)) {
            Sheet hoja = libro.createSheet("Informe PICAN");
            CellStyle cabecera = libro.createCellStyle(); Font fuente = libro.createFont(); fuente.setBold(true); fuente.setColor(IndexedColors.WHITE.getIndex());
            cabecera.setFont(fuente); cabecera.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex()); cabecera.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            hoja.createRow(0).createCell(0).setCellValue("PICAN - " + informe.titulo());
            hoja.createRow(1).createCell(0).setCellValue(informe.filtros());
            hoja.createRow(2).createCell(0).setCellValue("Emisión: " + emision());
            hoja.createRow(3).createCell(0).setCellValue(informe.nota());
            Row titulos = hoja.createRow(5);
            for(int i=0;i<informe.columnas().size();i++) { Cell celda=titulos.createCell(i); celda.setCellValue(informe.columnas().get(i)); celda.setCellStyle(cabecera); }
            int fila=6;
            for(var datos:informe.filas()) {
                Row r=hoja.createRow(fila++);
                for(int i=0;i<datos.size();i++) {
                    Cell celda=r.createCell(i); Object valor=datos.get(i);
                    // Excel conserva como máximo 15 dígitos significativos: valores mayores se exportan como texto exacto.
                    if(valor instanceof Number n && new java.math.BigDecimal(n.toString()).stripTrailingZeros().precision()<=15) celda.setCellValue(n.doubleValue());
                    else celda.setCellValue(Informe.texto(valor));
                }
            }
            for(int i=0;i<informe.columnas().size();i++) {
                final int col=i;
                int ancho=informe.filas().stream().mapToInt(r->Informe.texto(r.get(col)).length()).max().orElse(0);
                hoja.setColumnWidth(i,Math.min(55,Math.max(12,Math.max(ancho,informe.columnas().get(i).length())+3))*256);
            }
            hoja.createFreezePane(0,6); libro.write(salida);
        }
    }
    private static void pdf(Informe informe, Path destino) throws IOException {
        try(PDDocument doc=new PDDocument()) {
            // Tabla en A4 horizontal, con cabeceras repetidas y saltos de página.
            try(Paginas paginas=new Paginas(doc,informe)) {
                paginas.nueva();
                if(informe.filas().isEmpty()) paginas.linea("Sin información",false);
                for(var fila:informe.filas()) paginas.fila(fila,false);
            }
            doc.save(destino.toFile());
        }
    }
    private static String compatible(String texto) {
        StringBuilder resultado=new StringBuilder();
        texto.codePoints().forEach(cp -> {
            String s=new String(Character.toChars(cp));
            try { PDType1Font.HELVETICA.encode(s); resultado.append(s); }
            catch(IllegalArgumentException | IOException error) { resultado.append(cp=='\n'||cp=='\r'?' ':'?'); }
        });
        return resultado.toString();
    }
    private static List<String> envolver(String texto,float ancho) throws IOException {
        List<String> lineas=new ArrayList<>(); StringBuilder linea=new StringBuilder();
        // Se corta también una palabra demasiado larga para evitar desbordar el margen.
        for(char c:compatible(texto).toCharArray()) {
            if(PDType1Font.HELVETICA.getStringWidth(linea.toString()+c)/1000*11>ancho && !linea.isEmpty()) { lineas.add(linea.toString()); linea.setLength(0); }
            linea.append(c);
        }
        if(!linea.isEmpty()) lineas.add(linea.toString()); return lineas;
    }
    private static final class Paginas implements AutoCloseable {
        private final PDDocument doc; private final Informe informe; private final String fecha=emision();
        private final float[] anchos;
        private PDPageContentStream contenido; private float y; private int pagina;
        Paginas(PDDocument doc,Informe informe) {
            this.doc=doc;this.informe=informe;
            anchos=new float[informe.columnas().size()];float suma=0;
            for(int i=0;i<anchos.length;i++) {
                final int col=i;
                int max=informe.filas().stream().mapToInt(r->Informe.texto(r.get(col)).length()).max().orElse(0);
                anchos[i]=Math.max(12,Math.min(48,Math.max(max,informe.columnas().get(i).length())+2));suma+=anchos[i];
            }
            for(int i=0;i<anchos.length;i++) anchos[i]=anchos[i]/suma*754;
        }
        void nueva() throws IOException {
            close(); PDPage hoja=new PDPage(new PDRectangle(PDRectangle.A4.getHeight(),PDRectangle.A4.getWidth()));doc.addPage(hoja);
            contenido=new PDPageContentStream(doc,hoja);y=552;
            linea("PICAN - "+informe.titulo(),true);linea("Emisión: "+fecha+" | Página "+(++pagina),false);
            for(String l:envolver(informe.filtros(),754)) linea(l,false);
            for(String l:envolver(informe.nota(),754)) linea(l,false);
            y-=10;fila(new ArrayList<Object>(informe.columnas()),true);
        }
        void fila(List<Object> valores,boolean cabecera) throws IOException {
            List<List<String>> celdas=new ArrayList<>();int max=1;
            for(int i=0;i<valores.size();i++) {
                List<String> l=envolver(Informe.texto(valores.get(i)),anchos[i]-10);celdas.add(l);max=Math.max(max,l.size());
            }
            float alto=12*max+10;
            if(!cabecera && y-alto<42) nueva();
            float x=44;
            if(cabecera) contenido.setNonStrokingColor(99,63,44); else contenido.setNonStrokingColor(245,241,236);
            contenido.addRect(x,y-alto,754,alto-1);contenido.fill();
            for(int i=0;i<celdas.size();i++) {
                float posicion=y-13;
                for(String l:celdas.get(i)) { texto(l,x+5,posicion,cabecera, cabecera);posicion-=12; }
                x+=anchos[i];
            }
            y-=alto;
        }
        void linea(String texto,boolean negrita) throws IOException { texto(texto,44,y,negrita,false);y-=15; }
        void texto(String texto,float x,float posicion,boolean negrita,boolean blanco) throws IOException {
            if(blanco) contenido.setNonStrokingColor(255,255,255);else contenido.setNonStrokingColor(48,40,34);
            contenido.beginText();contenido.setFont(negrita?PDType1Font.HELVETICA_BOLD:PDType1Font.HELVETICA,10);
            contenido.newLineAtOffset(x,posicion);contenido.showText(compatible(texto));contenido.endText();
        }
        @Override public void close() throws IOException {if(contenido!=null){contenido.close();contenido=null;}}
    }
}
