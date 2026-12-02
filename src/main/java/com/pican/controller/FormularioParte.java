package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.model.DatosProduccion;
import com.pican.model.ParteDiario;
import com.pican.model.Ueb;
import com.pican.service.ProduccionService;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/** Formulario reutilizado para crear, corregir y consultar un parte. */
final class FormularioParte {
    record Entrada(LocalDate fecha, DatosProduccion datos) { }

    private final Ueb ueb;
    private final ParteDiario anterior;
    private final DatePicker fecha = new DatePicker();
    private final TextField vivas = new TextField();
    private final TextField muertas = new TextField();
    private final TextField huevos = new TextField();
    private final TextField rotos = new TextField();
    private final TextField pienso = new TextField();
    private final TextField carne = new TextField();
    private final TextArea observaciones = new TextArea();
    private final Label aviso = new Label();

    FormularioParte(Ueb ueb, ParteDiario anterior) {
        this.ueb = ueb;
        this.anterior = anterior;
        fecha.setEditable(false);
        fecha.setValue(anterior == null ? LocalDate.now() : anterior.fecha());
        fecha.setDisable(anterior != null); // La fecha forma parte de la identidad del parte.
        if (anterior != null) rellenar(anterior.datos());
        vivas.textProperty().addListener((obs, antes, ahora) -> mostrarAviso());
        mostrarAviso();
    }

