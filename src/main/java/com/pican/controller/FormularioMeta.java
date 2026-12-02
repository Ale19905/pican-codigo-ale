package com.pican.controller;

import com.pican.model.Planificacion.Meta;
import com.pican.service.PlanificacionService;
import com.pican.util.Dialogos;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.math.BigDecimal;
import java.util.Optional;

/** Edición o consulta de una meta anual. */
final class FormularioMeta {
    record Entrada(BigDecimal valor, String observaciones) { }
    private final int anio;
    private final Meta meta;
    private final TextField valor = new TextField();
    private final TextArea observaciones = new TextArea();
    private final Label incremento = new Label();

    FormularioMeta(int anio, Meta meta) { this.anio = anio; this.meta = meta; }

    Optional<Entrada> mostrar(Window propietario, boolean lectura) {
        Dialog<Entrada> dialogo = new Dialog<>();
        dialogo.initOwner(propietario); dialogo.setResizable(true);
        dialogo.setTitle(lectura ? "Detalle de meta" : "Meta productiva");
        dialogo.setHeaderText(meta.producto().nombre() + " — " + anio + " — PICAN");
        DialogPane panel = dialogo.getDialogPane(); panel.setPrefWidth(640); panel.setMinWidth(520);
        panel.getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        valor.setText(meta.valor() == null ? "" : PlanificacionController.cantidad(meta.valor()));
        observaciones.setText(PlanificacionController.texto(meta.observaciones())); observaciones.setPrefRowCount(3); observaciones.setWrapText(true);
        Label base = new Label("Base 2019: " + PlanificacionController.conUnidad(meta.base2019(), meta.producto().unidad()));
        base.setWrapText(true); incremento.setWrapText(true);
        valor.textProperty().addListener((o, a, b) -> actualizarIncremento()); actualizarIncremento();
        VBox campos = new VBox(10, base, new Label("Meta (" + PlanificacionController.unidad(meta.producto().unidad()) + ")"), valor,
                incremento, new Label("Observaciones (opcional)"), observaciones,
                new Label("Origen actual: " + PlanificacionController.origen(meta.origen())));
        campos.setPadding(new Insets(14)); panel.setContent(campos);
        if (lectura) {
            valor.setEditable(false); observaciones.setEditable(false);
            valor.setStyle("-fx-text-fill: #65594F;"); observaciones.setStyle("-fx-text-fill: #65594F;");
            panel.getButtonTypes().add(ButtonType.CLOSE); boton(panel, ButtonType.CLOSE, "Cerrar");
            dialogo.setResultConverter(b -> null);
        } else {
            panel.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            boton(panel, ButtonType.CANCEL, "Cancelar");
            boton(panel, ButtonType.OK, "Guardar").addEventFilter(ActionEvent.ACTION, e -> {
                try { leer(); } catch (IllegalArgumentException error) {
                    e.consume(); Dialogos.mostrarError(panel.getScene().getWindow(), error.getMessage()); valor.requestFocus();
                }
            });
            dialogo.setResultConverter(b -> b == ButtonType.OK ? leer() : null);
        }
        return dialogo.showAndWait();
    }
    private Button boton(DialogPane panel, ButtonType tipo, String texto) {
        Button boton = (Button) panel.lookupButton(tipo); boton.setText(texto); boton.setMinWidth(100); return boton;
    }
    private Entrada leer() {
        BigDecimal cantidad = PlanificacionService.leerCantidad(valor.getText());
        PlanificacionService.validarCantidad(meta.producto().codigo(), cantidad, true);
        String nota = observaciones.getText().strip();
        return new Entrada(cantidad, nota.isBlank() ? null : nota);
    }
    private void actualizarIncremento() {
        BigDecimal cantidad;
        try { cantidad = leer().valor(); } catch (IllegalArgumentException error) { cantidad = null; }
        incremento.setText("Incremento respecto a 2019: " + PlanificacionController.porcentaje(PlanificacionService.incremento(cantidad, meta.base2019()))
                + (cantidad != null && "kg".equals(meta.producto().unidad()) ? " · " + PlanificacionController.cantidad(cantidad.movePointLeft(3)) + " t" : ""));
    }
}
