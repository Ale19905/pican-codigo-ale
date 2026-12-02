package com.pican.controller;

import com.pican.model.*;
import com.pican.security.Sesion;
import com.pican.service.AdministracionService;
import com.pican.util.Dialogos;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.function.*;

final class AdministracionController {
    private final AdministracionService servicio;
    private final Consumer<Boolean> bloquear;
    private final VBox vista=new VBox(12), resultados=new VBox(10);
    private final Label mensaje=new Label();
    private final DatePicker desde=new DatePicker(),hasta=new DatePicker();
    private final TextField usuario=new TextField(),accion=new TextField();
    private final Button anterior=new Button("Anterior"),siguiente=new Button("Siguiente");
    private final TableView<EventoAuditoria> tabla=new TableView<>();
    private long pagina;
    private LocalDate filtroDesde,filtroHasta;
    private String filtroUsuario,filtroAccion;
    AdministracionController(Sesion sesion,Consumer<Boolean> bloquear) {
        servicio=new AdministracionService(sesion);this.bloquear=bloquear;
        vista.setPadding(new Insets(14));vista.getStyleClass().add("panel");mensaje.setWrapText(true);
        VBox.setVgrow(resultados,Priority.ALWAYS);
    }
    VBox vista(String nombre) {
        switch(nombre) {
            case "Configuración" -> vista.getChildren().addAll(texto("Identidad, infraestructura y catálogos de esta instalación. Los datos de referencia son de solo lectura."),resultados);
            case "Historial de operaciones" -> prepararHistorial();
            default -> throw new IllegalArgumentException("Sección desconocida.");
        }
        return vista;
    }
    void cargar(String nombre) {
        if(nombre.equals("Configuración")) ejecutar(servicio::configuracion,this::mostrarConfiguracion);
        if(nombre.equals("Historial de operaciones")) consultar();
    }
    private Label texto(String valor) {Label l=new Label(valor);l.setWrapText(true);return l;}
    private void mostrarConfiguracion(AdministracionService.Configuracion c) {
        VBox datos=new VBox(9);datos.getChildren().addAll(texto("Instalación: "+c.instalacion().descripcion()),texto("Modalidad: "+c.instalacion().modalidad()),texto("Base de datos: "+c.base()),texto("Identificador: "+c.instalacion().id()));
        Ueb u=c.ueb();if(u!=null) datos.getChildren().addAll(texto("Código: "+u.codigo()),texto("Nombre: "+u.nombre()),texto("Municipio: "+c.municipios().stream().filter(m->m.codigo().equals(u.municipio())).map(Municipio::nombre).findFirst().orElse(u.municipio())),texto("Produce huevos: "+si(u.produceHuevos())+" · Produce carne: "+si(u.produceCarne())),texto("Naves totales: "+u.navesTotales()+" · Naves ponedoras: "+u.navesPonedoras()),texto("Capacidad de gallinas: "+u.capacidadGallinas()),texto("Equipos de bombeo: "+u.equiposBombeo()+" · Tractores: "+u.tractores()+" · Camiones: "+u.camiones()),texto("La ficha debe coincidir con la registrada en la central. La comprobación es manual."));
        datos.getChildren().addAll(new Separator(),texto("Municipios: "+c.municipios().stream().map(Municipio::nombre).toList()),texto("Productos: "+String.join(", ",c.productos())),texto("Destinos: "+String.join(", ",c.destinos())),texto("Roles disponibles: "+String.join(", ",java.util.Arrays.stream(Rol.values()).filter(r->r.permitidoEn(c.instalacion().modalidad())).map(Rol::descripcion).toList())));
        ScrollPane scroll=new ScrollPane(datos);scroll.setFitToWidth(true);VBox.setVgrow(scroll,Priority.ALWAYS);resultados.getChildren().setAll(scroll);
    }
    private String si(boolean b){return b?"Sí":"No";}
    private Window ventana(){return vista.getScene().getWindow();}
    private void prepararHistorial(){
        desde.setEditable(false);hasta.setEditable(false);usuario.setPromptText("Nombre de usuario");accion.setPromptText("Ej. EXPORTAR");
        Button consultar=new Button("Consultar"),limpiar=new Button("Limpiar filtros"),detalle=new Button("Ver detalle");limpiar.getStyleClass().add("boton-secundario");
        consultar.setOnAction(e->consultar());limpiar.setOnAction(e->{desde.setValue(null);hasta.setValue(null);usuario.clear();accion.clear();consultar();});
        anterior.setDisable(true);siguiente.setDisable(true);anterior.setOnAction(e->{if(pagina>0)cargarPagina(pagina-1);});siguiente.setOnAction(e->cargarPagina(pagina+1));
        columna("Fecha y hora",185,r->r.fecha().atZoneSameInstant(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")));columna("Usuario",130,EventoAuditoria::usuario);columna("Acción",190,EventoAuditoria::accion);columna("Entidad",130,EventoAuditoria::entidad);columna("Resultado",110,EventoAuditoria::resultado);columna("Referencia",230,EventoAuditoria::referencia);
        tabla.setPlaceholder(new Label("No hay operaciones para los filtros seleccionados."));VBox.setVgrow(tabla,Priority.ALWAYS);
        detalle.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());detalle.setOnAction(e->detalle(tabla.getSelectionModel().getSelectedItem()));tabla.setRowFactory(t->{TableRow<EventoAuditoria> fila=new TableRow<>();fila.setOnMouseClicked(e->{if(e.getClickCount()==2&&!fila.isEmpty())detalle(fila.getItem());});return fila;});
        vista.getChildren().addAll(new FlowPane(10,8,new VBox(4,new Label("Desde"),desde),new VBox(4,new Label("Hasta"),hasta),new VBox(4,new Label("Usuario"),usuario),new VBox(4,new Label("Acción"),accion)),new FlowPane(8,8,consultar,limpiar,detalle),tabla,new FlowPane(8,8,anterior,siguiente,mensaje));
    }
    private void columna(String titulo,double ancho,Function<EventoAuditoria,String> f){TableColumn<EventoAuditoria,String> c=new TableColumn<>(titulo);c.setPrefWidth(ancho);c.setCellValueFactory(r->new ReadOnlyStringWrapper(Objects.toString(f.apply(r.getValue()),"—")));tabla.getColumns().add(c);}
    private void consultar(){filtroDesde=desde.getValue();filtroHasta=hasta.getValue();filtroUsuario=usuario.getText();filtroAccion=accion.getText();cargarPagina(0);}
    private void cargarPagina(long p){ejecutar(()->servicio.historial(filtroDesde,filtroHasta,filtroUsuario,filtroAccion,p*500),lista->{pagina=p;tabla.getItems().setAll(lista.subList(0,Math.min(500,lista.size())));anterior.setDisable(p==0);siguiente.setDisable(lista.size()<=500);mensaje.setText("Página "+(p+1)+" · "+tabla.getItems().size()+" operaciones");});}
    private void detalle(EventoAuditoria r){if(r==null)return;Dialog<Void> d=new Dialog<>();d.initOwner(ventana());d.setTitle("Detalle de operación");d.setResizable(true);d.getDialogPane().setPrefWidth(650);d.getDialogPane().getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());TextArea t=new TextArea("Fecha: "+r.fecha()+"\nUsuario: "+r.usuario()+"\nAcción: "+r.accion()+"\nEntidad: "+r.entidad()+"\nResultado: "+r.resultado()+"\nReferencia: "+Objects.toString(r.referencia(),"—")+"\nMotivo: "+Objects.toString(r.motivo(),"—")+"\nDetalle: "+Objects.toString(r.detalle(),"—"));t.setEditable(false);t.setWrapText(true);t.setPrefRowCount(12);d.getDialogPane().setContent(t);d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);Button cerrar=(Button)d.getDialogPane().lookupButton(ButtonType.CLOSE);cerrar.setText("Cerrar");cerrar.setMinWidth(100);d.showAndWait();}
    private <T> void ejecutar(java.util.concurrent.Callable<T> tarea,Consumer<T> exito){bloquear.accept(true);Tareas.ejecutar(tarea,r->{bloquear.accept(false);exito.accept(r);},e->{bloquear.accept(false);Dialogos.mostrarError(ventana(),Tareas.mensaje(e));});}
}
