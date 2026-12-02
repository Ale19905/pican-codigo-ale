package com.pican.controller;

import com.pican.model.Planificacion.Referencia;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.util.*;
import java.util.function.Function;

/** Consulta de las cifras originales, sin posibilidad de convertirlas automáticamente en planes. */
final class ReferenciasPlanificacion {
    private final List<Referencia> referencias;
    ReferenciasPlanificacion(List<Referencia> referencias) { this.referencias = List.copyOf(referencias); }

    void mostrar(Window propietario) {
        Dialog<Void> dialogo = new Dialog<>(); dialogo.initOwner(propietario); dialogo.setResizable(true);
        dialogo.setTitle("Referencias del Programa Avícola"); dialogo.setHeaderText("Datos históricos y proyecciones de referencia");
        DialogPane panel = dialogo.getDialogPane(); panel.setPrefWidth(880); panel.setMinWidth(610);
        panel.getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        ComboBox<String> tipo = new ComboBox<>(); tipo.getItems().addAll("Todas", "1 - Infraestructura", "2 - Eficiencia", "3 - Destinos", "4 - Metas"); tipo.getSelectionModel().selectFirst();
        ComboBox<String> anio = new ComboBox<>(); anio.getItems().add("Todos");
        referencias.stream().map(Referencia::anio).distinct().sorted().map(String::valueOf).forEach(anio.getItems()::add);
        anio.getSelectionModel().selectFirst();
        TableView<Referencia> tabla = new TableView<>();
        tabla.getColumns().setAll(List.of(columna("Tabla", r -> "" + r.tabla()), columna("Año", r -> "" + r.anio()), columna("Indicador / destino", Referencia::renglon),
                columna("Valor", r -> PlanificacionController.cantidad(r.valor())), columna("Unidad original", Referencia::unidad),
                columna("Estado", r -> r.conciliado() ? r.naturaleza() : "Pendiente de conciliación")));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN); tabla.setPrefHeight(360);
        tabla.getColumns().get(2).setPrefWidth(260); VBox.setVgrow(tabla, Priority.ALWAYS);
        Runnable filtrar = () -> tabla.getItems().setAll(referencias.stream().filter(r -> (tipo.getSelectionModel().getSelectedIndex() == 0 || r.tabla() == tipo.getSelectionModel().getSelectedIndex())
                && ("Todos".equals(anio.getValue()) || Integer.toString(r.anio()).equals(anio.getValue()))).toList());
        tipo.valueProperty().addListener((o, a, b) -> filtrar.run()); anio.valueProperty().addListener((o, a, b) -> filtrar.run());
        Label detalle = new Label("Seleccione una fila para consultar la fuente y las observaciones."); detalle.setWrapText(true);
        tabla.getSelectionModel().selectedItemProperty().addListener((o, a, r) -> detalle.setText(r == null ? "Seleccione una fila para consultar la fuente y las observaciones."
                : r.renglon() + "\nFuente: " + r.fuente() + (r.nota() == null ? "" : "\n" + r.nota())));
        Label ayuda = new Label("Información de referencia, independiente de los planes operativos. Las cifras pendientes de conciliación no se incorporan automáticamente a los planes."); ayuda.setWrapText(true);
        VBox contenido = new VBox(10, ayuda, new FlowPane(10, 8, new Label("Tabla"), tipo, new Label("Año"), anio), tabla, detalle);
        contenido.setPadding(new Insets(12)); panel.setContent(contenido); filtrar.run();
        panel.getButtonTypes().add(ButtonType.CLOSE); Button cerrar = (Button) panel.lookupButton(ButtonType.CLOSE); cerrar.setText("Cerrar"); cerrar.setMinWidth(100);
        dialogo.showAndWait();
    }
    private TableColumn<Referencia, String> columna(String titulo, Function<Referencia, String> texto) {
        TableColumn<Referencia, String> columna = new TableColumn<>(titulo); columna.setCellValueFactory(f -> new ReadOnlyStringWrapper(texto.apply(f.getValue()))); return columna;
    }
}
