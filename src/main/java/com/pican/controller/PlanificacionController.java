package com.pican.controller;

import com.pican.model.*;
import com.pican.model.Planificacion.*;
import com.pican.security.Sesion;
import com.pican.service.PlanificacionService;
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
import java.math.BigDecimal;
import java.time.Year;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/** Vistas de planificación. Las consultas y escrituras se ejecutan fuera del hilo gráfico. */
final class PlanificacionController {
    private final Sesion sesion;
    private final PlanificacionService servicio;
    private final Consumer<Boolean> bloquear;
    private final VBox vista = new VBox(12);
    private final Label mensaje = new Label();
    private final Label resumen = new Label();
    private final TextField anio = new TextField(Integer.toString(Year.now().getValue()));
    private final ComboBox<Producto> producto = new ComboBox<>();
    private final TableView<DestinoPlan> tablaPlan = new TableView<>();
    private final TableView<Meta> tablaMetas = new TableView<>();
    private final TableView<Ueb> tablaUeb = new TableView<>();
    private final Button editar = new Button("Editar");
    private List<Municipio> municipios = List.of();
    private int anioCargado;
    private Producto productoCargado;

    PlanificacionController(Sesion sesion, Consumer<Boolean> bloquear) {
        this.sesion = sesion;
        this.servicio = new PlanificacionService(sesion);
        this.bloquear = bloquear;
        vista.setPadding(new Insets(16));
        vista.getStyleClass().add("panel");
        mensaje.getStyleClass().add("secundario");
        mensaje.setWrapText(true);
        resumen.setWrapText(true);
        resumen.getStyleClass().add("etiqueta");
        anio.setPrefColumnCount(5);
    }

    VBox vista(String opcion) {
        switch (opcion) {
            case "Unidades productivas" -> prepararUeb();
            case "Plan de destinos" -> prepararPlan();
            case "Metas productivas" -> prepararMetas();
            default -> throw new IllegalArgumentException("Opción no disponible.");
        }
        vista.getChildren().add(mensaje);
        return vista;
    }

    void cargar(String opcion) {
        switch (opcion) {
            case "Unidades productivas" -> cargarUeb();
            case "Plan de destinos" -> ejecutar(servicio::productos, productos -> {
                producto.getItems().setAll(productos);
                producto.getSelectionModel().selectFirst();
                cargarPlan();
            });
            case "Metas productivas" -> cargarMetas();
            default -> { }
        }
    }

