package com.pican;

import javafx.application.Application;
import com.pican.controller.SelectorInstalacionController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;

/** Crea la ventana y carga la vista inicial. */
public class App extends Application {
    @Override
    public void start(Stage ventana) throws IOException {
        FXMLLoader cargador = new FXMLLoader(
                App.class.getResource("/fxml/common/selector-instalacion.fxml"));
        Scene escena = new Scene(cargador.load(), 900, 620);
        escena.getStylesheets().add(
                App.class.getResource("/css/pican.css").toExternalForm());

        ventana.setTitle("PICAN | Sistema de Gestión de Información Operativa");
        ventana.getIcons().add(new Image(
                App.class.getResource("/images/icono-pican.png").toExternalForm()));
        ventana.setMinWidth(720);
        ventana.setMinHeight(560);
        ventana.setScene(escena);
        ventana.show();
        SelectorInstalacionController controlador = cargador.getController();
        controlador.iniciarAutomaticamente();
    }
}
