package com.pican.controller;

import com.pican.model.Planificacion.*;
import com.pican.service.PlanificacionService;
import com.pican.util.Dialogos;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.math.BigDecimal;
import java.util.*;

/** Editor del plan completo de un producto y año, sin cuotas por UEB. */
final class FormularioPlan {
    private final int anio;
    private final Producto producto;
    private final List<DestinoPlan> anteriores;
    private final List<TextField> cantidades = new ArrayList<>();
    private final List<TextField> observaciones = new ArrayList<>();
    private final Label total = new Label();

    FormularioPlan(int anio, Producto producto, List<DestinoPlan> anteriores) {
        this.anio = anio;
        this.producto = producto;
        this.anteriores = List.copyOf(anteriores);
    }

    Optional<List<DestinoPlan>> mostrar(Window propietario) {
        Dialog<List<DestinoPlan>> dialogo = new Dialog<>();
        dialogo.initOwner(propietario);
        dialogo.setResizable(true);
        dialogo.setTitle("Plan anual de destinos");
        dialogo.setHeaderText(producto.nombre() + " — " + anio + " — PICAN");
        DialogPane panel = dialogo.getDialogPane();
        panel.setPrefWidth(790);
        panel.setMinWidth(580);
        panel.getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        GridPane campos = new GridPane();
        campos.setPadding(new Insets(10)); campos.setHgap(12); campos.setVgap(10);
        ColumnConstraints destinos = new ColumnConstraints(180, 230, 270);
        ColumnConstraints valores = new ColumnConstraints(120, 180, Double.MAX_VALUE);
        ColumnConstraints notas = new ColumnConstraints(130, 230, Double.MAX_VALUE);
        valores.setHgrow(Priority.ALWAYS); notas.setHgrow(Priority.ALWAYS);
        campos.getColumnConstraints().addAll(destinos, valores, notas);
        campos.addRow(0, new Label("Destino"), new Label("Cantidad (" + PlanificacionController.unidad(producto.unidad()) + ")"), new Label("Observaciones"));
        for (int i = 0; i < anteriores.size(); i++) {
            DestinoPlan fila = anteriores.get(i);
            TextField cantidad = new TextField(fila.cantidad() == null ? "" : PlanificacionController.cantidad(fila.cantidad()));
            TextField nota = new TextField(PlanificacionController.texto(fila.observaciones()));
            Label destino = new Label(fila.destino().destino()); destino.setWrapText(true);
            cantidades.add(cantidad); observaciones.add(nota);
            campos.addRow(i + 1, destino, cantidad, nota);
            cantidad.textProperty().addListener((o, a, b) -> calcularTotal());
        }
        Label ayuda = new Label("Complete todos los destinos. Introduzca 0 si no se prevé distribuir a alguno. Los valores se guardan juntos.");
        ayuda.setWrapText(true);
        total.getStyleClass().add("etiqueta"); total.setWrapText(true);
        calcularTotal();
        VBox contenido = new VBox(12, ayuda, campos, total);
        contenido.setPadding(new Insets(12));
        ScrollPane scroll = new ScrollPane(contenido); scroll.setFitToWidth(true); scroll.setPrefViewportHeight(350);
        panel.setContent(scroll);
        panel.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button guardar = (Button) panel.lookupButton(ButtonType.OK); guardar.setText("Guardar"); guardar.setMinWidth(100);
        Button cancelar = (Button) panel.lookupButton(ButtonType.CANCEL); cancelar.setText("Cancelar"); cancelar.setMinWidth(100);
        guardar.addEventFilter(ActionEvent.ACTION, e -> {
            try { leer(); }
            catch (IllegalArgumentException error) {
                e.consume(); Dialogos.mostrarError(panel.getScene().getWindow(), error.getMessage());
            }
        });
        dialogo.setResultConverter(b -> b == ButtonType.OK ? leer() : null);
        return dialogo.showAndWait();
    }

    private BigDecimal leerCantidad(int i) {
        BigDecimal cantidad = PlanificacionService.leerCantidad(cantidades.get(i).getText());
        PlanificacionService.validarCantidad(producto.codigo(), cantidad, false);
        return cantidad;
    }
    private void calcularTotal() {
        BigDecimal suma = BigDecimal.ZERO;
        int incompletos = 0;
        for (int i = 0; i < cantidades.size(); i++) {
            try { suma = suma.add(leerCantidad(i)); } catch (IllegalArgumentException error) { incompletos++; }
        }
        total.setText("Total " + (incompletos > 0 ? "parcial" : "planificado") + ": " + PlanificacionController.conUnidad(suma, producto.unidad())
                + (incompletos > 0 ? " · Campos pendientes o inválidos: " + incompletos : ""));
    }
    private List<DestinoPlan> leer() {
        List<DestinoPlan> resultado = new ArrayList<>();
        for (int i = 0; i < anteriores.size(); i++) {
            DestinoPlan fila = anteriores.get(i);
            try {
                String nota = observaciones.get(i).getText().strip();
                resultado.add(new DestinoPlan(fila.destino(), leerCantidad(i), nota.isBlank() ? null : nota, fila.origen()));
            } catch (IllegalArgumentException error) {
                cantidades.get(i).requestFocus();
                throw new IllegalArgumentException(fila.destino().destino() + ": " + error.getMessage());
            }
        }
        return resultado;
    }
}