    private boolean puedeEditar() { return sesion.rol() == Rol.ESPECIALISTA_PRODUCCION; }
    private Window ventana() { return vista.getScene().getWindow(); }
    private Button boton(String texto, Runnable accion) {
        Button boton = new Button(texto);
        boton.setOnAction(e -> accion.run());
        return boton;
    }
    private Label ayuda(String texto) {
        Label etiqueta = new Label(texto);
        etiqueta.setWrapText(true);
        return etiqueta;
    }
    private <T> TableColumn<T, String> columna(String titulo, Function<T, String> texto) {
        TableColumn<T, String> columna = new TableColumn<>(titulo);
        columna.setCellValueFactory(f -> new ReadOnlyStringWrapper(texto.apply(f.getValue())));
        return columna;
    }
    private <T> void prepararTabla(TableView<T> tabla) {
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabla.setPlaceholder(new Label("No hay información para mostrar."));
        VBox.setVgrow(tabla, Priority.ALWAYS);
    }
    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> exito) {
        bloquear.accept(true);
        mensaje.setText("Procesando…");
        Tareas.ejecutar(trabajo, resultado -> {
            bloquear.accept(false);
            mensaje.setText("");
            exito.accept(resultado);
        }, error -> {
            bloquear.accept(false);
            mensaje.setText("");
            Dialogos.mostrarError(ventana(), Tareas.mensaje(error));
        });
    }

    private void prepararUeb() {
        tablaUeb.getColumns().setAll(List.of(columna("Código", Ueb::codigo), columna("Nombre", Ueb::nombre),
                columna("Municipio", u -> nombreMunicipio(u.municipio())), columna("Naves", u -> "" + u.navesTotales()),
                columna("Capacidad", u -> "" + u.capacidadGallinas())));
        prepararTabla(tablaUeb);
        FlowPane acciones = new FlowPane(10, 8, boton("Actualizar", this::cargarUeb), boton("Ver ficha", this::verFicha));
        if (puedeEditar()) acciones.getChildren().addAll(boton("Nueva UEB", this::nuevaUeb), boton("Registrar ficha desde JSON", this::registrarJson));
        vista.getChildren().addAll(ayuda("Infraestructura inicial de las unidades registradas. La ficha debe coincidir con la de su instalación local."), acciones, tablaUeb, resumen,
                boton("Referencias del Programa Avícola", this::mostrarReferencias));
    }
    private void cargarUeb() {
        ejecutar(servicio::infraestructura, datos -> {
            municipios = datos.municipios();
            tablaUeb.getItems().setAll(datos.unidades());
            List<Ueb> lista = datos.unidades();
            resumen.setText("UEB: " + lista.size() + " · Naves: " + sumar(lista, Ueb::navesTotales)
                    + " · Naves de ponedoras: " + sumar(lista, Ueb::navesPonedoras)
                    + " · Capacidad: " + sumar(lista, Ueb::capacidadGallinas)
                    + "\nBombeo: " + sumar(lista, Ueb::equiposBombeo) + " · Tractores: " + sumar(lista, Ueb::tractores)
                    + " · Camiones: " + sumar(lista, Ueb::camiones));
        });
    }
    private long sumar(List<Ueb> lista, ToLongFunction<Ueb> campo) { return lista.stream().mapToLong(campo).sum(); }
    private String nombreMunicipio(String codigo) {
        return municipios.stream().filter(m -> m.codigo().equals(codigo)).map(Municipio::nombre).findFirst().orElse(codigo);
    }
    private void verFicha() {
        Ueb ueb = tablaUeb.getSelectionModel().getSelectedItem();
        if (ueb == null) { Dialogos.mostrarError(ventana(), "Seleccione una UEB."); return; }
        new FormularioUeb(municipios, ueb).mostrar(ventana());
    }
    private void nuevaUeb() {
        new FormularioUeb(municipios, null).mostrar(ventana()).ifPresent(ueb -> {
            Ueb existente = tablaUeb.getItems().stream().filter(u -> u.codigo().equals(ueb.codigo())).findFirst().orElse(null);
            if (existente != null) {
                tablaUeb.getSelectionModel().select(existente);
                Dialogos.mostrarError(ventana(), "Ya existe una UEB con ese código. Consulte su ficha en el listado.");
                return;
            }
            ejecutar(() -> { servicio.registrarUeb(ueb); return null; }, nada -> cargarUeb());
        });
    }
    private void registrarJson() {
        FileChooser selector = new FileChooser();
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivos JSON", "*.json"));
        File archivo = selector.showOpenDialog(ventana());
        if (archivo == null) return;
        ejecutar(() -> ArchivosJson.leer(archivo.toPath(), "DATOS"), datos -> {
            Ueb ueb = datos.ueb();
            if (Dialogos.confirmar(ventana(), "Registrar UEB", "¿Registrar la ficha de " + ueb.codigo() + " — " + ueb.nombre()
                    + "?\nMunicipio: " + nombreMunicipio(ueb.municipio()) + "\nNaves: " + ueb.navesTotales()
                    + "\nCapacidad: " + ueb.capacidadGallinas() + "\nNo se importarán los partes todavía.")) {
                IntercambioService intercambio = new IntercambioService(sesion);
                ejecutar(() -> { intercambio.registrarFicha(datos); return null; }, nada -> cargarUeb());
            }
        });
    }

    private void prepararPlan() {
        producto.setPrefWidth(180);
        tablaPlan.getColumns().setAll(List.of(columna("Destino", f -> f.destino().destino()),
                columna("Cantidad planificada", f -> cantidad(f.cantidad())), columna("Unidad", f -> unidad(f.destino().unidad())),
                columna("Origen", f -> origen(f.origen())), columna("Observaciones", f -> texto(f.observaciones()))));
        prepararTabla(tablaPlan);
        editar.setText("Editar plan anual");
        editar.setDisable(true);
        editar.setOnAction(e -> editarPlan());
        anio.textProperty().addListener((o, a, b) -> invalidarPlan());
        producto.valueProperty().addListener((o, a, b) -> invalidarPlan());
        FlowPane filtros = new FlowPane(10, 8, new Label("Año"), anio, new Label("Producto"), producto, boton("Consultar", this::cargarPlan));
        if (puedeEditar()) filtros.getChildren().add(editar);
        vista.getChildren().addAll(ayuda("Plan anual global de PICAN por producto y destino. Las cantidades se expresan en unidades o kg."), filtros, tablaPlan, resumen,
                boton("Referencias del Programa Avícola", this::mostrarReferencias));
    }
    private void invalidarPlan() {
        editar.setDisable(true); tablaPlan.getItems().clear(); resumen.setText("Seleccione el año y producto y pulse Consultar.");
    }
    private int leerAnio() {
        try {
            String valor = anio.getText().strip();
            if (!valor.matches("[0-9]{4}")) throw new NumberFormatException();
            int numero = Integer.parseInt(valor);
            PlanificacionService.validarAnio(numero);
            return numero;
        } catch (NumberFormatException e) { throw new IllegalArgumentException("Introduzca un año de cuatro dígitos."); }
    }
    private void cargarPlan() {
        try {
            int seleccionado = leerAnio();
            Producto elegido = producto.getValue();
            if (elegido == null) throw new IllegalArgumentException("Seleccione un producto.");
            ejecutar(() -> servicio.plan(seleccionado, elegido.codigo()), filas -> {
                anioCargado = seleccionado; productoCargado = elegido;
                tablaPlan.getItems().setAll(filas);
                long sinPlan = filas.stream().filter(f -> f.cantidad() == null).count();
                BigDecimal total = filas.stream().map(DestinoPlan::cantidad).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
                resumen.setText("Año " + seleccionado + " · Total registrado: " + conUnidad(total, elegido.unidad())
                        + (sinPlan > 0 ? " · Destinos sin plan: " + sinPlan : ""));
                editar.setDisable(filas.isEmpty());
            });
        } catch (IllegalArgumentException error) { Dialogos.mostrarError(ventana(), error.getMessage()); }
    }
    private void editarPlan() {
        int seleccionado = anioCargado;
        Producto elegido = productoCargado;
        List<DestinoPlan> anteriores = List.copyOf(tablaPlan.getItems());
        new FormularioPlan(seleccionado, elegido, anteriores).mostrar(ventana()).ifPresent(nuevos -> ejecutar(() -> {
            servicio.guardarPlan(seleccionado, elegido.codigo(), anteriores, nuevos); return null;
        }, nada -> cargarPlan()));
    }

    private void prepararMetas() {
        // La meta 2030 precargada es visible al abrir el módulo.
        anio.setText("2030");
        tablaMetas.getColumns().setAll(List.of(columna("Producto", m -> m.producto().nombre()),
                columna("Base 2019", m -> conUnidad(m.base2019(), m.producto().unidad())),
                columna("Meta anual", m -> conUnidad(m.valor(), m.producto().unidad())),
                columna("Incremento", m -> porcentaje(PlanificacionService.incremento(m.valor(), m.base2019()))),
                columna("Origen", m -> origen(m.origen()))));
        prepararTabla(tablaMetas);
        editar.setText(puedeEditar() ? "Registrar / editar meta" : "Ver detalle");
        editar.setDisable(true);
        editar.setOnAction(e -> editarMeta());
        anio.textProperty().addListener((o, a, b) -> { editar.setDisable(true); tablaMetas.getItems().clear(); resumen.setText("Pulse Consultar."); });
        tablaMetas.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> editar.setDisable(b == null));
        FlowPane filtros = new FlowPane(10, 8, new Label("Año"), anio, boton("Consultar", this::cargarMetas));
        filtros.getChildren().add(editar);
        vista.getChildren().addAll(ayuda("Metas globales anuales. El incremento se calcula respecto a la producción histórica de 2019."), filtros, tablaMetas, resumen,
                boton("Referencias del Programa Avícola", this::mostrarReferencias));
    }
    private void cargarMetas() {
        try {
            int seleccionado = leerAnio();
            ejecutar(() -> servicio.metas(seleccionado), filas -> {
                anioCargado = seleccionado;
                tablaMetas.getItems().setAll(filas);
                tablaMetas.getSelectionModel().clearSelection();
                resumen.setText("Año " + seleccionado + " · Seleccione un producto para consultar su meta y observaciones.");
            });
        } catch (IllegalArgumentException error) { Dialogos.mostrarError(ventana(), error.getMessage()); }
    }
    private void editarMeta() {
        Meta meta = tablaMetas.getSelectionModel().getSelectedItem();
        if (meta == null) return;
        int seleccionado = anioCargado;
        new FormularioMeta(seleccionado, meta).mostrar(ventana(), !puedeEditar()).ifPresent(nueva -> ejecutar(() -> {
            servicio.guardarMeta(seleccionado, meta, nueva.valor(), nueva.observaciones()); return null;
        }, nada -> cargarMetas()));
    }

    private void mostrarReferencias() {
        ejecutar(servicio::referencias, filas -> new ReferenciasPlanificacion(filas).mostrar(ventana()));
    }
    static String cantidad(BigDecimal valor) { return valor == null ? "Sin registrar" : valor.stripTrailingZeros().toPlainString(); }
    static String conUnidad(BigDecimal valor, String unidad) {
        if (valor == null) return "Sin registrar";
        // El dato original sigue en kg; la conversión es solo visual.
        return "kg".equals(unidad) ? cantidad(valor) + " kg (" + cantidad(valor.movePointLeft(3)) + " t)" : cantidad(valor) + " u";
    }
    static String unidad(String valor) { return "U".equals(valor) ? "unidades" : valor; }
    static String porcentaje(BigDecimal valor) { return valor == null ? "—" : cantidad(valor) + " %"; }
    static String texto(String valor) { return valor == null ? "" : valor; }
    static String origen(String valor) { return valor == null ? "—" : "PROGRAMA_AVICOLA".equals(valor) ? "Programa Avícola" : "Manual"; }
}
