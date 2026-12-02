package com.pican.security;

import org.mindrot.jbcrypt.BCrypt;
import java.nio.charset.StandardCharsets;

public final class Contrasenas {
    private Contrasenas() { }

    public static void validar(String contrasena) {
        if (contrasena == null || contrasena.isBlank() || contrasena.length() < 8
                || contrasena.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres y como máximo 72 bytes UTF-8.");
        }
    }

    public static String generarHash(String contrasena) {
        validar(contrasena);
        return BCrypt.hashpw(contrasena, BCrypt.gensalt(12));
    }

    public static boolean coincide(String contrasena, String hash) {
        if (contrasena == null || contrasena.getBytes(StandardCharsets.UTF_8).length > 72) return false;
        try { return BCrypt.checkpw(contrasena, hash); }
        catch (IllegalArgumentException error) { return false; }
    }
}