    Optional<Entrada> mostrar(Window ventana, boolean lectura) {
        Dialog<Entrada> dialogo = new Dialog<>();
        dialogo.initOwner(ventana);
        dialogo.setResizable(true);
        dialogo.getDialogPane().setMinWidth(560);
        dialogo.getDialogPane().setPrefWidth(700);
        dialogo.setTitle(lectura ? "Detalle del parte" : anterior == null ? "Nuevo parte diario" : "Editar parte diario");
        dialogo.setHeaderText(ueb.codigo() + " — " + ueb.nombre());
        dialogo.getDialogPane().getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        GridPane campos = construirCampos(lectura);
        VBox contenido = new VBox(10, campos);
        if (anterior != null) {
            Label estado = new Label("Versión " + anterior.version() + " · " + anterior.estado().descripcion());
            estado.getStyleClass().add("etiqueta");
            contenido.getChildren().add(0, estado);
            if (anterior.motivoRechazo() != null) {
                Label motivo = new Label("Motivo del rechazo: " + anterior.motivoRechazo());
                motivo.getStyleClass().add("error");
                motivo.setWrapText(true);
                contenido.getChildren().add(motivo);
            }
            Label origen = new Label("Usuario: " + anterior.usuarioOrigen() + " · " + anterior.fechaHoraOrigen());
            origen.setWrapText(true);
            contenido.getChildren().add(origen);
        }
        ScrollPane desplazamiento = new ScrollPane(contenido);
        desplazamiento.setFitToWidth(true);
        desplazamiento.setPrefViewportHeight(460);
        desplazamiento.setPrefViewportWidth(640);
        dialogo.getDialogPane().setContent(desplazamiento);
        if (lectura) {
            prepararSoloLectura();
            dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            Button cerrar = (Button) dialogo.getDialogPane().lookupButton(ButtonType.CLOSE);
            cerrar.setText("Cerrar");
            cerrar.setMinWidth(100);
        } else {
            dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            Button guardar = (Button) dialogo.getDialogPane().lookupButton(ButtonType.OK);
            guardar.setText("Guardar");
            ((Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
            guardar.addEventFilter(ActionEvent.ACTION, evento -> {
                try {
                    Entrada entrada = leer();
                    ProduccionService.validarDatos(ueb, entrada.fecha(), entrada.datos());
                    if (ProduccionService.superaCapacidad(ueb, entrada.datos())) {
                        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                                "La cantidad de gallinas supera la capacidad instalada. ¿Guardar de todas formas?",
                                ButtonType.YES, ButtonType.NO);
                        confirmar.initOwner(dialogo.getDialogPane().getScene().getWindow());
                        if (confirmar.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) evento.consume();
                    }
                } catch (IllegalArgumentException fallo) {
                    evento.consume();
                    Dialogos.mostrarError(dialogo.getDialogPane().getScene().getWindow(), fallo.getMessage());
                }
            });
            dialogo.setResultConverter(boton -> boton == ButtonType.OK ? leer() : null);
        }
        return dialogo.showAndWait();
    }

    private GridPane construirCampos(boolean lectura) {
        GridPane campos = new GridPane();
        campos.setPadding(new Insets(12));
        campos.setHgap(12);
        campos.setVgap(10);

        // Reservar espacio para las etiquetas y dejar que los campos ocupen el resto.
        ColumnConstraints columnaEtiquetas = new ColumnConstraints(205, 220, 250);
        ColumnConstraints columnaCampos = new ColumnConstraints(220, 360, Double.MAX_VALUE);
        columnaCampos.setHgrow(Priority.ALWAYS);
        columnaCampos.setFillWidth(true);
        campos.getColumnConstraints().addAll(columnaEtiquetas, columnaCampos);

        int fila = 0;
        if (lectura) {
            TextField fechaConsulta = new TextField(
                    fecha.getValue().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            configurarSoloLectura(fechaConsulta);
            campos.addRow(fila++, new Label("Fecha del parte"), fechaConsulta);
        } else {
            campos.addRow(fila++, new Label("Fecha del parte"), fecha);
        }
        if (ueb.produceHuevos()) {
            campos.add(new Label("Capacidad: " + ueb.capacidadGallinas() + " gallinas"), 0, fila++, 2, 1);
            campos.addRow(fila++, new Label("Gallinas vivas al cierre"), vivas);
            campos.addRow(fila++, new Label("Gallinas muertas del día"), muertas);
            campos.addRow(fila++, new Label("Huevos producidos"), huevos);
            campos.addRow(fila++, new Label("Huevos rotos"), rotos);
            campos.addRow(fila++, new Label("Pienso consumido (kg)"), pienso);
            campos.add(aviso, 0, fila++, 2, 1);
        }
        if (ueb.produceCarne()) campos.addRow(fila++, new Label("Carne producida (kg)"), carne);
        observaciones.setPrefRowCount(3);
        observaciones.setWrapText(true);
        campos.addRow(fila, new Label("Observaciones (opcional)"), observaciones);
        for (var componente : campos.getChildren()) {
            if (componente instanceof Label etiqueta) {
                etiqueta.setWrapText(true);
            }
        }
        return campos;
    }

    // Mantener las etiquetas legibles y bloquear únicamente la edición de los valores.
    private void prepararSoloLectura() {
        for (TextInputControl campo : new TextInputControl[]{
                vivas, muertas, huevos, rotos, pienso, carne, observaciones}) {
            configurarSoloLectura(campo);
        }
        if (!aviso.getText().isEmpty()) {
            aviso.setText("Se supera la capacidad instalada.");
        }
    }

    private void configurarSoloLectura(TextInputControl campo) {
        campo.setEditable(false);
        campo.setStyle("-fx-text-fill: #65594F; -fx-opacity: 1;");
    }

    private void rellenar(DatosProduccion datos) {
        vivas.setText(texto(datos.gallinasVivas()));
        muertas.setText(texto(datos.gallinasMuertas()));
        huevos.setText(texto(datos.huevosProducidos()));
        rotos.setText(texto(datos.huevosRotos()));
        pienso.setText(texto(datos.piensoKg()));
        carne.setText(texto(datos.carneKg()));
        observaciones.setText(texto(datos.observaciones()));
    }

    private String texto(Object valor) { return valor == null ? "" : valor.toString(); }

    private void mostrarAviso() {
        aviso.getStyleClass().setAll("label", "aviso");
        aviso.setWrapText(true);
        try {
            aviso.setText(Long.parseLong(vivas.getText().strip()) > ueb.capacidadGallinas()
                    ? "Se supera la capacidad instalada. Se permite guardar." : "");
        } catch (NumberFormatException error) { aviso.setText(""); }
    }

    private Entrada leer() {
        DatosProduccion datos = new DatosProduccion(
                ueb.produceHuevos() ? entero(vivas, "Gallinas vivas") : null,
                ueb.produceHuevos() ? entero(muertas, "Gallinas muertas") : null,
                ueb.produceHuevos() ? entero(huevos, "Huevos producidos") : null,
                ueb.produceHuevos() ? entero(rotos, "Huevos rotos") : null,
                ueb.produceHuevos() ? decimal(pienso, "Pienso consumido") : null,
                ueb.produceCarne() ? decimal(carne, "Carne producida") : null,
                observaciones.getText().isBlank() ? null : observaciones.getText().strip());
        return new Entrada(fecha.getValue(), datos);
    }

    private long entero(TextField campo, String nombre) {
        try { return Long.parseLong(campo.getText().strip()); }
        catch (NumberFormatException error) { throw new IllegalArgumentException(nombre + ": introduzca un número entero."); }
    }

    private BigDecimal decimal(TextField campo, String nombre) {
        try {
            String texto = campo.getText().strip().replace(',', '.');
            if (!texto.matches("[+-]?\\d+(\\.\\d+)?")) throw new NumberFormatException();
            return new BigDecimal(texto);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(nombre + ": introduzca una cantidad numérica sin separadores de miles.");
        }
    }
}
