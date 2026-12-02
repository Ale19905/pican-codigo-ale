package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.model.*;
import com.pican.service.InstalacionService;
import javafx.fxml.FXML;
import com.pican.config.ContextoConexion;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

public final class ConfiguracionInicialController {
    @FXML private ComboBox<Modalidad> modalidad;
    @FXML private ComboBox<Municipio> municipio;
    @FXML private VBox datosUeb;
    @FXML private TextField codigo, nombreUeb, naves, ponedoras, capacidad, bombeo, tractores, camiones;
    @FXML private CheckBox huevos, carne;
    @FXML private TextField nombreAdmin, usuario;
    @FXML private PasswordField contrasena, confirmacion;
    @FXML private Label mensaje, baseSeleccionada;
    @FXML private Button guardar, volver;
    private final InstalacionService servicio = new InstalacionService();

    @FXML private void initialize() {
        modalidad.getItems().setAll(Modalidad.CENTRAL, Modalidad.UEB);
        String base = ContextoConexion.actual().baseDatos();
        baseSeleccionada.setText("Base de datos: " + base);
        modalidad.setValue(base.startsWith("pican_ueb_") ? Modalidad.UEB : Modalidad.CENTRAL);
        modalidad.valueProperty().addListener((obs, anterior, actual) -> mostrarDatosUeb());
        mostrarDatosUeb();
        guardar.setDisable(true);
        volver.setDisable(true);
        Tareas.ejecutar(servicio::municipios, datos -> {
            municipio.getItems().setAll(datos);
            guardar.setDisable(false);
            volver.setDisable(false);
        }, error -> {
            volver.setDisable(false);
            { mensaje.setText(""); Dialogos.mostrarError(guardar.getScene().getWindow(), Tareas.mensaje(error)); }
        });
    }

    private void mostrarDatosUeb() {
        boolean esUeb = modalidad.getValue() == Modalidad.UEB;
        datosUeb.setVisible(esUeb);
        datosUeb.setManaged(esUeb);
    }

    @FXML private void guardar() {
        try {
            if (!contrasena.getText().equals(confirmacion.getText()))
                throw new IllegalArgumentException("Las contraseñas no coinciden.");
            Modalidad seleccion = modalidad.getValue();
            Ueb unidad = seleccion == Modalidad.UEB ? leerUeb() : null;
            String nombre = nombreAdmin.getText(), cuenta = usuario.getText(), clave = contrasena.getText();
            guardar.setDisable(true);
            volver.setDisable(true);
            mensaje.setText("Guardando configuración…");
            Tareas.ejecutar(() -> { servicio.configurar(seleccion, unidad, nombre, cuenta, clave); return null; },
                    resultado -> Navegacion.abrir(guardar, "login"), error -> {
                        guardar.setDisable(false); volver.setDisable(false); { mensaje.setText(""); Dialogos.mostrarError(guardar.getScene().getWindow(), Tareas.mensaje(error)); }
                    });
        } catch (IllegalArgumentException error) { Dialogos.mostrarError(guardar.getScene().getWindow(), error.getMessage()); }
    }

    private Ueb leerUeb() {
        if (municipio.getValue() == null) throw new IllegalArgumentException("Seleccione un municipio.");
        return new Ueb(codigo.getText().strip(), nombreUeb.getText().strip(), municipio.getValue().codigo(),
                huevos.isSelected(), carne.isSelected(), entero(naves), entero(ponedoras), entero(capacidad),
                entero(bombeo), entero(tractores), entero(camiones));
    }

    private int entero(TextField campo) {
        try { return Integer.parseInt(campo.getText().strip()); }
        catch (NumberFormatException error) { throw new IllegalArgumentException("La infraestructura requiere números enteros válidos."); }
    }

    @FXML private void volver() { Navegacion.seleccionarInstalacion(volver); }
}
