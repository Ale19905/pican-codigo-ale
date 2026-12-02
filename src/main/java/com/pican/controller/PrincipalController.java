package com.pican.controller;

import com.pican.model.Rol;
import com.pican.config.ContextoConexion;
import com.pican.security.Sesion;
import com.pican.service.AutenticacionService;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.layout.Priority;
import java.io.IOException;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.List;

public final class PrincipalController {
    @FXML private Label instalacion, usuario, titulo, detalle;
    @FXML private VBox menu, contenido, panelDetalle;
    @FXML private Button salir, cambiar;
    private Sesion sesion;

    public void mostrarSesion(Sesion sesion) {
        this.sesion = sesion;
        instalacion.setText(sesion.instalacion().descripcion() + "\n" + ContextoConexion.actual().baseDatos());
        usuario.setText(sesion.nombre() + " · " + sesion.rol().descripcion());
        menu.getChildren().clear();
        agregarOpcion("Inicio");
        for (String opcion : opciones(sesion.rol())) agregarOpcion(opcion);
        mostrarInicio();
        marcarOpcion("Inicio");
    }

    private void agregarOpcion(String nombre) {
        Button boton = new Button(nombre);
        boton.setMaxWidth(Double.MAX_VALUE);
        boton.getStyleClass().add("boton-menu");
        boton.setOnAction(evento -> {
            marcarOpcion(nombre);
            if (nombre.equals("Inicio")) mostrarInicio();
            else if (nombre.equals("Usuarios") && sesion.rol() == Rol.ADMINISTRADOR) mostrarUsuarios();
            else if (nombre.equals("Partes de producción") && sesion.rol() == Rol.JEFE_UEB) mostrarProduccion();
            else if (nombre.equals("Distribución") && sesion.rol() == Rol.JEFE_UEB) mostrarDistribucion();
            else if (List.of("Exportar información", "Importar respuesta", "Importar y revisar", "Exportar respuestas").contains(nombre)) mostrarIntercambio(nombre);
            else if (sesion.rol() == Rol.ADMINISTRADOR && List.of("Configuración", "Historial de operaciones").contains(nombre)) mostrarAdministracion(nombre);
            else if (nombre.equals("Indicadores e informes")) mostrarInformes(false);
            else if (List.of("Unidades productivas", "Plan de destinos", "Metas productivas").contains(nombre)) mostrarPlanificacion(nombre);
            else {
                mostrarPanelDetalle();
                titulo.setText(nombre);
                detalle.setText("No se pudo abrir la sección seleccionada.");
            }
        });
        menu.getChildren().add(boton);
    }

    /** La sección activa no depende del foco, que puede cambiar durante una consulta. */
    private void marcarOpcion(String nombre) {
        for (var componente : menu.getChildren()) {
            if (componente instanceof Button boton) {
                boton.getStyleClass().remove("boton-menu-activo");
                if (boton.getText().equals(nombre)) boton.getStyleClass().add("boton-menu-activo");
            }
        }
    }

    private void mostrarInicio() {
        mostrarInformes(true);
    }

    private void mostrarInformes(boolean inicio) {
        InformesController controlador = new InformesController(sesion, this::bloquearVentana);
        VBox vista = controlador.vista(inicio);
        titulo.setText(inicio ? "Bienvenido, " + sesion.nombre() : "Indicadores e informes");
        contenido.getChildren().setAll(titulo, vista);
        VBox.setVgrow(vista, Priority.ALWAYS);
        controlador.cargar(inicio);
    }

    private List<String> opciones(Rol rol) {
        return switch (rol) {
            case JEFE_UEB -> List.of("Partes de producción", "Distribución", "Exportar información", "Importar respuesta", "Indicadores e informes");
            case ESPECIALISTA_ESTADISTICA -> List.of("Unidades productivas", "Importar y revisar", "Exportar respuestas", "Plan de destinos", "Metas productivas", "Indicadores e informes");
            case ESPECIALISTA_PRODUCCION -> List.of("Unidades productivas", "Plan de destinos", "Metas productivas", "Indicadores e informes");
            case ADMINISTRADOR -> List.of("Usuarios", "Configuración", "Historial de operaciones");
        };
    }

    private void mostrarPanelDetalle() {
        contenido.getChildren().setAll(titulo, panelDetalle);
    }

