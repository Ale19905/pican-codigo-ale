package com.pican.model;

public record Municipio(String codigo, String nombre) {
    @Override public String toString() { return nombre; }
}
