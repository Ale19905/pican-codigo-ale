package com.pican.util;

import javafx.scene.control.*;
import javafx.stage.Window;

/** Mensajes modales con el mismo estilo en todos los formularios. */
public final class Dialogos {
    private Dialogos() { }
    public static void mostrarError(Window propietario, String mensaje) {
        crear(propietario, Alert.AlertType.ERROR, "No se pudo continuar", mensaje, ButtonType.OK).showAndWait();
    }
    public static boolean confirmar(Window propietario, String titulo, String mensaje) {
        return crear(propietario, Alert.AlertType.CONFIRMATION, titulo, mensaje, ButtonType.OK, ButtonType.CANCEL)
                .showAndWait().orElse(ButtonType.CANCEL)==ButtonType.OK;
    }
    private static Alert crear(Window propietario, Alert.AlertType tipo, String titulo, String mensaje, ButtonType... botones) {
        Alert alerta=new Alert(tipo,mensaje,botones);
        if(propietario!=null) alerta.initOwner(propietario);
        alerta.setTitle(titulo); alerta.setHeaderText(null); alerta.setResizable(true);
        DialogPane panel=alerta.getDialogPane();
        panel.setPrefWidth(480);
        panel.getStylesheets().add(Dialogos.class.getResource("/css/pican.css").toExternalForm());
        for(ButtonType tipoBoton:botones) {
            Button boton=(Button)panel.lookupButton(tipoBoton);
            boton.setText(tipoBoton==ButtonType.CANCEL?"Cancelar":"Aceptar"); boton.setMinWidth(100);
        }
        return alerta;
    }
}
