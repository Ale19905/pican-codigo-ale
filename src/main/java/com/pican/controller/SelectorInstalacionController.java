package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.config.CatalogoConexiones;
import com.pican.config.ContextoConexion;
import com.pican.config.PerfilConexion;
import com.pican.service.DiagnosticoService;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Selecciona una base existente y administra la lista de conexiones locales. */
public final class SelectorInstalacionController {
    @FXML private ListView<PerfilConexion> lista;
    @FXML private Button continuar, agregar, editar, quitar, recargar;
    @FXML private Label mensaje;
    @FXML private ProgressIndicator progreso;

    private final CatalogoConexiones catalogo = new CatalogoConexiones();
    private boolean ocupado;
    private boolean cargado;

    @FXML private void initialize() {
        lista.getSelectionModel().selectedItemProperty().addListener(
                (observable, anterior, actual) -> actualizarBotones());
        recargar();
    }

    /** Solo en el arranque: una instalación individual no requiere selección manual. */
    public void iniciarAutomaticamente() {
        if (lista.getItems().size() == 1) continuar();
    }

    @FXML private void recargar() {
        try {
            lista.getItems().setAll(catalogo.cargar());
            lista.getSelectionModel().selectFirst();
            cargado = true;
            mensaje.setText("Seleccione una instalación para continuar.");
        } catch (IOException | IllegalArgumentException error) {
            lista.getItems().clear();
            cargado = false;
            mensaje.setText("Revise configuracion.properties e instalaciones.properties y pulse Recargar.");
        }
        actualizarBotones();
    }

    @FXML private void continuar() {
        PerfilConexion perfil = seleccionado();
        if (perfil == null || ocupado) return;
        ocupado = true;
        actualizarBotones();
        mensaje.setText("Comprobando " + perfil.baseDatos() + "…");

        // La comprobación usa el perfil explícito, no la conexión de la sesión anterior.
        DiagnosticoService diagnostico = new DiagnosticoService(perfil);
        Tareas.ejecutar(diagnostico::comprobar, resultado -> {
            ContextoConexion.seleccionar(perfil);
            ocupado = false;
            actualizarBotones();
            if (!resultado.basePreparada()) {
                Navegacion.abrir(continuar, "inicio");
            } else if ("Sin configurar".equals(resultado.modalidad())) {
                Navegacion.abrir(continuar, "configuracion-inicial");
            } else {
                Navegacion.abrir(continuar, "login");
            }
        }, error -> {
            // El diagnóstico muestra la causa y permite volver al selector.
            ContextoConexion.seleccionar(perfil);
            ocupado = false;
            actualizarBotones();
            Navegacion.abrir(continuar, "inicio");
        });
    }

    @FXML private void agregar() {
        editarPerfil(null).ifPresent(perfil -> {
            List<PerfilConexion> nuevos = new ArrayList<>(lista.getItems());
            nuevos.add(perfil);
            guardar(nuevos, perfil);
        });
    }

    @FXML private void editar() {
        PerfilConexion anterior = seleccionado();
        if (anterior == null) return;
        editarPerfil(anterior).ifPresent(perfil -> {
            List<PerfilConexion> nuevos = new ArrayList<>(lista.getItems());
            nuevos.set(nuevos.indexOf(anterior), perfil);
            guardar(nuevos, perfil);
        });
    }

    @FXML private void quitar() {
        PerfilConexion perfil = seleccionado();
        if (perfil == null || lista.getItems().size() <= 1) return;
        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION,
                "¿Quitar " + perfil.nombre() + " de la lista? No se borrará su base de datos.",
                ButtonType.OK, ButtonType.CANCEL);
        confirmacion.initOwner(lista.getScene().getWindow());
        if (confirmacion.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        List<PerfilConexion> nuevos = new ArrayList<>(lista.getItems());
        nuevos.remove(perfil);
        guardar(nuevos, nuevos.getFirst());
    }

    private Optional<PerfilConexion> editarPerfil(PerfilConexion anterior) {
        Dialog<PerfilConexion> dialogo = new Dialog<>();
        dialogo.initOwner(lista.getScene().getWindow());
        dialogo.setTitle(anterior == null ? "Agregar conexión" : "Editar conexión");
        TextField nombre = new TextField(anterior == null ? "" : anterior.nombre());
        TextField base = new TextField(anterior == null ? "" : anterior.baseDatos());
        nombre.setPromptText("Ej.: UEB Briones I");
        base.setPromptText("Ej.: pican_ueb_03");
        Label nota = new Label("Use una base ya preparada en el servidor PostgreSQL local.");
        nota.setWrapText(true);
        VBox contenido = new VBox(10, nota, new Label("Nombre visible"), nombre,
                new Label("Base de datos"), base);
        dialogo.getDialogPane().setContent(contenido);
        dialogo.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        dialogo.getDialogPane().getStylesheets().add(
                getClass().getResource("/css/pican.css").toExternalForm());
        dialogo.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, evento -> {
            try {
                PerfilConexion perfil = new PerfilConexion(nombre.getText(), base.getText());
                boolean repetido = lista.getItems().stream().anyMatch(p ->
                        !p.equals(anterior) && p.baseDatos().equals(perfil.baseDatos()));
                if (repetido) throw new IllegalArgumentException("Esa base ya está en la lista.");
            } catch (IllegalArgumentException invalido) {
                evento.consume();
                Dialogos.mostrarError(dialogo.getDialogPane().getScene().getWindow(), invalido.getMessage());
            }
        });
        dialogo.setResultConverter(boton -> boton == ButtonType.OK
                ? new PerfilConexion(nombre.getText(), base.getText()) : null);
        return dialogo.showAndWait();
    }

    private void guardar(List<PerfilConexion> perfiles, PerfilConexion seleccion) {
        try {
            catalogo.guardar(perfiles);
            lista.getItems().setAll(perfiles);
            lista.getSelectionModel().select(seleccion);
            mensaje.setText("Lista de conexiones guardada. No se modificaron las bases de datos.");
        } catch (IOException error) {
            Dialogos.mostrarError(lista.getScene().getWindow(), "No se pudo guardar instalaciones.properties. Revise los permisos de la carpeta.");
        } catch (IllegalArgumentException error) {
            Dialogos.mostrarError(lista.getScene().getWindow(), error.getMessage());
        }
        actualizarBotones();
    }

    private PerfilConexion seleccionado() {
        return lista.getSelectionModel().getSelectedItem();
    }

    private void actualizarBotones() {
        boolean sinSeleccion = seleccionado() == null;
        lista.setDisable(ocupado);
        continuar.setDisable(ocupado || sinSeleccion);
        agregar.setDisable(ocupado || !cargado);
        editar.setDisable(ocupado || sinSeleccion);
        quitar.setDisable(ocupado || sinSeleccion || lista.getItems().size() <= 1);
        recargar.setDisable(ocupado);
        progreso.setVisible(ocupado);
        progreso.setManaged(ocupado);
    }
}
