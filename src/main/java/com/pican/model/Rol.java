package com.pican.model;

/** Los roles son fijos y dependen de la modalidad de la instalación. */
public enum Rol {
    JEFE_UEB,
    ESPECIALISTA_PRODUCCION,
    ESPECIALISTA_ESTADISTICA,
    ADMINISTRADOR;

    public String descripcion() {
        return switch (this) {
            case JEFE_UEB -> "Jefe de UEB";
            case ESPECIALISTA_PRODUCCION -> "Especialista de Producción";
            case ESPECIALISTA_ESTADISTICA -> "Especialista de Estadística";
            case ADMINISTRADOR -> "Administrador";
        };
    }

    public boolean permitidoEn(Modalidad modalidad) {
        return switch (this) {
            case JEFE_UEB -> modalidad == Modalidad.UEB;
            case ESPECIALISTA_PRODUCCION, ESPECIALISTA_ESTADISTICA -> modalidad == Modalidad.CENTRAL;
            case ADMINISTRADOR -> modalidad != null;
        };
    }
}
