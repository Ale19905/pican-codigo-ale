package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.model.*;
import com.pican.service.DistribucionService;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/** Registro, edición y consulta con etiquetas siempre legibles. */
final class FormularioDistribucion {
    record Entrada(LocalDate fecha, DestinoProducto destino, DatosDistribucion datos) { }

    private final Ueb ueb;
    private final List<DestinoProducto> catalogo;
    private final RegistroDistribucion anterior;
    private final DatePicker fecha = new DatePicker();
    private final ComboBox<String> producto = new ComboBox<>();
    private final ComboBox<DestinoProducto> destino = new ComboBox<>();
    private final TextField cantidad = new TextField();
    private final TextArea observaciones = new TextArea();
    private final Label etiquetaCantidad = new Label("Cantidad distribuida");

    FormularioDistribucion(Ueb ueb, List<DestinoProducto> catalogo, RegistroDistribucion anterior) {
        this.ueb = ueb;
        this.catalogo = List.copyOf(catalogo);
        this.anterior = anterior;
        fecha.setEditable(false);
        fecha.setValue(anterior == null ? LocalDate.now() : anterior.fecha());
        producto.getItems().setAll(catalogo.stream().map(DestinoProducto::producto).distinct().toList());
        producto.setMaxWidth(Double.MAX_VALUE);
        destino.setMaxWidth(Double.MAX_VALUE);
        destino.setConverter(new StringConverter<>() {
            @Override public String toString(DestinoProducto item) { return item == null ? "" : item.destino(); }
            @Override public DestinoProducto fromString(String texto) { return null; }
        });
        producto.valueProperty().addListener((obs, previo, actual) -> actualizarDestinos());
        destino.valueProperty().addListener((obs, previo, actual) -> actualizarUnidad());
        if (anterior == null) {
            if (producto.getItems().size() == 1) producto.getSelectionModel().selectFirst();
            producto.setPromptText("Seleccione un producto");
            destino.setPromptText("Seleccione un destino");
        } else {
            producto.setValue(anterior.destino().producto());
            destino.setValue(anterior.destino());
            cantidad.setText(formatearCantidad(anterior.datos().cantidad()));
            observaciones.setText(anterior.datos().observaciones() == null ? "" : anterior.datos().observaciones());
        }
        observaciones.setPrefRowCount(3);
        observaciones.setWrapText(true);
        actualizarUnidad();
    }

    private void actualizarDestinos() {
        destino.setValue(null);
        destino.getItems().setAll(catalogo.stream().filter(d -> d.producto().equals(producto.getValue())).toList());
        actualizarUnidad();
    }

    private void actualizarUnidad() {
        String unidad = catalogo.stream().filter(d -> d.producto().equals(producto.getValue()))
                .map(DestinoProducto::unidad).findFirst().orElse("");
        if (anterior != null) unidad = anterior.destino().unidad();
        etiquetaCantidad.setText("Cantidad distribuida" + (unidad.isEmpty() ? "" : " (" + (unidad.equals("U") ? "unidades" : unidad) + ")"));
    }

