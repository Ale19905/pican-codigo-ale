package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.model.*;
import com.pican.model.Planificacion.*;
import com.pican.security.Sesion;
import java.io.IOException;
import java.math.*;
import java.sql.*;
import java.util.*;

/** CU-08 a CU-10. Solo la central consulta y solo Producción modifica la planificación. */
public final class PlanificacionService {
    private final Sesion sesion;
    private final PerfilConexion perfil = ContextoConexion.actual();
    private final PlanificacionDAO dao = new PlanificacionDAO();
    private final InstalacionDAO instalaciones = new InstalacionDAO();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AuditoriaDAO auditoria = new AuditoriaDAO();

    public PlanificacionService(Sesion sesion) {
        this.sesion = Objects.requireNonNull(sesion);
        if (sesion.instalacion().modalidad() != Modalidad.CENTRAL ||
                (sesion.rol() != Rol.ESPECIALISTA_PRODUCCION && sesion.rol() != Rol.ESPECIALISTA_ESTADISTICA))
            throw new IllegalArgumentException("La planificación está disponible para los especialistas de la central.");
    }

    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }

    private void verificar(Connection conexion, boolean escritura) throws SQLException {
        Instalacion actual = instalaciones.consultar(conexion);
        if (actual == null || actual.modalidad() != Modalidad.CENTRAL || !actual.id().equals(sesion.instalacion().id()))
            throw new IllegalArgumentException("La sesión no corresponde a esta instalación central.");
        Usuario usuario = usuarios.buscarPorId(conexion, actual.id(), sesion.idUsuario());
        if (usuario == null || !usuario.activo() || usuario.rol() != sesion.rol() ||
                (escritura && usuario.rol() != Rol.ESPECIALISTA_PRODUCCION))
            throw new IllegalArgumentException("No tiene permiso para esta operación.");
    }

    @FunctionalInterface private interface Operacion<T> { T ejecutar(Connection c) throws SQLException; }

    private <T> T consultar(Operacion<T> operacion) throws IOException, SQLException {
        try (Connection c = abrir()) {
            verificar(c, false);
            return operacion.ejecutar(c);
        }
    }

    private void cambiar(Operacion<Void> operacion) throws IOException, SQLException {
        try (Connection c = abrir()) {
            c.setAutoCommit(false);
            try {
                // Comparte el bloqueo de instalación con usuarios e intercambio.
                try (PreparedStatement p = c.prepareStatement("SELECT id_instalacion FROM instalacion WHERE id_instalacion = ? FOR UPDATE")) {
                    p.setObject(1, sesion.instalacion().id());
                    try (ResultSet f = p.executeQuery()) {
                        if (!f.next()) throw new IllegalArgumentException("Instalación no disponible.");
                    }
                }
                verificar(c, true);
                operacion.ejecutar(c);
                c.commit();
            } catch (SQLException | RuntimeException error) {
                c.rollback();
                throw error;
            }
        }
    }

    public List<Producto> productos() throws IOException, SQLException { return consultar(dao::productos); }
    public List<Referencia> referencias() throws IOException, SQLException { return consultar(dao::referencias); }
    public Infraestructura infraestructura() throws IOException, SQLException {
        return consultar(c -> new Infraestructura(new IntercambioDAO().unidades(c), instalaciones.consultarMunicipios(c)));
    }
    public List<DestinoPlan> plan(int anio, String producto) throws IOException, SQLException {
        validarAnio(anio);
        validarProducto(producto);
        return consultar(c -> dao.plan(c, anio, producto));
    }
    public List<Meta> metas(int anio) throws IOException, SQLException {
        validarAnio(anio);
        return consultar(c -> dao.metas(c, anio));
    }

    public void registrarUeb(Ueb ueb) throws IOException, SQLException {
        validarUebNueva(ueb);
        cambiar(c -> {
            if (instalaciones.buscarUeb(c, ueb.codigo()) != null)
                throw new IllegalArgumentException("Ya existe una UEB con ese código. Consulte su ficha en el listado.");
            if (instalaciones.consultarMunicipios(c).stream().noneMatch(m -> m.codigo().equals(ueb.municipio())))
                throw new IllegalArgumentException("Seleccione un municipio válido.");
            instalaciones.insertarUeb(c, ueb);
            auditoria.registrar(c, sesion.idUsuario(), "REGISTRAR_UEB", "UEB", ueb.codigo(), "CORRECTO");
            return null;
        });
    }

    public void guardarPlan(int anio, String producto, List<DestinoPlan> anteriores,
                            List<DestinoPlan> nuevos) throws IOException, SQLException {
        validarAnio(anio);
        validarProducto(producto);
        cambiar(c -> {
            List<DestinoPlan> actuales = dao.plan(c, anio, producto);
            if (!actuales.equals(anteriores)) throw new IllegalArgumentException("El plan cambió. Actualice el listado antes de editar.");
            validarPlan(producto, nuevos, actuales);
            for (DestinoPlan nuevo : nuevos) {
                DestinoPlan anterior = actuales.stream().filter(f -> f.destino().equals(nuevo.destino())).findFirst().orElseThrow();
                if (igualValor(anterior.cantidad(), nuevo.cantidad()) && Objects.equals(anterior.observaciones(), nuevo.observaciones())) continue;
                dao.guardarDestino(c, anio, nuevo, sesion.idUsuario());
                registrarCambio(c, "GUARDAR_PLAN", "PLAN_DESTINO", anio + "/" + producto + "/" + nuevo.destino().codigoDestino(),
                        anterior.cantidad(), nuevo.cantidad(), anterior.observaciones(), nuevo.observaciones());
            }
            return null;
        });
    }

    public void guardarMeta(int anio, Meta anterior, BigDecimal valor, String observaciones) throws IOException, SQLException {
        validarAnio(anio);
        String producto = anterior.producto().codigo();
        validarCantidad(producto, valor, true);
        cambiar(c -> {
            Meta actual = dao.metas(c, anio).stream().filter(m -> m.producto().codigo().equals(producto)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Seleccione un producto válido."));
            if (!actual.equals(anterior)) throw new IllegalArgumentException("La meta cambió. Actualice el listado antes de editar.");
            if (igualValor(actual.valor(), valor) && Objects.equals(actual.observaciones(), observaciones)) return null;
            dao.guardarMeta(c, anio, producto, valor, observaciones, sesion.idUsuario());
            registrarCambio(c, "GUARDAR_META", "META", anio + "/" + producto, actual.valor(), valor, actual.observaciones(), observaciones);
            return null;
        });
    }

    private void registrarCambio(Connection c, String accion, String entidad, String referencia,
                                  BigDecimal anterior, BigDecimal nuevo, String notaAnterior, String notaNueva) throws SQLException {
        auditoria.registrarPlanificacion(c, sesion.idUsuario(), accion, entidad, referencia,
                anterior, nuevo, notaAnterior, notaNueva);
    }

    private static boolean igualValor(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    public static void validarUebNueva(Ueb ueb) {
        if (ueb == null) throw new IllegalArgumentException("Complete los datos de la UEB.");
        InstalacionService.validarUeb(ueb);
        if (ueb.produceHuevos() && ueb.capacidadGallinas() == 0)
            throw new IllegalArgumentException("Introduzca una capacidad de gallinas positiva para una UEB que produce huevos.");
    }
    public static void validarAnio(int anio) {
        if (anio < 1000 || anio > 9999) throw new IllegalArgumentException("Introduzca un año de cuatro dígitos.");
    }
    private static void validarProducto(String producto) {
        if (!"HUEVOS".equals(producto) && !"CARNE".equals(producto))
            throw new IllegalArgumentException("Seleccione un producto válido.");
    }
    public static BigDecimal leerCantidad(String texto) {
        if (texto == null || texto.isBlank()) throw new IllegalArgumentException("Introduzca la cantidad.");
        String limpio = texto.strip().replace(',', '.');
        if (!limpio.matches("[+-]?\\d+(\\.\\d+)?")) throw new IllegalArgumentException("Introduzca una cantidad numérica sin separadores de miles.");
        return new BigDecimal(limpio);
    }
    public static void validarCantidad(String producto, BigDecimal valor, boolean meta) {
        validarProducto(producto);
        if (valor == null) throw new IllegalArgumentException("Introduzca la cantidad.");
        if (valor.signum() < 0 || (meta && valor.signum() == 0))
            throw new IllegalArgumentException(meta ? "La meta debe ser positiva." : "La cantidad planificada no puede ser negativa.");
        if (valor.compareTo(new BigDecimal("100000000000000000")) >= 0)
            throw new IllegalArgumentException("La cantidad admite hasta 17 dígitos enteros.");
        int decimales = valor.stripTrailingZeros().scale();
        if ("HUEVOS".equals(producto) && decimales > 0) throw new IllegalArgumentException("La cantidad de huevos debe ser un número entero.");
        if (decimales > 3) throw new IllegalArgumentException("La cantidad de carne admite hasta tres decimales.");
    }
    public static void validarPlan(String producto, List<DestinoPlan> nuevos, List<DestinoPlan> catalogo) {
        validarProducto(producto);
        Set<DestinoProducto> esperados = new HashSet<>();
        for (DestinoPlan fila : catalogo) esperados.add(fila.destino());
        Set<DestinoProducto> recibidos = new HashSet<>();
        for (DestinoPlan fila : nuevos) {
            if (!producto.equals(fila.destino().codigoProducto()) || !esperados.contains(fila.destino()) || !recibidos.add(fila.destino()))
                throw new IllegalArgumentException("El plan contiene un destino inválido o repetido.");
            validarCantidad(producto, fila.cantidad(), false);
        }
        if (esperados.isEmpty() || !esperados.equals(recibidos))
            throw new IllegalArgumentException("Complete las cantidades de todos los destinos del producto.");
    }
    public static BigDecimal incremento(BigDecimal meta, BigDecimal base) {
        if (meta == null || base == null || base.signum() <= 0) return null;
        return meta.subtract(base).multiply(BigDecimal.valueOf(100)).divide(base, 2, RoundingMode.HALF_UP);
    }
}
