package com.pican.model;

/** Infraestructura fija de una unidad productiva. */
public record Ueb(String codigo, String nombre, String municipio,
                  boolean produceHuevos, boolean produceCarne,
                  int navesTotales, int navesPonedoras, int capacidadGallinas,
                  int equiposBombeo, int tractores, int camiones) { }
