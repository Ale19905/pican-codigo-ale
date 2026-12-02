package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.model.*;
import com.pican.security.Sesion;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.sql.*;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** CU-03: distribución diaria por UEB, producto y destino. */
public final class DistribucionService {
    private final PerfilConexion perfil;
    private final Sesion sesion;
    private final DistribucionDAO distribuciones = new DistribucionDAO();
    private final InstalacionDAO instalaciones = new InstalacionDAO();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AuditoriaDAO auditoria = new AuditoriaDAO();

    public DistribucionService(Sesion sesion) {
        if (sesion == null || sesion.rol() != Rol.JEFE_UEB || sesion.instalacion().modalidad() != Modalidad.UEB)
            throw new IllegalArgumentException("Solo el jefe de UEB puede registrar distribución.");
        this.sesion = sesion;
        this.perfil = ContextoConexion.actual();
    }

    public record Consulta(Ueb ueb, List<DestinoProducto> destinos, List<RegistroDistribucion> registros) { }

    public static final class DistribucionDuplicada extends IllegalArgumentException {
        private final UUID id;
        public DistribucionDuplicada(UUID id) {
            super("Ya existe un registro para esta fecha, producto y destino. Consulte el existente y, si está pendiente, actualice el total del día.");
            this.id = id;
        }
        public UUID id() { return id; }
    }

    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }

    public Consulta consultar() throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            Ueb ueb = verificarSesion(conexion);
            List<DestinoProducto> destinos = distribuciones.catalogo(conexion).stream()
                    .filter(d -> productoPermitido(ueb, d.codigoProducto())).toList();
            return new Consulta(ueb, destinos, distribuciones.listar(conexion, ueb.codigo()));
        }
    }

    public List<RegistroDistribucion> historial(UUID id) throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            Ueb ueb = verificarSesion(conexion);
            return distribuciones.historial(conexion, ueb.codigo(), id);
        }
    }

    public UUID crear(LocalDate fecha, DestinoProducto destino, DatosDistribucion datos) throws IOException, SQLException {
        return ejecutarCambio((conexion, ueb) -> {
            validarDatos(ueb, fecha, destino, datos, distribuciones.catalogo(conexion));
            RegistroDistribucion existente = distribuciones.buscar(conexion, ueb.codigo(), fecha, destino);
            if (existente != null) throw new DistribucionDuplicada(existente.id());
            UUID id;
            try {
                id = distribuciones.insertarRegistro(conexion, ueb.codigo(), fecha, destino);
            } catch (SQLException error) {
                if ("23505".equals(error.getSQLState()))
                    throw new IllegalArgumentException("Ya existe esa distribución. Actualice la lista.");
                throw error;
            }
            distribuciones.insertarVersion(conexion, id, 1, datos, sesion.nombreUsuario());
            registrar(conexion, id, 1, "CREAR_DISTRIBUCION");
            return id;
        });
    }

    public UUID editar(RegistroDistribucion anterior, DatosDistribucion datos) throws IOException, SQLException {
        return ejecutarCambio((conexion, ueb) -> {
            RegistroDistribucion actual = distribuciones.bloquearActual(conexion, ueb.codigo(), anterior.id());
            comprobarEdicion(anterior, actual);
            validarDatos(ueb, actual.fecha(), actual.destino(), datos, distribuciones.catalogo(conexion));
            int version = actual.version();
            if (actual.estado() == EstadoRegistro.RECHAZADO) {
                version++;
                distribuciones.insertarVersion(conexion, actual.id(), version, datos, sesion.nombreUsuario());
                registrar(conexion, actual.id(), version, "CORREGIR_DISTRIBUCION");
            } else {
                distribuciones.actualizarPendiente(conexion, actual, datos, sesion.nombreUsuario());
                registrar(conexion, actual.id(), version, "EDITAR_DISTRIBUCION");
            }
            return actual.id();
        });
    }

    public static void comprobarEdicion(RegistroDistribucion anterior, RegistroDistribucion actual) {
        if (anterior == null || actual == null || !actual.editable())
            throw new IllegalArgumentException("El registro no está disponible para edición.");
        if (!actual.id().equals(anterior.id()) || actual.version() != anterior.version()
                || actual.estado() != anterior.estado() || !Objects.equals(actual.fechaHoraOrigen(), anterior.fechaHoraOrigen()))
            throw new IllegalArgumentException("El registro cambió desde que se abrió. Actualice la lista.");
    }

    public static boolean productoPermitido(Ueb ueb, String producto) {
        return ("HUEVOS".equals(producto) && ueb.produceHuevos())
                || ("CARNE".equals(producto) && ueb.produceCarne());
    }

    public static void validarDatos(Ueb ueb, LocalDate fecha, DestinoProducto destino,
                                    DatosDistribucion datos, List<DestinoProducto> catalogo) {
        if (fecha == null || fecha.getYear() < 1 || fecha.getYear() > 9999)
            throw new IllegalArgumentException("Introduzca una fecha válida.");
        validarSeleccion(ueb, destino == null ? null : destino.codigoProducto(), destino, catalogo);
        BigDecimal cantidad = datos == null ? null : datos.cantidad();
        if (cantidad == null) throw new IllegalArgumentException("Introduzca la cantidad distribuida.");
        if (cantidad.signum() < 0) throw new IllegalArgumentException("La cantidad distribuida no puede ser negativa.");
        if (cantidad.compareTo(new BigDecimal("100000000000000000")) >= 0)
            throw new IllegalArgumentException("La cantidad admite hasta 17 dígitos enteros.");
        int decimales = cantidad.stripTrailingZeros().scale();
        if ("HUEVOS".equals(destino.codigoProducto()) && decimales > 0)
            throw new IllegalArgumentException("La cantidad de huevos debe ser un número entero.");
        if (decimales > 3)
            throw new IllegalArgumentException("La cantidad de carne admite hasta tres decimales.");
        // La distribución no se limita a lo producido ese día: no se gestiona inventario.
    }

    /** Distingue la selección del producto de la del destino en el formulario. */
    public static void validarSeleccion(Ueb ueb, String codigoProducto, DestinoProducto destino,
                                        List<DestinoProducto> catalogo) {
        if (!productoPermitido(ueb, codigoProducto))
            throw new IllegalArgumentException("Seleccione un producto correspondiente a la actividad de la UEB.");
        if (destino == null)
            throw new IllegalArgumentException("Seleccione un destino válido.");
        if (!codigoProducto.equals(destino.codigoProducto()) || !catalogo.contains(destino))
            throw new IllegalArgumentException("El destino seleccionado no corresponde al producto indicado.");
    }

    private Ueb verificarSesion(Connection conexion) throws SQLException {
        Instalacion actual = instalaciones.consultar(conexion);
        if (actual == null || actual.modalidad() != Modalidad.UEB || !actual.id().equals(sesion.instalacion().id())
                || !Objects.equals(actual.codigoUeb(), sesion.instalacion().codigoUeb()))
            throw new IllegalArgumentException("La sesión no corresponde a esta UEB.");
        Usuario usuario = usuarios.buscarPorId(conexion, actual.id(), sesion.idUsuario());
        if (usuario == null || !usuario.activo() || usuario.rol() != Rol.JEFE_UEB)
            throw new IllegalArgumentException("La cuenta ya no tiene permisos de distribución.");
        Ueb ueb = instalaciones.buscarUeb(conexion, actual.codigoUeb());
        if (ueb == null) throw new IllegalArgumentException("La UEB no está configurada.");
        return ueb;
    }

    private void registrar(Connection conexion, UUID id, int version, String accion) throws SQLException {
        auditoria.registrar(conexion, sesion.idUsuario(), accion, "REGISTRO", id + "/v" + version, "CORRECTO");
    }

    @FunctionalInterface
    private interface Cambio { UUID ejecutar(Connection conexion, Ueb ueb) throws SQLException; }

    private UUID ejecutarCambio(Cambio cambio) throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            conexion.setAutoCommit(false);
            try {
                // Serializa cambios locales y evita carreras con la administración de cuentas.
                try (PreparedStatement bloqueo = conexion.prepareStatement(
                        "SELECT id_instalacion FROM instalacion WHERE id_instalacion = ? FOR UPDATE")) {
                    bloqueo.setObject(1, sesion.instalacion().id());
                    try (ResultSet filas = bloqueo.executeQuery()) {
                        if (!filas.next()) throw new IllegalArgumentException("Instalación no disponible.");
                    }
                }
                UUID id = cambio.ejecutar(conexion, verificarSesion(conexion));
                conexion.commit();
                return id;
            } catch (SQLException | RuntimeException error) {
                conexion.rollback();
                throw error;
            }
        }
    }
}
