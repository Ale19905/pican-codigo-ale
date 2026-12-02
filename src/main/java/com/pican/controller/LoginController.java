package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.service.AutenticacionService;
import com.pican.config.ContextoConexion;
import com.pican.service.InstalacionService;
import javafx.fxml.FXML;
import javafx.scene.control.*;

public final class LoginController {
    @FXML private Label instalacion, mensaje;
    @FXML private TextField usuario;
    @FXML private PasswordField contrasena;
    @FXML private Button entrar, volver;
    private final AutenticacionService servicio = new AutenticacionService();

    @FXML private void initialize() {
        entrar.setDisable(true);
        volver.setDisable(true);
        Tareas.ejecutar(new InstalacionService()::consultar, resultado -> {
            volver.setDisable(false);
            if (resultado == null) { mensaje.setText("La instalación aún no está configurada."); return; }
            instalacion.setText(resultado.descripcion() + " · " + ContextoConexion.actual().baseDatos()); entrar.setDisable(false);
        }, error -> {
            volver.setDisable(false);
            { mensaje.setText(""); Dialogos.mostrarError(entrar.getScene().getWindow(), Tareas.mensaje(error)); }
        });
    }

    @FXML private void entrar() {
        if (entrar.isDisabled()) return;
        String cuenta = usuario.getText(), clave = contrasena.getText();
        entrar.setDisable(true); volver.setDisable(true); mensaje.setText("Comprobando credenciales…");
        Tareas.ejecutar(() -> servicio.iniciar(cuenta, clave), sesion -> {
            contrasena.clear(); Navegacion.abrir(entrar, "principal", sesion);
        }, error -> {
            contrasena.clear(); { mensaje.setText(""); Dialogos.mostrarError(entrar.getScene().getWindow(), Tareas.mensaje(error)); }
            entrar.setDisable(false); volver.setDisable(false);
        });
    }

    @FXML private void volver() { Navegacion.seleccionarInstalacion(volver); }
}
