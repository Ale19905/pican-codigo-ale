package com.pican.model;

import java.util.UUID;

/** Información administrativa de una cuenta, sin credenciales. */
public record Usuario(UUID id, String nombre, String nombreUsuario, Rol rol, boolean activo) { }
