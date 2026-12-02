package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.model.*;
import com.pican.security.Sesion;
import com.pican.service.ProduccionService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Listado, filtros y acciones sobre los partes de la UEB activa. */
public final class PartesProduccionController {
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    @FXML private TableView<ParteDiario> tabla;
    @FXML private TableColumn<ParteDiario, LocalDate> colFecha;
    @FXML private TableColumn<ParteDiario, Long> colHuevos;
    @FXML private TableColumn<ParteDiario, BigDecimal> colCarne;
    @FXML private TableColumn<ParteDiario, Integer> colVersion;
    @FXML private TableColumn<ParteDiario, String> colEstado;
    @FXML private DatePicker desde, hasta;
    @FXML private ComboBox<String> filtroEstado;
    @FXML private Button nuevo, editar, detalle, historial;
    @FXML private Label unidad, cantidad, mensaje, motivo;
    private ProduccionService servicio;
    private Consumer<Boolean> bloquearVentana;
    private Ueb ueb;
    private List<ParteDiario> partes = List.of();

    public void preparar(Sesion sesion, Consumer<Boolean> bloquearVentana) {
        servicio = new ProduccionService(sesion);
        this.bloquearVentana = bloquearVentana;
        colFecha.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue().fecha()));
        colFecha.setCellFactory(columna -> new TableCell<>() {
            @Override protected void updateItem(LocalDate fecha, boolean vacia) {
                super.updateItem(fecha, vacia);
                setText(vacia || fecha == null ? null : fecha.format(FECHA));
            }
        });
        colHuevos.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue().datos().huevosProducidos()));
        colCarne.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue().datos().carneKg()));
        colEstado.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().estado().descripcion()));
        colVersion.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue().version()));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        filtroEstado.getItems().add("Todos");
        for (EstadoRegistro estado : EstadoRegistro.values()) {
            if (estado != EstadoRegistro.PENDIENTE_REVISION) filtroEstado.getItems().add(estado.descripcion());
        }
        filtroEstado.setValue("Todos");
        filtroEstado.valueProperty().addListener((obs, anterior, actual) -> filtrar());
        desde.valueProperty().addListener((obs, anterior, actual) -> filtrar());
        hasta.valueProperty().addListener((obs, anterior, actual) -> filtrar());
        tabla.getSelectionModel().selectedItemProperty().addListener((obs, anterior, actual) -> actualizarBotones());
        actualizarBotones();
        cargar();
    }

    private ParteDiario seleccionado() { return tabla.getSelectionModel().getSelectedItem(); }

    private void actualizarBotones() {
        ParteDiario parte = seleccionado();
        nuevo.setDisable(ueb == null);
        editar.setDisable(parte == null || !parte.editable());
        detalle.setDisable(parte == null);
        historial.setDisable(parte == null);
        editar.setText(parte != null && parte.estado() == EstadoRegistro.RECHAZADO ? "Corregir" : "Editar");
        motivo.setText(parte != null && parte.motivoRechazo() != null ? "Motivo del rechazo: " + parte.motivoRechazo() : "");
    }

    @FXML private void cargar() { recargar(null, null, "Partes actualizados."); }

    private void recargar(UUID id, LocalDate fecha, String texto) {
        ejecutar(servicio::consultar, consulta -> {
            ueb = consulta.ueb();
            partes = consulta.partes();
            unidad.setText(ueb.codigo() + " — " + ueb.nombre());
            colHuevos.setVisible(ueb.produceHuevos());
            colCarne.setVisible(ueb.produceCarne());
            if (id != null || fecha != null) limpiarFiltros();
            filtrar();
            if (id != null || fecha != null) {
                tabla.getItems().stream().filter(p -> id != null ? p.id().equals(id) : p.fecha().equals(fecha))
                        .findFirst().ifPresent(p -> { tabla.getSelectionModel().select(p); tabla.scrollTo(p); });
            }
            actualizarBotones();
            mensaje.setText(texto);
        });
    }

    private boolean rangoInvalido;

    @FXML private void filtrar() {
        LocalDate inicio = desde.getValue();
        LocalDate fin = hasta.getValue();
        if (inicio != null && fin != null && inicio.isAfter(fin)) {
            tabla.getItems().clear();
            cantidad.setText("0 partes");
            if (!rangoInvalido && tabla.getScene() != null) {
                rangoInvalido = true;
                Dialogos.mostrarError(tabla.getScene().getWindow(), "La fecha inicial no puede ser posterior a la final.");
            }
            mensaje.setText("Corrija el intervalo de fechas.");
            actualizarBotones();
            return;
        }
        rangoInvalido = false;
        String estado = filtroEstado.getValue();
        UUID id = seleccionado() == null ? null : seleccionado().id();
        tabla.getItems().setAll(partes.stream()
                .filter(p -> inicio == null || !p.fecha().isBefore(inicio))
                .filter(p -> fin == null || !p.fecha().isAfter(fin))
                .filter(p -> estado == null || estado.equals("Todos") || estado.equals(p.estado().descripcion())).toList());
        if (id != null) tabla.getItems().stream().filter(p -> p.id().equals(id)).findFirst()
                .ifPresent(p -> tabla.getSelectionModel().select(p));
        cantidad.setText(tabla.getItems().size() + " partes");
        mensaje.setText("");
        actualizarBotones();
    }

    @FXML private void limpiarFiltros() {
        desde.setValue(null);
        hasta.setValue(null);
        filtroEstado.setValue("Todos");
        filtrar();
    }

    @FXML private void crear() {
        if (ueb == null) return;
        new FormularioParte(ueb, null).mostrar(tabla.getScene().getWindow(), false).ifPresent(entrada ->
                ejecutar(() -> servicio.crear(entrada.fecha(), entrada.datos()),
                        id -> recargar(id, null, "Parte guardado. Pendiente de envío.")));
    }

    @FXML private void editar() {
        ParteDiario parte = seleccionado();
        if (parte == null || !parte.editable()) return;
        new FormularioParte(ueb, parte).mostrar(tabla.getScene().getWindow(), false).ifPresent(entrada ->
                ejecutar(() -> servicio.editar(parte, entrada.datos()),
                        id -> recargar(id, null, "Parte actualizado. Pendiente de envío.")));
    }

    @FXML private void detalle() {
        ParteDiario parte = seleccionado();
        if (parte != null) new FormularioParte(ueb, parte).mostrar(tabla.getScene().getWindow(), true);
    }

    @FXML private void historial() {
        ParteDiario parte = seleccionado();
        if (parte == null) return;
        ejecutar(() -> servicio.historial(parte.id()), versiones -> mostrarHistorial(parte, versiones));
    }

    private void mostrarHistorial(ParteDiario parte, List<ParteDiario> versiones) {
        Dialog<ParteDiario> dialogo = new Dialog<>();
        dialogo.initOwner(tabla.getScene().getWindow());
        dialogo.setTitle("Historial de versiones");
        dialogo.setHeaderText("Parte del " + parte.fecha().format(FECHA));
        ListView<ParteDiario> lista = new ListView<>();
        lista.getItems().setAll(versiones);
        lista.setCellFactory(vista -> new ListCell<>() {
            @Override protected void updateItem(ParteDiario item, boolean vacia) {
                super.updateItem(item, vacia);
                setText(vacia || item == null ? null : "Versión " + item.version() + " — " + item.estado().descripcion());
            }
        });
        lista.getSelectionModel().selectFirst();
        lista.setPrefHeight(180);
        VBox contenido = new VBox(8, new Label("Seleccione una versión para consultar sus datos."), lista);
        VBox.setVgrow(lista, Priority.ALWAYS);
        dialogo.getDialogPane().setContent(contenido);
        dialogo.getDialogPane().getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        ((Button) dialogo.getDialogPane().lookupButton(ButtonType.OK)).setText("Ver detalle");
        ((Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cerrar");
        dialogo.setResultConverter(boton -> boton == ButtonType.OK ? lista.getSelectionModel().getSelectedItem() : null);
        dialogo.showAndWait().ifPresent(version -> new FormularioParte(ueb, version).mostrar(tabla.getScene().getWindow(), true));
        mensaje.setText("");
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> exito) {
        bloquearVentana.accept(true);
        mensaje.setText("Procesando...");
        Tareas.ejecutar(trabajo, resultado -> {
            bloquearVentana.accept(false);
            exito.accept(resultado);
        }, error -> {
            bloquearVentana.accept(false);
            if (error instanceof ProduccionService.ParteDuplicado duplicado) {
                Dialogos.mostrarError(tabla.getScene().getWindow(), duplicado.getMessage());
                recargar(null, duplicado.fecha(), "Registro existente.");
            } else { mensaje.setText(""); Dialogos.mostrarError(tabla.getScene().getWindow(), Tareas.mensaje(error)); }
        });
    }
}