    Optional<Entrada> mostrar(Window ventana, boolean lectura) {
        Dialog<Entrada> dialogo = new Dialog<>();
        dialogo.initOwner(ventana);
        dialogo.setResizable(true);
        DialogPane panel = dialogo.getDialogPane();
        panel.setMinWidth(560);
        panel.setPrefWidth(700);
        panel.getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        dialogo.setTitle(lectura ? "Detalle de distribución" : anterior == null ? "Nueva distribución" : "Editar distribución");
        dialogo.setHeaderText(ueb.codigo() + " — " + ueb.nombre());

        VBox contenido = new VBox(10);
        if (anterior != null) {
            Label estado = new Label("Versión " + anterior.version() + " · " + anterior.estado().descripcion());
            estado.getStyleClass().add("etiqueta");
            contenido.getChildren().add(estado);
        }
        contenido.getChildren().add(construirCampos(lectura));
        if (anterior != null) {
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
        ScrollPane scroll = new ScrollPane(contenido);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(360);
        scroll.setPrefViewportWidth(640);
        panel.setContent(scroll);
        if (lectura) {
            panel.getButtonTypes().add(ButtonType.CLOSE);
            configurarBoton(panel, ButtonType.CLOSE, "Cerrar");
        } else {
            panel.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            Button guardar = configurarBoton(panel, ButtonType.OK, "Guardar");
            configurarBoton(panel, ButtonType.CANCEL, "Cancelar");
            guardar.addEventFilter(ActionEvent.ACTION, evento -> {
                try {
                    Entrada entrada = leer();
                    DistribucionService.validarDatos(ueb, entrada.fecha(), entrada.destino(), entrada.datos(), catalogo);
                } catch (IllegalArgumentException fallo) {
                    evento.consume();
                    Dialogos.mostrarError(dialogo.getDialogPane().getScene().getWindow(), fallo.getMessage());
                    enfocarCampoIncorrecto();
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
        ColumnConstraints etiquetas = new ColumnConstraints(185, 210, 240);
        ColumnConstraints valores = new ColumnConstraints(220, 380, Double.MAX_VALUE);
        valores.setHgrow(Priority.ALWAYS);
        valores.setFillWidth(true);
        campos.getColumnConstraints().addAll(etiquetas, valores);
        // La fecha, el producto y el destino identifican el registro y no se modifican.
        if (anterior == null) {
            campos.addRow(0, new Label("Fecha"), fecha);
            campos.addRow(1, new Label("Producto"), producto);
            campos.addRow(2, new Label("Destino"), destino);
        } else {
            campos.addRow(0, new Label("Fecha"), soloLectura(anterior.fecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
            campos.addRow(1, new Label("Producto"), soloLectura(anterior.destino().producto()));
            campos.addRow(2, new Label("Destino"), soloLectura(anterior.destino().destino()));
        }
        campos.addRow(3, etiquetaCantidad, cantidad);
        campos.addRow(4, new Label("Observaciones (opcional)"), observaciones);
        if (lectura) {
            configurarSoloLectura(cantidad);
            configurarSoloLectura(observaciones);
        } else {
            Label ayuda = new Label("Introduzca el total distribuido a este destino durante la fecha seleccionada.");
            ayuda.setWrapText(true);
            ayuda.getStyleClass().add("secundario");
            campos.add(ayuda, 0, 5, 2, 1);
        }
        for (var componente : campos.getChildren()) {
            if (componente instanceof Label etiqueta) etiqueta.setWrapText(true);
        }
        return campos;
    }

    private TextField soloLectura(String valor) {
        TextField campo = new TextField(valor);
        configurarSoloLectura(campo);
        return campo;
    }

    private void configurarSoloLectura(TextInputControl campo) {
        campo.setEditable(false);
        campo.setStyle("-fx-text-fill: #65594F; -fx-opacity: 1;");
    }

    private Button configurarBoton(DialogPane panel, ButtonType tipo, String texto) {
        Button boton = (Button) panel.lookupButton(tipo);
        boton.setText(texto);
        boton.setMinWidth(100);
        return boton;
    }

    private Entrada leer() {
        if (fecha.getValue() == null || fecha.getValue().getYear() < 1 || fecha.getValue().getYear() > 9999)
            throw new IllegalArgumentException("Seleccione una fecha válida.");
        if (anterior == null) {
            String codigo = catalogo.stream().filter(d -> d.producto().equals(producto.getValue()))
                    .map(DestinoProducto::codigoProducto).findFirst().orElse(null);
            DistribucionService.validarSeleccion(ueb, codigo, destino.getValue(), catalogo);
        }
        if (cantidad.getText().isBlank()) throw new IllegalArgumentException("Introduzca la cantidad distribuida.");
        BigDecimal valor;
        try {
            String texto = cantidad.getText().strip().replace(',', '.');
            if (!texto.matches("[+-]?\\d+(\\.\\d+)?")) throw new NumberFormatException();
            valor = new BigDecimal(texto);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Introduzca una cantidad numérica sin separadores de miles.");
        }
        DatosDistribucion datos = new DatosDistribucion(valor,
                observaciones.getText().isBlank() ? null : observaciones.getText().strip());
        return new Entrada(fecha.getValue(), anterior == null ? destino.getValue() : anterior.destino(), datos);
    }

    private void enfocarCampoIncorrecto() {
        if (anterior == null) {
            if (fecha.getValue() == null || fecha.getValue().getYear() < 1 || fecha.getValue().getYear() > 9999) {
                fecha.requestFocus(); return;
            }
            if (producto.getValue() == null) { producto.requestFocus(); return; }
            if (destino.getValue() == null || !catalogo.contains(destino.getValue())
                    || !destino.getValue().producto().equals(producto.getValue())) { destino.requestFocus(); return; }
        }
        cantidad.requestFocus();
    }

    static String formatearCantidad(BigDecimal valor) {
        return valor == null ? "" : valor.stripTrailingZeros().toPlainString();
    }
}
