package com.pican.dao;

import com.pican.dto.*;
import com.pican.model.Ueb;
import java.sql.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/** Persistencia común a los partes diarios y a la distribución. */
public final class IntercambioDAO {
    private static final String REGISTROS = """
        SELECT r.*, v.* FROM registro r JOIN version_registro v USING (id_registro)
        WHERE v.numero_version = (SELECT max(x.numero_version) FROM version_registro x WHERE x.id_registro=r.id_registro)
        """;
    public record Revision(String ueb, RegistroIntercambio registro, String estado, String motivo) { }
    public record Version(String ueb, RegistroIntercambio registro, String estado, String motivo) { }

    private PreparedStatement consulta(Connection c, String sql, Object... valores) throws SQLException {
        PreparedStatement p = c.prepareStatement(sql);
        try { for (int i=0; i<valores.length; i++) p.setObject(i+1, valores[i]); return p; }
        catch (SQLException error) { p.close(); throw error; }
    }
    private int ejecutar(Connection c, String sql, Object... valores) throws SQLException {
        try (PreparedStatement p=consulta(c,sql,valores)) { return p.executeUpdate(); }
    }
    private RegistroIntercambio leer(ResultSet f) throws SQLException {
        return new RegistroIntercambio(f.getObject("id_registro",UUID.class), f.getInt("numero_version"),
                f.getString("tipo"), f.getObject("fecha",LocalDate.class).toString(),
                f.getString("codigo_producto"), f.getString("codigo_destino"),
                f.getObject("gallinas_vivas",Long.class), f.getObject("gallinas_muertas",Long.class),
                f.getObject("huevos_producidos",Long.class), f.getObject("huevos_rotos",Long.class),
                f.getBigDecimal("pienso_kg"), f.getBigDecimal("carne_kg"), f.getBigDecimal("cantidad_distribuida"),
                f.getString("observaciones"), f.getString("usuario_origen"),
                f.getObject("fecha_hora_origen",OffsetDateTime.class).toString());
    }
    public List<Revision> listar(Connection c, String ueb, boolean central) throws SQLException {
        String filtro = central ? " AND v.estado='PENDIENTE_REVISION'" : " AND r.codigo_ueb=? AND v.estado IN ('PENDIENTE_ENVIO','EXPORTADO')";
        List<Revision> lista=new ArrayList<>();
        try (PreparedStatement p=consulta(c, REGISTROS+filtro+" ORDER BY r.codigo_ueb,r.fecha,r.tipo",central?new Object[0]:new Object[]{ueb});
             ResultSet f=p.executeQuery()) {
            while(f.next()) lista.add(new Revision(f.getString("codigo_ueb"),leer(f),f.getString("estado"),f.getString("motivo_rechazo")));
        }
        return lista;
    }
    public Version ultima(Connection c, UUID id) throws SQLException {
        try (PreparedStatement p=consulta(c, REGISTROS+" AND r.id_registro=?",id); ResultSet f=p.executeQuery()) {
            return f.next()?new Version(f.getString("codigo_ueb"),leer(f),f.getString("estado"),f.getString("motivo_rechazo")):null;
        }
    }
    public void insertar(Connection c, String ueb, RegistroIntercambio r, boolean nuevo) throws SQLException {
        if(nuevo) ejecutar(c,"INSERT INTO registro(id_registro,codigo_ueb,tipo,fecha,codigo_producto,codigo_destino) VALUES (?,?,?,?,?,?)",
                r.id(),ueb,r.tipo(),LocalDate.parse(r.fecha()),r.producto(),r.destino());
        ejecutar(c,"""
            INSERT INTO version_registro(id_registro,numero_version,gallinas_vivas,gallinas_muertas,huevos_producidos,
            huevos_rotos,pienso_kg,carne_kg,cantidad_distribuida,observaciones,estado,usuario_origen,fecha_hora_origen)
            VALUES (?,?,?,?,?,?,?,?,?,?,'PENDIENTE_REVISION',?,?)
            """,r.id(),r.version(),r.gallinasVivas(),r.gallinasMuertas(),r.huevosProducidos(),r.huevosRotos(),r.piensoKg(),r.carneKg(),r.cantidad(),r.observaciones(),r.usuarioOrigen(),OffsetDateTime.parse(r.fechaHoraOrigen()));
    }
    public void exportar(Connection c, RegistroIntercambio r) throws SQLException {
        if(ejecutar(c,"UPDATE version_registro SET estado='EXPORTADO' WHERE id_registro=? AND numero_version=? AND estado IN ('PENDIENTE_ENVIO','EXPORTADO')",r.id(),r.version())!=1)
            throw new IllegalArgumentException("El registro cambió antes de exportarlo.");
    }
    public void decidir(Connection c, DecisionIntercambio d, UUID revisor, String estadoAnterior) throws SQLException {
        if(ejecutar(c,"""
            UPDATE version_registro SET estado=?, motivo_rechazo=?, id_revisor=?, fecha_revision=CURRENT_TIMESTAMP
            WHERE id_registro=? AND numero_version=? AND estado=?
            """,d.estado(),d.motivo(),revisor,d.id(),d.version(),estadoAnterior)!=1)
            throw new IllegalArgumentException("El estado del registro cambió. Actualice la lista.");
    }
    public long operacion(Connection c, ArchivoIntercambio a, String sentido, UUID usuario, String ruta) throws SQLException {
        try(PreparedStatement p=consulta(c,"""
            INSERT INTO archivo_intercambio(id_archivo,tipo,sentido,codigo_ueb,id_usuario,ruta,version_formato,resultado)
            VALUES (?,?,?,?,?,?,?,'REGISTRADO') RETURNING id_operacion
            """,a.idArchivo(),a.tipo(),sentido,a.ueb().codigo(),usuario,ruta,a.formato()); ResultSet f=p.executeQuery()) {
            f.next(); return f.getLong(1);
        }
    }
    public void detalle(Connection c,long op,UUID id,int version,boolean vincular,String resultado,String decision,String motivo,String json) throws SQLException {
        ejecutar(c,"""
            INSERT INTO detalle_intercambio(id_operacion,id_registro_externo,version_externa,id_registro,numero_version,
            resultado,decision,motivo,datos_invalidos_json) VALUES (?,?,?,?,?,?,?,?,CAST(? AS jsonb))
            """,op,id,version,vincular?id:null,vincular?version:null,resultado,decision,motivo,json);
    }
    public record RechazoArchivo(String ueb, int version, String motivo, String json) { }
    public RechazoArchivo rechazoAnterior(Connection c,UUID id) throws SQLException {
        try(PreparedStatement p=consulta(c,"""
            SELECT a.codigo_ueb,d.version_externa,d.motivo,d.datos_invalidos_json::text FROM detalle_intercambio d
            JOIN archivo_intercambio a USING(id_operacion)
            WHERE a.tipo='DATOS' AND a.sentido='IMPORTAR' AND d.id_registro_externo=?
            AND d.decision='RECHAZADO' AND d.datos_invalidos_json IS NOT NULL
            ORDER BY d.version_externa DESC LIMIT 1
            """,id);ResultSet f=p.executeQuery()) {
            return f.next()?new RechazoArchivo(f.getString(1),f.getInt(2),f.getString(3),f.getString(4)):null;
        }
    }
    public List<DecisionIntercambio> respuestas(Connection c,String ueb) throws SQLException {
        // Se incluyen decisiones previas para recuperar respuestas perdidas. Una clave nunca aparece dos veces.
        String sql="""
            SELECT v.id_registro AS id,v.numero_version AS version,v.estado,v.motivo_rechazo AS motivo
            FROM version_registro v JOIN registro r USING(id_registro)
            WHERE r.codigo_ueb=? AND v.estado IN ('ACEPTADO','RECHAZADO')
            UNION
            SELECT d.id_registro_externo,d.version_externa,d.decision,d.motivo FROM detalle_intercambio d
            JOIN archivo_intercambio a USING(id_operacion) WHERE a.codigo_ueb=? AND a.tipo='DATOS'
            AND a.sentido='IMPORTAR' AND d.decision='RECHAZADO' AND d.datos_invalidos_json IS NOT NULL
            ORDER BY id,version
            """;
        List<DecisionIntercambio> lista=new ArrayList<>();
        try(PreparedStatement p=consulta(c,sql,ueb,ueb); ResultSet f=p.executeQuery()) {
            while(f.next()) lista.add(new DecisionIntercambio(f.getObject(1,UUID.class),f.getInt(2),f.getString(3),f.getString(4)));
        }
        return lista;
    }
    public List<Ueb> unidades(Connection c) throws SQLException {
        List<Ueb> lista=new ArrayList<>();
        try(PreparedStatement p=consulta(c,"SELECT codigo_ueb FROM ueb ORDER BY nombre");ResultSet f=p.executeQuery()) {
            InstalacionDAO dao=new InstalacionDAO();
            while(f.next()) lista.add(dao.buscarUeb(c,f.getString(1)));
        }
        return lista;
    }
}
