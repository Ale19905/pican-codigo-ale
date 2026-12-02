package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.model.*;
import com.pican.security.Sesion;
import java.io.IOException;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Administración local, sin acceso a otras instalaciones. */
public final class AdministracionService {
    private final Sesion sesion;
    private final PerfilConexion perfil;
    private final InstalacionDAO instalaciones=new InstalacionDAO();
    private final UsuarioDAO usuarios=new UsuarioDAO();
    private final AuditoriaDAO auditoria=new AuditoriaDAO();
    public record Configuracion(Instalacion instalacion, Ueb ueb, String base, List<Municipio> municipios,
                                List<String> productos, List<String> destinos) { }
    public AdministracionService(Sesion sesion) {
        if(sesion==null||sesion.rol()!=Rol.ADMINISTRADOR) throw new IllegalArgumentException("Se requieren permisos de administrador.");
        this.sesion=sesion;perfil=ContextoConexion.actual();
    }
    private Connection abrir() throws IOException,SQLException {return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();}
    private Instalacion verificar(Connection c) throws SQLException {
        Instalacion i=instalaciones.consultar(c);
        if(i==null||!i.id().equals(sesion.instalacion().id())||i.modalidad()!=sesion.instalacion().modalidad()||!Objects.equals(i.codigoUeb(),sesion.instalacion().codigoUeb())) throw new IllegalArgumentException("La sesión no corresponde a esta instalación.");
        Usuario u=usuarios.buscarPorId(c,i.id(),sesion.idUsuario());
        if(u==null||!u.activo()||u.rol()!=Rol.ADMINISTRADOR) throw new IllegalArgumentException("La cuenta ya no tiene permisos de administración.");
        return i;
    }
    public Configuracion configuracion() throws IOException,SQLException {
        try(Connection c=abrir()) {
            Instalacion i=verificar(c);Ueb u=i.codigoUeb()==null?null:instalaciones.buscarUeb(c,i.codigoUeb());
            return new Configuracion(i,u,perfil.baseDatos(),instalaciones.consultarMunicipios(c),catalogo(c,"SELECT nombre FROM producto ORDER BY nombre"),catalogo(c,"SELECT nombre FROM destino ORDER BY nombre"));
        }
    }
    private List<String> catalogo(Connection c,String sql) throws SQLException {
        var valores=new ArrayList<String>();try(Statement s=c.createStatement();ResultSet r=s.executeQuery(sql)){while(r.next())valores.add(r.getString(1));}return valores;
    }
    public List<EventoAuditoria> historial(LocalDate desde,LocalDate hasta,String usuario,String accion,long desplazamiento) throws IOException,SQLException {
        if(desde!=null&&hasta!=null&&desde.isAfter(hasta))throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final.");
        if(desplazamiento<0)throw new IllegalArgumentException("Página inválida.");
        try(Connection c=abrir()){verificar(c);return auditoria.consultar(c,desde,hasta,filtro(usuario),filtro(accion),desplazamiento);}
    }
    private static String filtro(String valor){return valor==null||valor.isBlank()?null:valor.strip();}
}
