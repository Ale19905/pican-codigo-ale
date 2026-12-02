package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.model.*;
import com.pican.security.Sesion;
import com.pican.service.DistribucionService;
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

/** Listado, filtros y acciones sobre los registros de la UEB activa. */
public final class DistribucionController {
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    @FXML private TableView<RegistroDistribucion> tabla;
    @FXML private TableColumn<RegistroDistribucion, LocalDate> colFecha;
    @FXML private TableColumn<RegistroDistribucion, String> colProducto, colDestino;
    @FXML private TableColumn<RegistroDistribucion, BigDecimal> colCantidad;
    @FXML private TableColumn<RegistroDistribucion, Integer> colVersion;
    @FXML private TableColumn<RegistroDistribucion, String> colEstado;
    @FXML private DatePicker desde, hasta;
    @FXML private ComboBox<String> filtroEstado;
    @FXML private Button nuevo, editar, detalle, historial;
    @FXML private Label unidad, cantidad, mensaje, motivo;
    private DistribucionService servicio;
    private Consumer<Boolean> bloquearVentana;
    private Ueb ueb;
    private List<RegistroDistribucion> registros = List.of();
    private List<DestinoProducto> destinos = List.of();

    public void preparar(Sesion sesion, Consumer<Boolean> bloquearVentana) {
        servicio = new DistribucionService(sesion);
        this.bloquearVentana = bloquearVentana;
        colFecha.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue().fecha()));
        colFecha.setCellFactory(columna -> new TableCell<>() {
            @Override protected void updateItem(LocalDate fecha, boolean vacia) {
                super.updateItem(fecha, vacia);
                setText(vacia || fecha == null ? null : fecha.format(FECHA));
            }
        });
        colProducto.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().destino().producto() + " (" + fila.getValue().destino().unidad() + ")"));
        colDestino.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().destino().destino()));
        colCantidad.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue().datos().cantidad()));
        colCantidad.setCellFactory(columna -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal valor, boolean vacia) {
                super.updateItem(valor, vacia);
                setText(vacia || valor == null ? null : FormularioDistribucion.formatearCantidad(valor));
            }
        });
        colEstado.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().estado().descripcion()));
        colVersion.setCellValueFactory(fila -> new ReadOnlyObjectWrapper<>(fila.getValue().version()));
        tabla.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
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

    private RegistroDistribucion seleccionado() { return tabla.getSelectionModel().getSelectedItem(); }

    private void actualizarBotones() {
        RegistroDistribucion registro = seleccionado();
        nuevo.setDisable(ueb == null || destinos.isEmpty());
        editar.setDisable(registro == null || !registro.editable());
        detalle.setDisable(registro == null);
        historial.setDisable(registro == null);
        editar.setText(registro != null && registro.estado() == EstadoRegistro.RECHAZADO ? "Corregir" : "Editar");
        motivo.setText(registro != null && registro.motivoRechazo() != null ? "Motivo del rechazo: " + registro.motivoRechazo() : "");
    }

    @FXML private void cargar() { recargar(null, "Registros actualizados."); }

    private void recargar(UUID id, String texto) {
        ejecutar(servicio::consultar, consulta -> {
            ueb = consulta.ueb();
            registros = consulta.registros();
            unidad.setText(ueb.codigo() + " — " + ueb.nombre());
            destinos = consulta.destinos();
            if (id != null) limpiarFiltros();
            filtrar();
            if (id != null) {
                tabla.getItems().stream().filter(p -> p.id().equals(id))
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
            cantidad.setText("0 registros");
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
        tabla.getItems().setAll(registros.stream()
                .filter(p -> inicio == null || !p.fecha().isBefore(inicio))
                .filter(p -> fin == null || !p.fecha().isAfter(fin))
                .filter(p -> estado == null || estado.equals("Todos") || estado.equals(p.estado().descripcion())).toList());
        if (id != null) tabla.getItems().stream().filter(p -> p.id().equals(id)).findFirst()
                .ifPresent(p -> tabla.getSelectionModel().select(p));
        cantidad.setText(tabla.getItems().size() + " registros");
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
        if (ueb == null || destinos.isEmpty()) return;
        new FormularioDistribucion(ueb, destinos, null).mostrar(tabla.getScene().getWindow(), false).ifPresent(entrada ->
                ejecutar(() -> servicio.crear(entrada.fecha(), entrada.destino(), entrada.datos()),
                        id -> recargar(id, "Distribución guardada. Pendiente de envío.")));
    }

    @FXML private void editar() {
        RegistroDistribucion registro = seleccionado();
        if (registro == null || !registro.editable()) return;
        new FormularioDistribucion(ueb, destinos, registro).mostrar(tabla.getScene().getWindow(), false).ifPresent(entrada ->
                ejecutar(() -> servicio.editar(registro, entrada.datos()),
                        id -> recargar(id, "Distribución actualizada. Pendiente de envío.")));
    }

    @FXML private void detalle() {
        RegistroDistribucion registro = seleccionado();
        if (registro != null) new FormularioDistribucion(ueb, destinos, registro).mostrar(tabla.getScene().getWindow(), true);
    }

    @FXML private void historial() {
        RegistroDistribucion registro = seleccionado();
        if (registro == null) return;
        ejecutar(() -> servicio.historial(registro.id()), versiones -> mostrarHistorial(registro, versiones));
    }

    private void mostrarHistorial(RegistroDistribucion registro, List<RegistroDistribucion> versiones) {
        Dialog<RegistroDistribucion> dialogo = new Dialog<>();
        dialogo.initOwner(tabla.getScene().getWindow());
        dialogo.setTitle("Historial de versiones");
        dialogo.setHeaderText("Distribución del " + registro.fecha().format(FECHA));
        ListView<RegistroDistribucion> lista = new ListView<>();
        lista.getItems().setAll(versiones);
        lista.setCellFactory(vista -> new ListCell<>() {
            @Override protected void updateItem(RegistroDistribucion item, boolean vacia) {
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
        dialogo.showAndWait().ifPresent(version -> new FormularioDistribucion(ueb, destinos, version).mostrar(tabla.getScene().getWindow(), true));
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
            if (error instanceof DistribucionService.DistribucionDuplicada duplicado) {
                Dialogos.mostrarError(tabla.getScene().getWindow(), duplicado.getMessage());
                recargar(duplicado.id(), "Registro existente.");
            } else { mensaje.setText(""); Dialogos.mostrarError(tabla.getScene().getWindow(), Tareas.mensaje(error)); }
        });
    }
}
