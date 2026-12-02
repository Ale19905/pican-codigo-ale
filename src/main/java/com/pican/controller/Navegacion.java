package com.pican.controller;

import com.pican.security.Sesion;
import com.pican.config.ContextoConexion;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import java.io.IOException;

final class Navegacion {
    private Navegacion() { }
    static void seleccionarInstalacion(Node origen) {
        abrir(origen, "selector-instalacion");
    }

    static void abrir(Node origen, String vista) { abrir(origen, vista, null); }
    static void abrir(Node origen, String vista, Sesion sesion) {
        // Una tarea de una pantalla anterior no debe cambiar la navegación actual.
        if (origen.getScene() == null) return;
        try {
            FXMLLoader cargador = new FXMLLoader(Navegacion.class.getResource("/fxml/common/" + vista + ".fxml"));
            Parent contenido = cargador.load();
            if (sesion != null) {
                PrincipalController controlador = cargador.getController();
                controlador.mostrarSesion(sesion);
            }
            origen.getScene().setRoot(contenido);
            if (vista.equals("selector-instalacion")) ContextoConexion.limpiar();
        } catch (IOException error) {
            new Alert(Alert.AlertType.ERROR, "No se pudo abrir la pantalla " + vista + ".").showAndWait();
        }
    }
}
