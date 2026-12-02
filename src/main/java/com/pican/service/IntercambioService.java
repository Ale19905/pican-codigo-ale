package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.dto.*;
import com.pican.model.*;
import com.pican.security.Sesion;
import com.pican.util.ArchivosJson;
import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/** Coordina el intercambio sin abrir conexiones a ninguna otra instalación. */
public final class IntercambioService {
    private final PerfilConexion perfil = ContextoConexion.actual();
    private final Sesion sesion;
    private final IntercambioDAO dao = new IntercambioDAO();
    private final InstalacionDAO instalaciones = new InstalacionDAO();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AuditoriaDAO auditoria = new AuditoriaDAO();

    public IntercambioService(Sesion sesion) { this.sesion = Objects.requireNonNull(sesion); }
    public record Resultado(int nuevos, int rechazados, int ignorados) {
        public String descripcion() { return "Procesados: " + nuevos + " · Rechazados: " + rechazados + " · Ignorados: " + ignorados; }
    }
    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }
    private void verificar(Connection c, Rol... roles) throws SQLException {
        Instalacion i=instalaciones.consultar(c);
        if(i==null || !i.id().equals(sesion.instalacion().id()) || !Arrays.asList(roles).contains(sesion.rol()))
            throw new IllegalArgumentException("No tiene permiso para esta operación.");
        Usuario u=usuarios.buscarPorId(c,i.id(),sesion.idUsuario());
        if(u==null || !u.activo() || u.rol()!=sesion.rol()) throw new IllegalArgumentException("La cuenta ya no tiene permiso.");
        if ((sesion.rol()==Rol.JEFE_UEB)!=(i.modalidad()==Modalidad.UEB))
            throw new IllegalArgumentException("Modalidad de instalación incorrecta.");
    }
    private Ueb uebLocal(Connection c) throws SQLException {
        Ueb u=instalaciones.buscarUeb(c,sesion.instalacion().codigoUeb());
        if(u==null) throw new IllegalArgumentException("No se encuentra la UEB local.");
        return u;
    }
    private Ueb uebCentral(Connection c,Ueb ficha) throws SQLException {
        Ueb u=instalaciones.buscarUeb(c,ficha.codigo());
        if(u==null) throw new IllegalArgumentException("Registre primero la ficha de " + ficha.codigo() + " desde Unidades productivas, con el Especialista de Producción.");
        if(!u.equals(ficha)) throw new IllegalArgumentException("La ficha de la UEB del archivo no coincide con la registrada en la central.");
        return u;
    }
    @FunctionalInterface private interface Operacion<T> { T ejecutar(Connection c) throws SQLException, IOException; }
    private <T> T transaccion(Operacion<T> operacion, Rol rol) throws SQLException,IOException {
        try(Connection c=abrir()) {
            c.setAutoCommit(false);
            try {
                // El mismo bloqueo que utilizan producción, distribución y usuarios.
                try(PreparedStatement p=c.prepareStatement("SELECT id_instalacion FROM instalacion WHERE id_instalacion=? FOR UPDATE")) {
                    p.setObject(1,sesion.instalacion().id());
                    try(ResultSet f=p.executeQuery()) { if(!f.next()) throw new IllegalArgumentException("Instalación no disponible."); }
                }
                verificar(c,rol);
                T resultado=operacion.ejecutar(c); c.commit(); return resultado;
            } catch(SQLException | IOException | RuntimeException error) { c.rollback(); throw error; }
        }
    }
    public List<Ueb> unidades() throws SQLException,IOException {
        try(Connection c=abrir()) { verificar(c,Rol.ESPECIALISTA_PRODUCCION,Rol.ESPECIALISTA_ESTADISTICA); return dao.unidades(c); }
    }
    public void registrarFicha(ArchivoIntercambio archivo) throws SQLException,IOException {
        ArchivosJson.validar(archivo,"DATOS");
        transaccion(c -> {
            Ueb u=archivo.ueb();
            Ueb existente=instalaciones.buscarUeb(c,u.codigo());
            if(existente!=null) { if(!existente.equals(u)) throw new IllegalArgumentException("Ya existe ese código con otros datos."); return null; }
            if(instalaciones.consultarMunicipios(c).stream().noneMatch(m -> m.codigo().equals(u.municipio())))
                throw new IllegalArgumentException("El municipio de la ficha no existe en el catálogo.");
            PlanificacionService.validarUebNueva(u);
            instalaciones.insertarUeb(c,u);
            registrar(c,"REGISTRAR_UEB",u.codigo()); return null;
        },Rol.ESPECIALISTA_PRODUCCION);
    }
    public List<IntercambioDAO.Revision> exportables() throws SQLException,IOException {
        try(Connection c=abrir()) { verificar(c,Rol.JEFE_UEB); return dao.listar(c,uebLocal(c).codigo(),false); }
    }
    public List<IntercambioDAO.Revision> pendientes() throws SQLException,IOException {
        try(Connection c=abrir()) { verificar(c,Rol.ESPECIALISTA_ESTADISTICA); return dao.listar(c,null,true); }
    }
    public int exportarDatos(Path destino) throws SQLException,IOException { return exportar(destino,null); }
    public int exportarRespuestas(Path destino,String codigo) throws SQLException,IOException {
        if(codigo==null) throw new IllegalArgumentException("Seleccione la UEB.");
        return exportar(destino,codigo);
    }
    private record Preparado(Path temporal,int cantidad) { }
    private int exportar(Path destino,String codigo) throws SQLException,IOException {
        boolean datos=codigo==null;
        // El archivo temporal no se entrega hasta confirmar los cambios en PostgreSQL.
        Path[] temporal={null};
        try {
            Preparado preparado=transaccion(c -> {
                Ueb u=datos?uebLocal(c):instalaciones.buscarUeb(c,codigo);
                if(u==null) throw new IllegalArgumentException("La UEB no está registrada.");
                List<RegistroIntercambio> registros=datos?dao.listar(c,u.codigo(),false).stream().map(IntercambioDAO.Revision::registro).toList():List.of();
                List<DecisionIntercambio> decisiones=datos?List.of():dao.respuestas(c,u.codigo());
                if(registros.isEmpty() && decisiones.isEmpty()) throw new IllegalArgumentException("No hay información para exportar.");
                ArchivoIntercambio a=new ArchivoIntercambio(1,UUID.randomUUID(),datos?"DATOS":"RESPUESTA",u,registros,decisiones);
                ArchivosJson.validar(a,a.tipo());
                temporal[0]=ArchivosJson.preparar(destino,a);
                long op=dao.operacion(c,a,"EXPORTAR",sesion.idUsuario(),destino.toString());
                for(RegistroIntercambio r:registros) {
                    dao.exportar(c,r); dao.detalle(c,op,r.id(),r.version(),true,"EXPORTADO",null,null,null);
                }
                for(DecisionIntercambio d:decisiones) {
                    // Las decisiones automáticas pueden no tener una versión operativa.
                    dao.detalle(c,op,d.id(),d.version(),false,"EXPORTADO",d.estado(),d.motivo(),null);
                }
                registrar(c,"PREPARAR_EXPORTACION",a.idArchivo().toString());
                return new Preparado(temporal[0],registros.size()+decisiones.size());
            },datos?Rol.JEFE_UEB:Rol.ESPECIALISTA_ESTADISTICA);
            try { ArchivosJson.publicar(preparado.temporal(),destino); }
            catch(IOException error) { throw new IOException("No se pudo entregar el archivo. Los registros sin respuesta pueden exportarse nuevamente.",error); }
            return preparado.cantidad();
        } finally { if(temporal[0]!=null) Files.deleteIfExists(temporal[0]); }
    }
    public Resultado importarDatos(Path ruta) throws SQLException,IOException {
        ArchivoIntercambio archivo=ArchivosJson.leer(ruta,"DATOS");
        return transaccion(c -> {
            Ueb u=uebCentral(c,archivo.ueb());
            List<DestinoProducto> catalogo=new DistribucionDAO().catalogo(c);
            long op=dao.operacion(c,archivo,"IMPORTAR",sesion.idUsuario(),ruta.toString());
            int nuevos=0,rechazados=0,ignorados=0;
            for(RegistroIntercambio r:archivo.registros()) {
                IntercambioDAO.Version actual=dao.ultima(c,r.id());
                IntercambioDAO.RechazoArchivo rechazo=dao.rechazoAnterior(c,r.id());
                // Una identidad ya registrada nunca puede pertenecer a otra UEB.
                if((actual!=null && !actual.ueb().equals(u.codigo())) || (rechazo!=null && !rechazo.ueb().equals(u.codigo()))) throw new IllegalArgumentException("El archivo contiene un identificador de otra UEB.");
                if(actual!=null && !mismaIdentidad(actual.registro(),r))
                    throw new IllegalArgumentException("Se modificó la identidad de un registro. No se importó el archivo.");
                int previa=Math.max(actual==null?0:actual.registro().version(),rechazo==null?0:rechazo.version());
                if(r.version()<=previa) {
                    dao.detalle(c,op,r.id(),r.version(),false,"IGNORADO",null,null,null); ignorados++; continue;
                }
                boolean anteriorRechazada=previa==0 || (rechazo!=null && rechazo.version()==previa)
                        || (actual!=null && "RECHAZADO".equals(actual.estado()));
                if(r.version()!=previa+1 || !anteriorRechazada)
                    throw new IllegalArgumentException("Secuencia de versiones inválida para " + r.id() + ". No se importó el archivo.");
                Savepoint punto=c.setSavepoint();
                try {
                    validarRegistro(u,r,catalogo);
                    dao.insertar(c,u.codigo(),r,actual==null);
                    dao.detalle(c,op,r.id(),r.version(),true,"IMPORTADO",null,null,null);
                    nuevos++;
                } catch(IllegalArgumentException error) {
                    c.rollback(punto);
                    guardarRechazo(c,op,r,error.getMessage()); rechazados++;
                } catch(SQLException error) {
                    c.rollback(punto);
                    if(!"23505".equals(error.getSQLState())) throw error;
                    guardarRechazo(c,op,r,"Ya existe otro registro para esa fecha, producto y destino."); rechazados++;
                } finally { c.releaseSavepoint(punto); }
            }
            registrar(c,"IMPORTAR_DATOS",archivo.idArchivo().toString());
            return new Resultado(nuevos,rechazados,ignorados);
        },Rol.ESPECIALISTA_ESTADISTICA);
    }
    public static boolean mismaIdentidad(RegistroIntercambio a,RegistroIntercambio b) {
        return Objects.equals(a.tipo(),b.tipo()) && Objects.equals(a.fecha(),b.fecha())
                && Objects.equals(a.producto(),b.producto()) && Objects.equals(a.destino(),b.destino());
    }
    public static void validarRegistro(Ueb u,RegistroIntercambio r,List<DestinoProducto> catalogo) {
        if(r.usuarioOrigen()==null || r.usuarioOrigen().isBlank() || r.usuarioOrigen().length()>150)
            throw new IllegalArgumentException("Usuario de origen inválido.");
        LocalDate fecha;
        try { fecha=LocalDate.parse(r.fecha()); OffsetDateTime.parse(r.fechaHoraOrigen()); }
        catch(RuntimeException error) { throw new IllegalArgumentException("Fecha de registro u origen inválida."); }
        if("PRODUCCION".equals(r.tipo())) {
            if(r.producto()!=null || r.destino()!=null || r.cantidad()!=null) throw new IllegalArgumentException("El parte contiene datos de distribución.");
            ProduccionService.validarDatos(u,fecha,r.produccion());
        } else if("DISTRIBUCION".equals(r.tipo())) {
            if(r.gallinasVivas()!=null || r.gallinasMuertas()!=null || r.huevosProducidos()!=null || r.huevosRotos()!=null || r.piensoKg()!=null || r.carneKg()!=null)
                throw new IllegalArgumentException("La distribución contiene datos de producción.");
            DestinoProducto destino=catalogo.stream().filter(d -> d.codigoProducto().equals(r.producto()) && d.codigoDestino().equals(r.destino())).findFirst().orElse(null);
            DistribucionService.validarSeleccion(u,r.producto(),destino,catalogo);
            DistribucionService.validarDatos(u,fecha,destino,r.distribucion(),catalogo);
        } else throw new IllegalArgumentException("Tipo de registro desconocido.");
    }
    private void guardarRechazo(Connection c,long op,RegistroIntercambio r,String motivo) throws SQLException,IOException {
        dao.detalle(c,op,r.id(),r.version(),false,"RECHAZADO","RECHAZADO",motivo,ArchivosJson.texto(r));
    }
    public void revisar(List<DecisionIntercambio> decisiones) throws SQLException,IOException {
        if(decisiones.isEmpty()) throw new IllegalArgumentException("Seleccione registros pendientes.");
        transaccion(c -> {
            for(DecisionIntercambio d:decisiones) {
                if(!"ACEPTADO".equals(d.estado()) && !"RECHAZADO".equals(d.estado())) throw new IllegalArgumentException("Decisión inválida.");
                if("RECHAZADO".equals(d.estado()) && (d.motivo()==null || d.motivo().isBlank())) throw new IllegalArgumentException("Indique el motivo del rechazo.");
                IntercambioDAO.Version actual=dao.ultima(c,d.id());
                if(actual==null || actual.registro().version()!=d.version() || !"PENDIENTE_REVISION".equals(actual.estado()))
                    throw new IllegalArgumentException("El registro ya no está pendiente de revisión.");
                dao.decidir(c,d,sesion.idUsuario(),"PENDIENTE_REVISION");
                registrar(c,d.estado(),d.id()+"/v"+d.version());
            }
            return null;
        },Rol.ESPECIALISTA_ESTADISTICA);
    }
    public Resultado importarRespuesta(Path ruta) throws SQLException,IOException {
        ArchivoIntercambio a=ArchivosJson.leer(ruta,"RESPUESTA");
        return transaccion(c -> {
            Ueb u=uebLocal(c);
            if(!u.equals(a.ueb())) throw new IllegalArgumentException("La respuesta no corresponde a esta UEB.");
            long op=dao.operacion(c,a,"IMPORTAR",sesion.idUsuario(),ruta.toString());
            int aceptados=0,rechazados=0,ignorados=0;
            for(DecisionIntercambio d:a.decisiones()) {
                IntercambioDAO.Version actual=dao.ultima(c,d.id());
                if(actual==null || !actual.ueb().equals(u.codigo()) || actual.registro().version()!=d.version() || !"EXPORTADO".equals(actual.estado())) {
                    dao.detalle(c,op,d.id(),d.version(),false,"IGNORADO",d.estado(),d.motivo(),null); ignorados++; continue;
                }
                dao.decidir(c,d,null,"EXPORTADO");
                dao.detalle(c,op,d.id(),d.version(),true,"IMPORTADO",d.estado(),d.motivo(),null);
                if("ACEPTADO".equals(d.estado())) aceptados++; else rechazados++;
            }
            registrar(c,"IMPORTAR_RESPUESTA",a.idArchivo().toString());
            return new Resultado(aceptados,rechazados,ignorados);
        },Rol.JEFE_UEB);
    }
    private void registrar(Connection c,String accion,String referencia) throws SQLException {
        auditoria.registrar(c,sesion.idUsuario(),accion,"INTERCAMBIO",referencia,"CORRECTO");
    }
}
