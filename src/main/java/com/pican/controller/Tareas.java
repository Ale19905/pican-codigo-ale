package com.pican.controller;

import javafx.concurrent.Task;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Ejecuta operaciones de base de datos sin bloquear la interfaz. */
final class Tareas {
    private Tareas() { }
    static <T> void ejecutar(Callable<T> trabajo, Consumer<T> exito, Consumer<Throwable> fallo) {
        Task<T> tarea = new Task<>() {
            @Override protected T call() throws Exception { return trabajo.call(); }
        };
        tarea.setOnSucceeded(evento -> exito.accept(tarea.getValue()));
        tarea.setOnFailed(evento -> fallo.accept(tarea.getException()));
        Thread hilo = new Thread(tarea, "pican-operacion");
        hilo.setDaemon(true);
        hilo.start();
    }

    static String mensaje(Throwable error) {
        if (error instanceof IllegalArgumentException) return error.getMessage();
        if (error instanceof java.sql.SQLException sql)
            return "No se pudo completar la operación. Revise los permisos y la conexión. Código SQL: " + sql.getSQLState();
        if (error instanceof java.io.IOException) return "No se pudo leer o guardar el archivo. Revise la ruta y los permisos. Si era una exportación, puede repetirla.";
        return "No se pudo completar la operación. Revise la configuración local.";
    }
}
