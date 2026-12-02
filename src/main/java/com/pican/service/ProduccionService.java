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

/** CU-02: cada jefe gestiona exclusivamente los partes de su propia UEB. */
public final class ProduccionService {
    private final PerfilConexion perfil;
    private final Sesion sesion;
    private final ParteDiarioDAO partes = new ParteDiarioDAO();
    private final InstalacionDAO instalaciones = new InstalacionDAO();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AuditoriaDAO auditoria = new AuditoriaDAO();

    public ProduccionService(Sesion sesion) {
        if (sesion == null || sesion.rol() != Rol.JEFE_UEB || sesion.instalacion().modalidad() != Modalidad.UEB)
            throw new IllegalArgumentException("Solo el jefe de UEB puede gestionar partes de producción.");
        this.sesion = sesion;
        this.perfil = ContextoConexion.actual();
    }

    public record Consulta(Ueb ueb, List<ParteDiario> partes) { }

    /** Permite mostrar el registro existente si se intenta guardar una fecha repetida. */
    public static final class ParteDuplicado extends IllegalArgumentException {
        private final LocalDate fecha;
        public ParteDuplicado(LocalDate fecha) {
            super("Ya existe un parte para esta fecha. Consulte el registro existente.");
            this.fecha = fecha;
        }
        public LocalDate fecha() { return fecha; }
    }

    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }

    public Consulta consultar() throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            Ueb ueb = verificarSesion(conexion);
            return new Consulta(ueb, partes.listar(conexion, ueb.codigo()));
        }
    }

    public List<ParteDiario> historial(UUID id) throws IOException, SQLException {
        try (Connection conexion = abrir()) {
            Ueb ueb = verificarSesion(conexion);
            return partes.historial(conexion, ueb.codigo(), id);
        }
    }

    public UUID crear(LocalDate fecha, DatosProduccion datos) throws IOException, SQLException {
        return ejecutarCambio((conexion, ueb) -> {
            validarDatos(ueb, fecha, datos);
            if (partes.buscarPorFecha(conexion, ueb.codigo(), fecha) != null) throw new ParteDuplicado(fecha);
            UUID id;
            try {
                id = partes.insertarRegistro(conexion, ueb.codigo(), fecha);
            } catch (SQLException error) {
                if ("23505".equals(error.getSQLState())) throw new ParteDuplicado(fecha);
                throw error;
            }
            partes.insertarVersion(conexion, id, 1, datos, sesion.nombreUsuario());
            registrar(conexion, id, 1, "CREAR_PARTE");
            return id;
        });
    }

    public UUID editar(ParteDiario anterior, DatosProduccion datos) throws IOException, SQLException {
        return ejecutarCambio((conexion, ueb) -> {
            ParteDiario actual = partes.bloquearActual(conexion, ueb.codigo(), anterior.id());
            comprobarEdicion(anterior, actual);
            validarDatos(ueb, actual.fecha(), datos);
            int version = actual.version();
            if (actual.estado() == EstadoRegistro.RECHAZADO) {
                // La versión rechazada conserva su contenido y motivo original.
                version++;
                partes.insertarVersion(conexion, actual.id(), version, datos, sesion.nombreUsuario());
                registrar(conexion, actual.id(), version, "CORREGIR_PARTE");
            } else {
                partes.actualizarPendiente(conexion, actual, datos, sesion.nombreUsuario());
                registrar(conexion, actual.id(), version, "EDITAR_PARTE");
            }
            return actual.id();
        });
    }

    public static void comprobarEdicion(ParteDiario anterior, ParteDiario actual) {
        if (actual == null || !actual.editable())
            throw new IllegalArgumentException("El parte no está disponible para edición.");
        if (!actual.id().equals(anterior.id()) || actual.version() != anterior.version()
                || actual.estado() != anterior.estado() || !Objects.equals(actual.fechaHoraOrigen(), anterior.fechaHoraOrigen()))
            throw new IllegalArgumentException("El parte cambió desde que se abrió. Actualice la lista.");
    }

    public static void validarDatos(Ueb ueb, LocalDate fecha, DatosProduccion datos) {
        if (fecha == null || fecha.getYear() < 1 || fecha.getYear() > 9999)
            throw new IllegalArgumentException("Introduzca una fecha válida.");
        if (datos == null) throw new IllegalArgumentException("Introduzca las cantidades de producción.");
        if (ueb.produceHuevos()) {
            validarEntero(datos.gallinasVivas(), "Gallinas vivas");
            validarEntero(datos.gallinasMuertas(), "Gallinas muertas");
            validarEntero(datos.huevosProducidos(), "Huevos producidos");
            validarEntero(datos.huevosRotos(), "Huevos rotos");
            validarDecimal(datos.piensoKg(), "Pienso consumido");
        } else if (datos.gallinasVivas() != null || datos.gallinasMuertas() != null
                || datos.huevosProducidos() != null || datos.huevosRotos() != null || datos.piensoKg() != null) {
            throw new IllegalArgumentException("Esta UEB no registra producción de huevos.");
        }
        if (ueb.produceCarne()) validarDecimal(datos.carneKg(), "Carne producida");
        else if (datos.carneKg() != null) throw new IllegalArgumentException("Esta UEB no registra producción de carne.");
        // No se restringen fechas futuras, huevos rotos respecto a producidos ni sobreocupación.
    }

    private static void validarEntero(Long valor, String campo) {
        if (valor == null || valor < 0) throw new IllegalArgumentException(campo + ": introduzca un entero no negativo.");
    }

    private static void validarDecimal(BigDecimal valor, String campo) {
        if (valor == null || valor.signum() < 0 || valor.stripTrailingZeros().scale() > 3
                || valor.compareTo(new BigDecimal("100000000000000000")) >= 0)
            throw new IllegalArgumentException(campo + ": introduzca un valor no negativo con hasta tres decimales y 17 dígitos enteros.");
    }

    public static boolean superaCapacidad(Ueb ueb, DatosProduccion datos) {
        return ueb.produceHuevos() && datos.gallinasVivas() != null && datos.gallinasVivas() > ueb.capacidadGallinas();
    }

    private Ueb verificarSesion(Connection conexion) throws SQLException {
        Instalacion actual = instalaciones.consultar(conexion);
        if (actual == null || actual.modalidad() != Modalidad.UEB || !actual.id().equals(sesion.instalacion().id())
                || !Objects.equals(actual.codigoUeb(), sesion.instalacion().codigoUeb()))
            throw new IllegalArgumentException("La sesión no corresponde a esta UEB.");
        Usuario usuario = usuarios.buscarPorId(conexion, actual.id(), sesion.idUsuario());
        if (usuario == null || !usuario.activo() || usuario.rol() != Rol.JEFE_UEB)
            throw new IllegalArgumentException("La cuenta ya no tiene permisos de producción.");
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
