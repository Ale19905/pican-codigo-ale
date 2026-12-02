package com.pican.controller;

import com.pican.model.*;
import com.pican.model.Informe.*;
import com.pican.security.Sesion;
import com.pican.service.InformeService;
import com.pican.util.Dialogos;
import com.pican.util.ExportadorInforme;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import java.io.File;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;

/** Consulta y exportación de informes. El gráfico nunca mezcla unidades distintas. */
final class InformesController {
    private final Sesion sesion;
    private final InformeService servicio;
    private final Consumer<Boolean> bloquear;
    private final VBox vista=new VBox(10), resultados=new VBox(10);
    private final ComboBox<Tipo> tipo=new ComboBox<>();
    private final ComboBox<String> unidad=new ComboBox<>();
    private final DatePicker desde=new DatePicker(LocalDate.now().withDayOfMonth(1)), hasta=new DatePicker(LocalDate.now());
    private final Button pdf=new Button("Exportar PDF"), excel=new Button("Exportar Excel");
    private final Map<String,String> codigos=new LinkedHashMap<>();
    private Informe actual;
    private boolean panelInicio;
    InformesController(Sesion sesion,Consumer<Boolean> bloquear) {
        this.sesion=sesion;this.bloquear=bloquear;this.servicio=new InformeService(sesion);
        vista.setPadding(new Insets(12));vista.getStyleClass().add("panel");
        VBox.setVgrow(resultados,Priority.ALWAYS);
    }
    VBox vista(boolean inicio) {
        panelInicio=inicio;
        if(inicio) {
            Label ayuda=new Label(sesion.rol()==Rol.ADMINISTRADOR?"Resumen de cuentas de la instalación":"Resumen de la instalación · mes actual hasta hoy");ayuda.setWrapText(true);vista.getChildren().addAll(ayuda,resultados);
            return vista;
        }
        tipo.getItems().setAll(Tipo.values());
        if(sesion.instalacion().modalidad()!=Modalidad.CENTRAL) tipo.getItems().remove(Tipo.METAS);
        tipo.setValue(Tipo.EFICIENCIA);tipo.setOnAction(e->ajustar());
        desde.setEditable(false);hasta.setEditable(false);
        unidad.setMaxWidth(240);unidad.setPrefWidth(200);unidad.setOnAction(e->invalidar());
        desde.setOnAction(e->invalidar());hasta.setOnAction(e->invalidar());
        Button consultar=new Button("Consultar");consultar.setOnAction(e->consultar());
        Button anual=new Button("Desde 1 de enero");anual.getStyleClass().add("boton-secundario");anual.setOnAction(e->{if(hasta.getValue()!=null)desde.setValue(hasta.getValue().withDayOfYear(1));invalidar();});
        FlowPane filtros=new FlowPane(10,8);filtros.getChildren().addAll(campo("Informe",tipo),campo("UEB",unidad),campo("Desde",desde),campo("Hasta",hasta));
        FlowPane acciones=new FlowPane(8,8);acciones.getChildren().addAll(consultar,anual,pdf,excel);
        pdf.setOnAction(e->exportar(true));excel.setOnAction(e->exportar(false));
        pdf.setDisable(true);excel.setDisable(true);
        vista.getChildren().addAll(filtros,acciones,resultados);ajustar();return vista;
    }
    private VBox campo(String nombre,Control c) {return new VBox(4,new Label(nombre),c);}
    void cargar(boolean inicio) {
        if(inicio) {ejecutar(servicio::inicio,this::mostrar);return;}
        ejecutar(servicio::unidades,us->{
            codigos.clear();unidad.getItems().clear();
            String todas=sesion.instalacion().modalidad()==Modalidad.CENTRAL?"Todas las UEB":"Mi UEB";
            codigos.put(todas,null);unidad.getItems().add(todas);
            if(sesion.instalacion().modalidad()==Modalidad.CENTRAL) for(Ueb u:us){String nombre=u.codigo()+" - "+u.nombre();codigos.put(nombre,u.codigo());unidad.getItems().add(nombre);}
            unidad.setValue(todas);ajustar();consultar();
        });
    }
    private void ajustar() {
        Tipo t=tipo.getValue();boolean infra=t==Tipo.INFRAESTRUCTURA,metas=t==Tipo.METAS;
        desde.setDisable(infra||metas);hasta.setDisable(infra);unidad.setDisable(metas||sesion.instalacion().modalidad()!=Modalidad.CENTRAL);
        if(metas&& !unidad.getItems().isEmpty())unidad.getSelectionModel().selectFirst();invalidar();
    }
    private void invalidar() {actual=null;pdf.setDisable(true);excel.setDisable(true);resultados.getChildren().setAll(new Label("Pulse Consultar para actualizar los resultados."));}
    private void consultar() {
        Tipo t=tipo.getValue();if(t==null)return;
        LocalDate fin=hasta.getValue(),inicio=t==Tipo.METAS&&fin!=null?fin.withDayOfYear(1):desde.getValue();
        if(t==Tipo.METAS&&inicio!=null)desde.setValue(inicio);
        Filtro f=new Filtro(t,inicio,fin,codigos.get(unidad.getValue()));
        invalidar();ejecutar(()->servicio.consultar(f),r->{mostrar(r);actual=r;pdf.setDisable(false);excel.setDisable(false);});
    }
    private void mostrar(Informe informe) {
        resultados.getChildren().clear();Label filtros=new Label(informe.filtros());filtros.getStyleClass().add("etiqueta");filtros.setWrapText(true);
        Label nota=new Label(informe.nota());nota.setWrapText(true);nota.getStyleClass().add("secundario");
        TableView<List<Object>> tabla=new TableView<>();tabla.setPlaceholder(new Label("Sin información"));
        for(int i=0;i<informe.columnas().size();i++) {
            final int col=i;TableColumn<List<Object>,Object> columna=new TableColumn<>(informe.columnas().get(i));
            columna.setCellValueFactory(r->new ReadOnlyObjectWrapper<>(r.getValue().get(col)));
            columna.setCellFactory(x->new TableCell<>(){ @Override protected void updateItem(Object item,boolean vacia){super.updateItem(item,vacia);setText(vacia?null:Informe.texto(item));}});
            columna.setComparator((a,b)->{if(a==b)return 0;if(a==null)return -1;if(b==null)return 1;if(a instanceof Number na&&b instanceof Number nb)return new java.math.BigDecimal(na.toString()).compareTo(new java.math.BigDecimal(nb.toString()));return a.toString().compareTo(b.toString());});
            columna.setPrefWidth(Math.max(100,informe.columnas().get(i).length()*9));tabla.getColumns().add(columna);
        }
        tabla.getItems().setAll(informe.filas());tabla.setPrefHeight(Math.min(500,Math.max(180,48+informe.filas().size()*30L)));
        VBox interior=new VBox(10,filtros,nota);
        if(panelInicio) {
            FlowPane tarjetas=new FlowPane(10,10);
            for(var fila:informe.filas()) {
                String nombre=Informe.texto(fila.get(0));
                if(fila.size()==2 || (fila.size()==3 && List.of("Huevos producidos","Carne producida","Mortalidad acumulada","Aprovechamiento").contains(nombre) && !List.of("MM/U","t").contains(Informe.texto(fila.get(1))))) {
                    Label etiqueta=new Label(nombre);etiqueta.setWrapText(true);
                    Label valor=new Label(Informe.texto(fila.getLast())+(fila.size()==3&&fila.getLast()!=null?" "+fila.get(1):""));valor.setWrapText(true);valor.getStyleClass().add("estado");
                    VBox tarjeta=new VBox(5,etiqueta,valor);tarjeta.getStyleClass().add("panel");tarjeta.setPadding(new Insets(12));tarjeta.setPrefWidth(210);tarjetas.getChildren().add(tarjeta);
                }
            }
            interior.getChildren().add(tarjetas);
        }
        interior.getChildren().add(tabla);
        if(informe.titulo().equals(Tipo.CONTROL.toString()) && !informe.barras().isEmpty()) {
            interior.getChildren().add(graficoCircular(informe));
        } else if(!informe.barras().isEmpty()) {
            CategoryAxis x=new CategoryAxis();NumberAxis y=new NumberAxis();y.setLabel(informe.unidadGrafico());
            BarChart<String,Number> grafico=new BarChart<>(x,y);grafico.setLegendVisible(false);grafico.setAnimated(false);
            XYChart.Series<String,Number> serie=new XYChart.Series<>();
            for(Barra b:informe.barras())serie.getData().add(new XYChart.Data<>(b.nombre(),b.valor()));
            grafico.getData().add(serie);grafico.setPrefHeight(260);grafico.setMinHeight(240);grafico.getStyleClass().add("grafico-informe");interior.getChildren().add(grafico);
        }
        ScrollPane scroll=new ScrollPane(interior);scroll.setFitToWidth(true);scroll.getStyleClass().add("contenido-scroll");VBox.setVgrow(scroll,Priority.ALWAYS);resultados.getChildren().add(scroll);
    }
    private VBox graficoCircular(Informe informe) {
        PieChart grafico=new PieChart();grafico.setTitle("Estado de los partes esperados");
        grafico.setAnimated(false);grafico.setLegendVisible(false);grafico.setLabelsVisible(false);
        grafico.setPrefHeight(300);grafico.setMinHeight(260);
        FlowPane leyenda=new FlowPane(14,8);
        double total=informe.barras().stream().mapToDouble(b->b.valor().doubleValue()).sum();
        for(Barra b:informe.barras()) {
            if(b.valor().signum()<=0)continue;
            String color=switch(b.nombre()) {
                case "Aceptado" -> "#39764A";
                case "Rechazado" -> "#B42318";
                case "Pendiente de revisión" -> "#A87955";
                case "Pendiente de envío" -> "#D7AA50";
                case "Exportado" -> "#507DA8";
                default -> "#A0A0A0";
            };
            String texto=b.nombre()+": "+Informe.texto(b.valor())+" ("+String.format(java.util.Locale.forLanguageTag("es"),"%.1f",100*b.valor().doubleValue()/total)+" %)";
            PieChart.Data dato=new PieChart.Data(b.nombre(),b.valor().doubleValue());
            dato.nodeProperty().addListener((o,anterior,nodo)->{if(nodo!=null){nodo.setStyle("-fx-pie-color: "+color+";");Tooltip.install(nodo,new Tooltip(texto));}});
            grafico.getData().add(dato);
            if(dato.getNode()!=null){dato.getNode().setStyle("-fx-pie-color: "+color+";");Tooltip.install(dato.getNode(),new Tooltip(texto));}
            Region muestra=new Region();muestra.setMinSize(13,13);muestra.setMaxSize(13,13);muestra.setStyle("-fx-background-color: "+color+"; -fx-background-radius: 3;");
            HBox item=new HBox(6,muestra,new Label(texto));item.setAlignment(javafx.geometry.Pos.CENTER_LEFT);leyenda.getChildren().add(item);
        }
        Label esperado=new Label("Total de partes esperados: "+String.format(java.util.Locale.forLanguageTag("es"),"%.0f",total));esperado.getStyleClass().add("etiqueta");
        return new VBox(8,esperado,grafico,leyenda);
    }
    private void exportar(boolean comoPdf) {
        if(actual==null)return;Informe informe=actual;String extension=comoPdf?"pdf":"xlsx";
        FileChooser selector=new FileChooser();selector.setTitle("Guardar informe");selector.getExtensionFilters().add(new FileChooser.ExtensionFilter(comoPdf?"PDF":"Excel (*.xlsx)","*."+extension));selector.setInitialFileName("PICAN-informe."+extension);
        File archivo=selector.showSaveDialog(vista.getScene().getWindow());if(archivo==null)return;
        java.nio.file.Path ruta=archivo.toPath();
        if(!archivo.getName().toLowerCase(Locale.ROOT).endsWith("."+extension)){
            ruta=java.nio.file.Path.of(archivo.getPath()+"."+extension);
            if(java.nio.file.Files.exists(ruta)&&!Dialogos.confirmar(vista.getScene().getWindow(),"Reemplazar archivo","El archivo ya existe. ¿Desea reemplazarlo?"))return;
        }
        final var destino=ruta;
        ejecutar(()->{ExportadorInforme.exportar(informe,destino,comoPdf);try{servicio.registrarExportacion(informe,extension);}catch(Exception e){return false;}return true;},ok->{
            Label mensaje=new Label(ok?"Informe guardado correctamente.":"Informe guardado, pero no se pudo registrar la exportación en auditoría.");mensaje.setWrapText(true);mensaje.getStyleClass().add(ok?"correcto":"aviso");resultados.getChildren().add(mensaje);
        });
    }
    private <T> void ejecutar(java.util.concurrent.Callable<T> tarea,Consumer<T> exito) {
        bloquear.accept(true);Tareas.ejecutar(tarea,r->{bloquear.accept(false);exito.accept(r);},e->{bloquear.accept(false);Dialogos.mostrarError(vista.getScene().getWindow(),Tareas.mensaje(e));});
    }
}
