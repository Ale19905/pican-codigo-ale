package com.pican.config;

import java.nio.file.Path;

/** La distribución no depende del directorio desde el cual se abre el ejecutable. */
public final class RutasConfiguracion {
    private RutasConfiguracion() { }

    public static Path archivo(String nombre) {
        if (Boolean.getBoolean("pican.distribucion")) {
            return Path.of(System.getProperty("user.home"), "PICAN", nombre);
        }
        return Path.of(nombre);
    }
}
