package com.pican.controller;

import com.pican.util.Dialogos;

import com.pican.model.Rol;
import com.pican.model.Usuario;
import com.pican.security.Sesion;
import com.pican.service.UsuarioService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.util.StringConverter;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Presentación del módulo de usuarios. Las reglas y consultas están en el servicio. */
public final class UsuariosController {
    @FXML private TableView<Usuario> tabla;
    @FXML private TableColumn<Usuario, String> colNombre, colUsuario, colRol, colEstado;
    @FXML private Button editar, contrasena, estado;
    @FXML private Label cantidad, mensaje;
    private UsuarioService servicio;
    private Sesion sesion;
    private Consumer<Boolean> bloquearVentana;

    public void preparar(Sesion sesion, Consumer<Boolean> bloquearVentana) {
        this.sesion = sesion;
        this.bloquearVentana = bloquearVentana;
        servicio = new UsuarioService(sesion);
        colNombre.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().nombre()));
        colUsuario.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().nombreUsuario()));
        colRol.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().rol().descripcion()));
        colEstado.setCellValueFactory(fila -> new ReadOnlyStringWrapper(fila.getValue().activo() ? "Activo" : "Inactivo"));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabla.getSelectionModel().selectedItemProperty().addListener((obs, antes, ahora) -> actualizarBotones());
        actualizarBotones();
        cargar();
    }

    private Usuario seleccionado() { return tabla.getSelectionModel().getSelectedItem(); }

    private void actualizarBotones() {
        Usuario usuario = seleccionado();
        editar.setDisable(usuario == null);
        contrasena.setDisable(usuario == null);
        estado.setDisable(usuario == null || usuario.id().equals(sesion.idUsuario()));
        estado.setText(usuario != null && !usuario.activo() ? "Activar" : "Desactivar");
    }

    @FXML private void cargar() { recargar("Usuarios actualizados."); }

    private void recargar(String texto) {
        ejecutar(servicio::listar, usuarios -> {
            UUID id = seleccionado() == null ? null : seleccionado().id();
            tabla.getItems().setAll(usuarios);
            if (id != null) usuarios.stream().filter(u -> u.id().equals(id)).findFirst()
                    .ifPresent(u -> tabla.getSelectionModel().select(u));
            cantidad.setText(usuarios.size() + " cuentas");
            actualizarBotones();
            mensaje.setText(texto);
        });
    }

    @FXML private void crear() {
        formulario(null).ifPresent(datos -> guardar(() -> {
            servicio.crear(datos.nombre(), datos.usuario(), datos.rol(), datos.clave());
            return null;
        }, "Usuario creado correctamente."));
    }

    @FXML private void editar() {
        Usuario usuario = seleccionado();
        if (usuario == null) return;
        formulario(usuario).ifPresent(datos -> guardar(() -> {
            servicio.editar(usuario.id(), datos.nombre(), datos.usuario(), datos.rol());
            return null;
        }, "Usuario actualizado correctamente."));
    }

    @FXML private void restablecer() {
        Usuario usuario = seleccionado();
        if (usuario == null) return;
        Dialog<String> dialogo = dialogo("Restablecer contraseña", usuario.nombreUsuario());
        GridPane campos = rejilla();
        PasswordField clave = new PasswordField();
        PasswordField repetir = new PasswordField();
        campos.addRow(0, new Label("Nueva contraseña"), clave);
        campos.addRow(1, new Label("Confirmar contraseña"), repetir);
        dialogo.getDialogPane().setContent(campos);
        validarAntesDeCerrar(dialogo, () -> validarClaves(clave.getText(), repetir.getText()));
        dialogo.setResultConverter(boton -> boton == ButtonType.OK ? clave.getText() : null);
        dialogo.showAndWait().ifPresent(valor -> guardar(() -> {
            servicio.restablecerContrasena(usuario.id(), valor);
            return null;
        }, "Contraseña restablecida correctamente."));
    }

    @FXML private void cambiarEstado() {
        Usuario usuario = seleccionado();
        if (usuario == null) return;
        boolean activar = !usuario.activo();
        String accion = activar ? "activar" : "desactivar";
        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION,
                "¿Desea " + accion + " la cuenta " + usuario.nombreUsuario() + "?", ButtonType.YES, ButtonType.NO);
        confirmacion.initOwner(tabla.getScene().getWindow());
        if (confirmacion.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            guardar(() -> { servicio.cambiarEstado(usuario.id(), activar); return null; },
                    activar ? "Usuario activado." : "Usuario desactivado.");
        }
    }

    private record DatosCuenta(String nombre, String usuario, Rol rol, String clave) { }

    private Optional<DatosCuenta> formulario(Usuario anterior) {
        boolean nuevo = anterior == null;
        Dialog<DatosCuenta> dialogo = dialogo(nuevo ? "Nuevo usuario" : "Editar usuario", "Datos de la cuenta local");
        GridPane campos = rejilla();
        TextField nombre = new TextField(nuevo ? "" : anterior.nombre());
        TextField usuario = new TextField(nuevo ? "" : anterior.nombreUsuario());
        ComboBox<Rol> rol = new ComboBox<>();
        rol.getItems().setAll(servicio.rolesDisponibles());
        rol.setConverter(new StringConverter<>() {
            @Override public String toString(Rol valor) { return valor == null ? "" : valor.descripcion(); }
            @Override public Rol fromString(String texto) { return null; }
        });
        rol.setPromptText("Seleccione un rol");
        if (!nuevo) {
            rol.setValue(anterior.rol());
            rol.setDisable(anterior.id().equals(sesion.idUsuario()));
        }
        campos.addRow(0, new Label("Nombre completo"), nombre);
        campos.addRow(1, new Label("Nombre de usuario"), usuario);
        campos.addRow(2, new Label("Rol"), rol);
        PasswordField clave = new PasswordField();
        PasswordField repetir = new PasswordField();
        if (nuevo) {
            campos.addRow(3, new Label("Contraseña"), clave);
            campos.addRow(4, new Label("Confirmar contraseña"), repetir);
        }
        dialogo.getDialogPane().setContent(campos);
        validarAntesDeCerrar(dialogo, () -> {
            UsuarioService.validarDatos(nombre.getText(), usuario.getText(), rol.getValue(), sesion.instalacion().modalidad());
            if (nuevo) validarClaves(clave.getText(), repetir.getText());
        });
        dialogo.setResultConverter(boton -> boton == ButtonType.OK
                ? new DatosCuenta(nombre.getText(), usuario.getText(), rol.getValue(), clave.getText()) : null);
        return dialogo.showAndWait();
    }

    private void validarClaves(String clave, String repetir) {
        if (!clave.equals(repetir)) throw new IllegalArgumentException("Las contraseñas no coinciden.");
        com.pican.security.Contrasenas.validar(clave);
    }

    private <T> Dialog<T> dialogo(String titulo, String encabezado) {
        Dialog<T> dialogo = new Dialog<>();
        dialogo.initOwner(tabla.getScene().getWindow());
        dialogo.setTitle(titulo);
        dialogo.setHeaderText(encabezado);
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        ((Button) dialogo.getDialogPane().lookupButton(ButtonType.OK)).setText("Guardar");
        ((Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        dialogo.getDialogPane().getStylesheets().add(getClass().getResource("/css/pican.css").toExternalForm());
        return dialogo;
    }

    private GridPane rejilla() {
        GridPane campos = new GridPane();
        campos.setHgap(12);
        campos.setVgap(10);
        campos.setPadding(new Insets(15));
        return campos;
    }

    private void validarAntesDeCerrar(Dialog<?> dialogo, Runnable validar) {
        dialogo.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, evento -> {
            try { validar.run(); }
            catch (IllegalArgumentException fallo) {
                evento.consume();
                Dialogos.mostrarError(dialogo.getDialogPane().getScene().getWindow(), fallo.getMessage());
            }
        });
    }

    private void guardar(Callable<Void> operacion, String texto) {
        ejecutar(operacion, resultado -> recargar(texto));
    }

    private <T> void ejecutar(Callable<T> operacion, Consumer<T> exito) {
        bloquearVentana.accept(true);
        mensaje.setText("Procesando...");
        Tareas.ejecutar(operacion, resultado -> {
            bloquearVentana.accept(false);
            exito.accept(resultado);
        }, error -> {
            bloquearVentana.accept(false);
            mensaje.setText(""); Dialogos.mostrarError(tabla.getScene().getWindow(), Tareas.mensaje(error));
        });
    }
}