    private void mostrarUsuarios() {
        try {
            FXMLLoader cargador = new FXMLLoader(getClass().getResource("/fxml/admin/usuarios.fxml"));
            Parent vista = cargador.load();
            titulo.setText("Usuarios");
            contenido.getChildren().setAll(titulo, vista);
            VBox.setVgrow(vista, Priority.ALWAYS);
            UsuariosController controlador = cargador.getController();
            controlador.preparar(sesion, this::bloquearVentana);
        } catch (IOException error) {
            mostrarPanelDetalle();
            titulo.setText("Usuarios");
            detalle.setText("No se pudo abrir la gestión de usuarios.");
        }
    }

    private void mostrarProduccion() {
        try {
            FXMLLoader cargador = new FXMLLoader(getClass().getResource("/fxml/ueb/partes-produccion.fxml"));
            Parent vista = cargador.load();
            titulo.setText("Partes de producción");
            contenido.getChildren().setAll(titulo, vista);
            VBox.setVgrow(vista, Priority.ALWAYS);
            PartesProduccionController controlador = cargador.getController();
            controlador.preparar(sesion, this::bloquearVentana);
        } catch (IOException error) {
            mostrarPanelDetalle();
            titulo.setText("Partes de producción");
            detalle.setText("No se pudo abrir la gestión de partes de producción.");
        }
    }

    private void mostrarDistribucion() {
        try {
            FXMLLoader cargador = new FXMLLoader(getClass().getResource("/fxml/ueb/distribucion.fxml"));
            Parent vista = cargador.load();
            titulo.setText("Distribución");
            contenido.getChildren().setAll(titulo, vista);
            VBox.setVgrow(vista, Priority.ALWAYS);
            DistribucionController controlador = cargador.getController();
            controlador.preparar(sesion, this::bloquearVentana);
        } catch (IOException error) {
            mostrarPanelDetalle();
            titulo.setText("Distribución");
            detalle.setText("No se pudo abrir la gestión de distribución.");
        }
    }

    private void mostrarIntercambio(String nombre) {
        IntercambioController controlador = new IntercambioController(sesion, this::bloquearVentana);
        VBox vista = controlador.vista(nombre);
        titulo.setText(nombre);
        contenido.getChildren().setAll(titulo, vista);
        VBox.setVgrow(vista, Priority.ALWAYS);
        controlador.cargar(nombre);
    }

    private void mostrarPlanificacion(String nombre) {
        PlanificacionController controlador = new PlanificacionController(sesion, this::bloquearVentana);
        VBox vista = controlador.vista(nombre);
        titulo.setText(nombre);
        contenido.getChildren().setAll(titulo, vista);
        VBox.setVgrow(vista, Priority.ALWAYS);
        controlador.cargar(nombre);
    }

    private void mostrarAdministracion(String nombre) {
        AdministracionController controlador = new AdministracionController(sesion, this::bloquearVentana);
        VBox vista = controlador.vista(nombre);
        titulo.setText(nombre);
        contenido.getChildren().setAll(titulo, vista);
        VBox.setVgrow(vista, Priority.ALWAYS);
        controlador.cargar(nombre);
    }

    private void bloquearVentana(boolean bloqueada) {
        contenido.setDisable(bloqueada);
        menu.setDisable(bloqueada);
        salir.setDisable(bloqueada);
        cambiar.setDisable(bloqueada);
    }

    @FXML private void salir() {
        cerrarSesion(false);
    }

    @FXML private void cambiarInstalacion() {
        cerrarSesion(true);
    }

    private void cerrarSesion(boolean cambiarDeBase) {
        if (sesion == null || salir.isDisabled()) return;
        salir.setDisable(true);
        cambiar.setDisable(true);
        menu.setDisable(true);
        Sesion sesionActual = sesion;
        AutenticacionService servicio = new AutenticacionService();
        Tareas.ejecutar(() -> {
            servicio.cerrar(sesionActual);
            return null;
        }, resultado -> finalizarSalida(cambiarDeBase), error -> {
            new Alert(Alert.AlertType.WARNING,
                    "La sesión se cerrará, pero no se pudo registrar la salida en el historial.").showAndWait();
            finalizarSalida(cambiarDeBase);
        });
    }

    private void finalizarSalida(boolean cambiarDeBase) {
        sesion = null;
        if (cambiarDeBase) Navegacion.seleccionarInstalacion(salir);
        else Navegacion.abrir(salir, "login");
    }
}
