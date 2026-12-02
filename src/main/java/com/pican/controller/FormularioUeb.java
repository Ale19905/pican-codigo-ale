package com.pican.controller;

import com.pican.model.*;
import com.pican.service.PlanificacionService;
import com.pican.util.Dialogos;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.util.*;

/** Alta inicial y consulta de infraestructura fija. */
final class FormularioUeb {
    private final Ueb anterior;
    private final TextField codigo = new TextField(), nombre = new TextField();
    private final ComboBox<Municipio> municipio = new ComboBox<>();
    private final CheckBox huevos = new CheckBox("Huevos"), carne = new CheckBox("Carne");
    private final String[] recursos = {"Naves totales", "Naves de ponedoras", "Capacidad de gallinas", "Equipos de bombeo", "Tractores", "Camiones"};
    private final TextField[] cantidades = new TextField[recursos.length];

    FormularioUeb(List<Municipio> municipios, Ueb anterior) {
        this.anterior = anterior;
        municipio.getItems().setAll(municipios);
        municipio.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < cantidades.length; i++) cantidades[i] = new TextField("0");
        if (anterior != null) {
            codigo.setText(anterior.codigo()); nombre.setText(anterior.nombre());
            municipio.setValue(municipios.stream().filter(m -> m.codigo().equals(anterior.municipio())).findFirst().orElse(null));
            huevos.setSelected(anterior.produceHuevos()); carne.setSelected(anterior.produceCarne());
            int[] valores = {anterior.navesTotales(), anterior.navesPonedoras(), anterior.capacidadGallinas(), anterior.equiposBombeo(), anterior.tractores(), anterior.camiones()};
            for (int i = 0; i < valores.length; i++) cantidades[i].setText(Integer.toString(valores[i]));
        }
    }
    Optional<Ueb> mostrar(Window propietario) {
        Dialog<Ueb> dialogo = new Dialog<>(); dialogo.initOwner(propietario); dialogo.setResizable(true);
        dialogo.setTitle(anterior == null ? "Nueva UEB" : "Ficha de UEB");
        dialogo.setHeaderText(anterior == null ? "Registro inicial de infraestructura" : anterior.codigo() + " — " + anterior.nombre());
        DialogPane panel = dialogo.getDialogPane(); panel.setPrefWidth(690); panel.setMinWidth(550);
        panel.getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        GridPane campos = new GridPane(); campos.setPadding(new Insets(12)); campos.setHgap(12); campos.setVgap(10);
        ColumnConstraints etiquetas = new ColumnConstraints(190, 220, 250);
        ColumnConstraints valores = new ColumnConstraints(220, 350, Double.MAX_VALUE); valores.setHgrow(Priority.ALWAYS);
        campos.getColumnConstraints().addAll(etiquetas, valores);
        campos.addRow(0, new Label("Código"), codigo); campos.addRow(1, new Label("Nombre"), nombre);
        if (anterior == null) {
            campos.addRow(2, new Label("Municipio"), municipio);
            campos.addRow(3, new Label("Actividad"), new HBox(12, huevos, carne));
        } else {
            campos.addRow(2, new Label("Municipio"), soloLectura(municipio.getValue() == null ? anterior.municipio() : municipio.getValue().nombre()));
            campos.addRow(3, new Label("Actividad"), soloLectura(anterior.produceHuevos() && anterior.produceCarne() ? "Huevos y carne" : anterior.produceHuevos() ? "Huevos" : "Carne"));
        }
        for (int i = 0; i < recursos.length; i++) campos.addRow(i + 4, new Label(recursos[i]), cantidades[i]);
        ScrollPane scroll = new ScrollPane(campos); scroll.setFitToWidth(true); scroll.setPrefViewportHeight(410); panel.setContent(scroll);
        if (anterior != null) {
            lectura(codigo); lectura(nombre); for (TextField campo : cantidades) lectura(campo);
            panel.getButtonTypes().add(ButtonType.CLOSE); boton(panel, ButtonType.CLOSE, "Cerrar");
            dialogo.setResultConverter(b -> null);
        } else {
            panel.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL); boton(panel, ButtonType.CANCEL, "Cancelar");
            boton(panel, ButtonType.OK, "Guardar").addEventFilter(ActionEvent.ACTION, e -> {
                try { leer(); } catch (IllegalArgumentException error) { e.consume(); Dialogos.mostrarError(panel.getScene().getWindow(), error.getMessage()); }
            });
            dialogo.setResultConverter(b -> b == ButtonType.OK ? leer() : null);
        }
        return dialogo.showAndWait();
    }
    private Button boton(DialogPane panel, ButtonType tipo, String texto) {
        Button boton = (Button) panel.lookupButton(tipo); boton.setText(texto); boton.setMinWidth(100); return boton;
    }
    private TextField soloLectura(String texto) { TextField campo = new TextField(texto); lectura(campo); return campo; }
    private void lectura(TextField campo) { campo.setEditable(false); campo.setStyle("-fx-text-fill: #65594F;"); }
    private Ueb leer() {
        if (codigo.getText().isBlank()) throw new IllegalArgumentException("Introduzca el código de UEB.");
        if (nombre.getText().isBlank()) throw new IllegalArgumentException("Introduzca el nombre de UEB.");
        if (municipio.getValue() == null) throw new IllegalArgumentException("Seleccione un municipio.");
        if (!huevos.isSelected() && !carne.isSelected()) throw new IllegalArgumentException("Seleccione al menos una actividad productiva.");
        int[] valores = new int[recursos.length];
        for (int i = 0; i < recursos.length; i++) {
            try { valores[i] = Integer.parseInt(cantidades[i].getText().strip()); if (valores[i] < 0) throw new NumberFormatException(); }
            catch (NumberFormatException error) { cantidades[i].requestFocus(); throw new IllegalArgumentException(recursos[i] + ": introduzca un número entero no negativo."); }
        }
        Ueb ueb = new Ueb(codigo.getText().strip(), nombre.getText().strip(), municipio.getValue().codigo(), huevos.isSelected(), carne.isSelected(),
                valores[0], valores[1], valores[2], valores[3], valores[4], valores[5]);
        PlanificacionService.validarUebNueva(ueb); return ueb;
    }
}
