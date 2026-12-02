package com.pican.security;

import com.pican.model.Instalacion;
import com.pican.model.Rol;
import java.util.UUID;

/** Datos del usuario autenticado; no contiene la contraseña ni su hash. */
public record Sesion(UUID idUsuario, String nombre, String nombreUsuario,
                     Rol rol, Instalacion instalacion) { }
