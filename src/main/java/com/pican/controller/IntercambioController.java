package com.pican.controller;

import com.pican.dao.IntercambioDAO.Revision;
import com.pican.dto.*;
import com.pican.model.*;
import com.pican.security.Sesion;
import com.pican.service.IntercambioService;
import com.pican.util.ArchivosJson;
import com.pican.util.Dialogos;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Pantallas pequeñas que comparten controles y mensajes del intercambio. */
final class IntercambioController {
    private final IntercambioService servicio;
    private final Sesion sesion;
    private final Consumer<Boolean> bloquear;
    private final VBox vista = new VBox(12);
    private final Label mensaje = new Label();
    private final TableView<Revision> tabla = new TableView<>();
    private final ComboBox<Ueb> unidades = new ComboBox<>();

    IntercambioController(Sesion sesion, Consumer<Boolean> bloquear) {
        this.sesion=sesion; this.servicio=new IntercambioService(sesion); this.bloquear=bloquear;
        vista.setPadding(new Insets(16)); vista.getStyleClass().add("panel");
        mensaje.setWrapText(true); mensaje.getStyleClass().add("secundario");
    }
    VBox vista(String opcion) {
        switch(opcion) {
            case "Exportar información" -> prepararExportacion();
            case "Importar respuesta" -> prepararRespuesta();
            case "Importar y revisar" -> prepararRevision();
            case "Exportar respuestas" -> prepararExportacionRespuestas();
            default -> throw new IllegalArgumentException("Opción no disponible.");
        }
        vista.getChildren().add(mensaje); return vista;
    }
    private Window ventana() { return vista.getScene().getWindow(); }
    private Button boton(String texto,Runnable accion) {
        Button b=new Button(texto); b.setOnAction(e -> accion.run()); return b;
    }
    private Label ayuda(String texto) { Label l=new Label(texto); l.setWrapText(true); return l; }
    private <T> TableColumn<T,String> columna(String titulo,java.util.function.Function<T,String> valor) {
        TableColumn<T,String> c=new TableColumn<>(titulo);
        c.setCellValueFactory(f -> new ReadOnlyStringWrapper(valor.apply(f.getValue()))); return c;
    }
    private void prepararTabla() {
        tabla.getColumns().setAll(List.of(columna("UEB",Revision::ueb),
                columna("Fecha",r -> r.registro().fecha()),columna("Tipo",r -> r.registro().tipo()),
                columna("Versión",r -> Integer.toString(r.registro().version())),
                columna("Estado",r -> EstadoRegistro.valueOf(r.estado()).descripcion()),
                columna("Datos",r -> r.registro().resumen())));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabla.setPlaceholder(new Label("No hay registros para mostrar."));
        tabla.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        VBox.setVgrow(tabla,Priority.ALWAYS);
    }
    private void prepararExportacion() {
        prepararTabla();
        vista.getChildren().addAll(ayuda("Se exportarán todos los registros nuevos, corregidos o todavía sin respuesta. Los aceptados no se incluyen."),
                new FlowPane(10,8,boton("Actualizar",this::recargarExportables),boton("Exportar JSON",this::exportarDatos)),tabla);
    }
    private void recargarExportables() { ejecutar(servicio::exportables, lista -> tabla.getItems().setAll(lista)); }
    private void exportarDatos() {
        Path ruta=guardarArchivo(sesion.instalacion().codigoUeb()+"_DATOS.json");
        if(ruta!=null) ejecutar(() -> servicio.exportarDatos(ruta), n -> {
            ejecutar(servicio::exportables, lista -> { tabla.getItems().setAll(lista); mensaje.setText(n+" registros exportados a " + ruta); });
        });
    }
    private void prepararRespuesta() {
        vista.getChildren().addAll(ayuda("Seleccione el archivo de respuesta generado por la central. Los estados se actualizarán automáticamente."),
                boton("Importar respuesta JSON",() -> {
                    Path ruta=abrirArchivo(); if(ruta!=null) ejecutar(() -> servicio.importarRespuesta(ruta), r -> mensaje.setText("Aceptados: "+r.nuevos()+" · Rechazados: "+r.rechazados()+" · Ignorados: "+r.ignorados()));
                }));
    }
    private void prepararRevision() {
        prepararTabla();
        vista.getChildren().addAll(ayuda("Importe los archivos de las UEB registradas y revise los datos. Puede seleccionar varios registros para aceptarlos juntos."),
                new FlowPane(10,8,boton("Importar JSON",this::importarDatos),boton("Actualizar",this::recargarPendientes),boton("Ver detalle",this::detalle),
                        boton("Aceptar selección",() -> decidir(true,false)),boton("Aceptar todos",() -> decidir(true,true)),boton("Rechazar selección",() -> decidir(false,false))),tabla);
    }
    private void recargarPendientes() { ejecutar(servicio::pendientes, lista -> tabla.getItems().setAll(lista)); }
    private void importarDatos() {
        Path ruta=abrirArchivo();
        if(ruta!=null) ejecutar(() -> servicio.importarDatos(ruta),r -> {
            ejecutar(servicio::pendientes, lista -> { tabla.getItems().setAll(lista); mensaje.setText("Importación: "+r.descripcion()); });
        });
    }
    private void detalle() {
        Revision revision=tabla.getSelectionModel().getSelectedItem();
        if(revision==null) { Dialogos.mostrarError(ventana(),"Seleccione un registro."); return; }
        RegistroIntercambio r=revision.registro();
        StringBuilder texto=new StringBuilder();
        agregar(texto,"UEB",revision.ueb()); agregar(texto,"Fecha",r.fecha()); agregar(texto,"Tipo",r.tipo());
        agregar(texto,"Versión",r.version()); agregar(texto,"Estado",revision.estado());
        agregar(texto,"Gallinas vivas",r.gallinasVivas()); agregar(texto,"Gallinas muertas",r.gallinasMuertas());
        agregar(texto,"Huevos producidos",r.huevosProducidos()); agregar(texto,"Huevos rotos",r.huevosRotos());
        agregar(texto,"Pienso (kg)",r.piensoKg()); agregar(texto,"Carne (kg)",r.carneKg());
        agregar(texto,"Producto",r.producto()); agregar(texto,"Destino",r.destino()); agregar(texto,"Cantidad",r.cantidad());
        agregar(texto,"Observaciones",r.observaciones()); agregar(texto,"Usuario de origen",r.usuarioOrigen()); agregar(texto,"Fecha de registro",r.fechaHoraOrigen());
        mostrarDetalle("Detalle del registro",texto.toString());
    }
    private void agregar(StringBuilder texto,String etiqueta,Object valor) { if(valor!=null) texto.append(etiqueta).append(": ").append(valor).append('\n'); }
    private void mostrarDetalle(String titulo,String texto) {
        Dialog<Void> d=new Dialog<>(); d.initOwner(ventana()); d.setTitle(titulo); d.setResizable(true);
        TextArea area=new TextArea(texto); area.setEditable(false); area.setWrapText(true); area.setPrefRowCount(16); area.setPrefColumnCount(48);
        d.getDialogPane().setContent(area); d.getDialogPane().getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        Button cerrar=(Button)d.getDialogPane().lookupButton(ButtonType.CLOSE); cerrar.setText("Cerrar"); cerrar.setMinWidth(100);
        d.showAndWait();
    }
    private void decidir(boolean aceptar,boolean todos) {
        List<Revision> seleccion=List.copyOf(todos?tabla.getItems():tabla.getSelectionModel().getSelectedItems());
        if(seleccion.isEmpty()) { Dialogos.mostrarError(ventana(),"Seleccione al menos un registro pendiente."); return; }
        String motivo=null;
        if(aceptar) {
            if(!Dialogos.confirmar(ventana(),"Aceptar registros","¿Aceptar definitivamente "+seleccion.size()+" registros? No podrán modificarse después.")) return;
        } else {
            TextInputDialog d=new TextInputDialog(); d.initOwner(ventana()); d.setTitle("Rechazar registros");
            d.setHeaderText("Indique el motivo de rechazo de los "+seleccion.size()+" registros seleccionados.");
            d.getDialogPane().getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
            d.getDialogPane().setPrefWidth(520);
            d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION,e -> {
                if(d.getEditor().getText().isBlank()) { e.consume(); Dialogos.mostrarError(d.getDialogPane().getScene().getWindow(),"El motivo del rechazo es obligatorio."); }
            });
            var respuesta=d.showAndWait(); if(respuesta.isEmpty()) return; motivo=respuesta.get().strip();
        }
        String motivoFinal=motivo;
        List<DecisionIntercambio> decisiones=seleccion.stream().map(r -> new DecisionIntercambio(r.registro().id(),r.registro().version(),aceptar?"ACEPTADO":"RECHAZADO",motivoFinal)).toList();
        ejecutar(() -> { servicio.revisar(decisiones); return decisiones.size(); }, n -> { ejecutar(servicio::pendientes, lista -> { tabla.getItems().setAll(lista); mensaje.setText(n+" registros revisados."); }); });
    }
    private void prepararExportacionRespuestas() {
        unidades.setConverter(new javafx.util.StringConverter<>() {
            public String toString(Ueb u) { return u==null?"":u.codigo()+" — "+u.nombre(); }
            public Ueb fromString(String s) { return null; }
        });
        unidades.setPromptText("Seleccione una UEB"); unidades.setMaxWidth(Double.MAX_VALUE);
        vista.getChildren().addAll(ayuda("El archivo contiene las decisiones de revisión de esta UEB, incluidas las anteriores para recuperar respuestas perdidas."),unidades,
                new FlowPane(10,8,boton("Actualizar",this::recargarUnidades),boton("Exportar respuestas JSON",() -> {
                    Ueb u=unidades.getValue(); if(u==null) { Dialogos.mostrarError(ventana(),"Seleccione una UEB."); return; }
                    Path ruta=guardarArchivo(u.codigo()+"_RESPUESTA.json");
                    if(ruta!=null) ejecutar(() -> servicio.exportarRespuestas(ruta,u.codigo()), n -> mensaje.setText(n+" decisiones exportadas a "+ruta));
                })));
    }
    private void recargarUnidades() { ejecutar(servicio::unidades, lista -> unidades.getItems().setAll(lista)); }
    void cargar(String opcion) {
        switch(opcion) {
            case "Exportar información" -> recargarExportables();
            case "Importar y revisar" -> recargarPendientes();
            case "Exportar respuestas" -> recargarUnidades();
            default -> { }
        }
    }
    private Path abrirArchivo() {
        File f=selector().showOpenDialog(ventana()); return f==null?null:f.toPath();
    }
    private Path guardarArchivo(String nombre) {
        FileChooser selector=selector(); selector.setInitialFileName(nombre);
        File f=selector.showSaveDialog(ventana()); return f==null?null:f.toPath();
    }
    private FileChooser selector() { FileChooser f=new FileChooser(); f.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivos JSON","*.json")); return f; }
    private <T> void ejecutar(Callable<T> trabajo,Consumer<T> exito) {
        bloquear.accept(true); mensaje.setText("Procesando…");
        Tareas.ejecutar(trabajo,r -> { bloquear.accept(false); mensaje.setText(""); exito.accept(r); },error -> {
            bloquear.accept(false); mensaje.setText(""); Dialogos.mostrarError(ventana(),Tareas.mensaje(error));
        });
    }
}
