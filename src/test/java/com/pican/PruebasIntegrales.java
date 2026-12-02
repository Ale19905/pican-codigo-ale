package com.pican;

import com.pican.config.PruebasConexiones;
import com.pican.service.*;
import com.pican.util.PruebasExportacionInforme;

/** Ejecuta todas las pruebas automatizadas sin tocar las bases de datos. */
public final class 3PruebasIntegrales {
    public static void main(String[] args) throws Exception {
        PruebasConexiones.main(args);
        PruebasUsuarios.main(args);
        PruebasProduccion.main(args);
        PruebasDistribucion.main(args);
        PruebasIntercambio.main(args);
        PruebasJson.main(args);
        PruebasPlanificacion.main(args);
        PruebasInformes.main(args);
        PruebasExportacionInforme.main(args);
        PruebasAdministracion.main(args);
        System.out.println("Todas las suites automatizadas finalizaron correctamente.");
    }
}
