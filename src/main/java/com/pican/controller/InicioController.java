package com.pican.controller;

import com.pican.dto.DiagnosticoBaseDatos;
import com.pican.service.DiagnosticoService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;

import java.io.IOException;
import java.sql.SQLException;

/** Controla la pantalla temporal de comprobación del entorno. */
public final class InicioController {
    @FXML private Label estado;
    @FXML private Label detalle;
    @FXML private Label baseDatos;
    @FXML private Label tablas;
    @FXML private Label catalogos;
    @FXML private Label modalidad;
    @FXML private Label historicos;
    @FXML private Button botonComprobar;
    @FXML private Button botonContinuar;
    @FXML private Button botonCambiar;
    private DiagnosticoBaseDatos ultimoResultado;
    @FXML private ProgressIndicator progreso;

    private final DiagnosticoService servicio = new DiagnosticoService();

    @FXML
    private void initialize() {
        comprobar();
    }

    @FXML
    private void comprobar() {
        botonComprobar.setDisable(true);
        botonCambiar.setDisable(true);
        botonContinuar.setDisable(true);
        ultimoResultado = null;
        progreso.setVisible(true);
        limpiarResultados();
        mostrarEstado("Comprobando conexión…", "Espere mientras se consulta PostgreSQL.", "neutral");

        // JDBC puede bloquear: se ejecuta fuera del hilo gráfico de JavaFX.
        Task<DiagnosticoBaseDatos> tarea = new Task<>() {
            @Override
            protected DiagnosticoBaseDatos call() throws Exception {
                return servicio.comprobar();
            }
        };
        tarea.setOnSucceeded(evento -> {
            mostrarResultado(tarea.getValue());
            finalizarComprobacion();
        });
        tarea.setOnFailed(evento -> {
            mostrarError(tarea.getException());
            finalizarComprobacion();
        });
        Thread hilo = new Thread(tarea, "diagnostico-postgresql");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void mostrarResultado(DiagnosticoBaseDatos resultado) {
        ultimoResultado = resultado;
        botonContinuar.setDisable(!resultado.basePreparada());
        baseDatos.setText(resultado.baseDatos() + " | PostgreSQL " + resultado.versionPostgresql());
        tablas.setText(resultado.tablasEncontradas() + " de " + resultado.tablasEsperadas());
        catalogos.setText(resultado.catalogosPreparados() ? "Cargados" : "Pendientes");
        modalidad.setText(resultado.modalidad());
        historicos.setText(String.valueOf(resultado.referenciasHistoricas()));

        if (resultado.basePreparada()) {
            mostrarEstado("Base de datos preparada", "La conexión y los catálogos están disponibles.", "correcto");
        } else {
            String mensaje = resultado.esquemaCompleto()
                    ? "Ejecute database/02_catalogos.sql en esta base."
                    : "Compruebe que database/01_schema.sql se ejecutó en esta base.";
            mostrarEstado("Conexión establecida · configuración pendiente", mensaje, "aviso");
        }
    }

    @FXML
    private void continuar() {
        if (ultimoResultado == null || !ultimoResultado.basePreparada()) return;
        botonContinuar.setDisable(true);
        botonComprobar.setDisable(true);
        botonCambiar.setDisable(true);
        Tareas.ejecutar(new com.pican.service.InstalacionService()::consultar, instalacion -> {
            botonContinuar.setDisable(false);
            botonComprobar.setDisable(false);
            botonCambiar.setDisable(false);
            Navegacion.abrir(botonContinuar, instalacion == null ? "configuracion-inicial" : "login");
        }, error -> {
            botonContinuar.setDisable(false);
            botonComprobar.setDisable(false);
            botonCambiar.setDisable(false);
            mostrarEstado("No se pudo continuar", Tareas.mensaje(error), "error");
        });
    }

    private void mostrarError(Throwable error) {
        String mensaje;
        if (error instanceof IOException) {
            mensaje = "Revise configuracion.properties y vuelva a comprobar.";
        } else if (error instanceof SQLException sql) {
            String codigo = sql.getSQLState();
            mensaje = switch (codigo == null ? "" : codigo) {
                case "28P01", "28000" -> "Revise el usuario y la contraseña de PostgreSQL.";
                case "3D000" -> "La base indicada no existe. Créela antes de continuar.";
                default -> "Compruebe el servidor local, la base y los permisos. Código SQL: "
                        + (codigo == null ? "no disponible" : codigo);
            };
        } else {
            mensaje = "No se pudo realizar la comprobación. Revise la configuración.";
        }
        // No se muestran contraseñas, URL completas ni mensajes internos del controlador JDBC.
        mostrarEstado("No se pudo comprobar la base de datos", mensaje, "error");
    }

    private void limpiarResultados() {
        baseDatos.setText("—");
        tablas.setText("—");
        catalogos.setText("—");
        modalidad.setText("—");
        historicos.setText("—");
    }

    private void mostrarEstado(String titulo, String mensaje, String estilo) {
        estado.setText(titulo);
        estado.getStyleClass().setAll("label", "estado", estilo);
        detalle.setText(mensaje);
    }

    private void finalizarComprobacion() {
        progreso.setVisible(false);
        botonComprobar.setDisable(false);
        botonCambiar.setDisable(false);
    }

    @FXML private void cambiarInstalacion() {
        Navegacion.seleccionarInstalacion(botonCambiar);
    }
}
