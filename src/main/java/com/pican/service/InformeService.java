package com.pican.service;

import com.pican.config.*;
import com.pican.dao.*;
import com.pican.model.*;
import com.pican.model.Informe.*;
import com.pican.model.Planificacion.*;
import com.pican.security.Sesion;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static com.pican.model.Informe.fila;
import static com.pican.service.CalculosInforme.*;

public final class InformeService {
    private final Sesion sesion;
    private final PerfilConexion perfil = ContextoConexion.actual();
    private final InformeDAO dao = new InformeDAO();
    private final PlanificacionDAO planes = new PlanificacionDAO();
    public InformeService(Sesion sesion) { this.sesion = Objects.requireNonNull(sesion); }
    private boolean central() { return sesion.instalacion().modalidad() == Modalidad.CENTRAL; }
    private Connection abrir() throws IOException, SQLException {
        return new ConexionBaseDatos(ConfiguracionBaseDatos.cargar(perfil)).abrir();
    }
    private void verificar(Connection c) throws SQLException {
        Instalacion i = new InstalacionDAO().consultar(c);
        if (i == null || !i.id().equals(sesion.instalacion().id())) throw new IllegalArgumentException("Instalación incorrecta.");
        Usuario u = new UsuarioDAO().buscarPorId(c, i.id(), sesion.idUsuario());
        if (u == null || !u.activo() || u.rol() != sesion.rol()) throw new IllegalArgumentException("No tiene permiso para esta operación.");
    }
    private void permisoInformes() {
        if (sesion.rol() == Rol.ADMINISTRADOR || !sesion.rol().permitidoEn(sesion.instalacion().modalidad()))
            throw new IllegalArgumentException("No tiene permiso para consultar informes productivos.");
    }
    private List<Ueb> unidades(Connection c) throws SQLException {
        return new IntercambioDAO().unidades(c).stream().filter(u -> central() || u.codigo().equals(sesion.instalacion().codigoUeb())).toList();
    }
    public List<Ueb> unidades() throws IOException, SQLException {
        permisoInformes();
        try (Connection c = abrir()) { verificar(c); return unidades(c); }
    }
    public static void validarPeriodo(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || desde.isAfter(hasta)) throw new IllegalArgumentException("Seleccione un período válido.");
        if (desde.getYear() < 1 || hasta.getYear() > 9999 || ChronoUnit.DAYS.between(desde, hasta) > 3659)
            throw new IllegalArgumentException("Seleccione un período de hasta 3660 días, entre los años 1 y 9999.");
    }
    public Informe consultar(Filtro f) throws IOException, SQLException {
        permisoInformes();
        Objects.requireNonNull(f.tipo());
        if (f.tipo() == Tipo.METAS && (!central() || f.ueb() != null)) throw new IllegalArgumentException("Las metas corresponden al total de PICAN.");
        if (f.tipo() != Tipo.INFRAESTRUCTURA) validarPeriodo(f.desde(), f.hasta());
        if (f.tipo() == Tipo.METAS && !f.desde().equals(f.hasta().withDayOfYear(1)))
            throw new IllegalArgumentException("Seleccione desde el 1 de enero hasta la fecha de corte del mismo año.");
        if (!central() && f.ueb() != null && !f.ueb().equals(sesion.instalacion().codigoUeb())) throw new IllegalArgumentException("Solo puede consultar su propia UEB.");
        try (Connection c = abrir()) {
            c.setAutoCommit(false); c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            verificar(c);
            List<Ueb> us = unidades(c).stream().filter(u -> f.ueb() == null || u.codigo().equals(f.ueb())).toList();
            if (f.ueb() != null && us.isEmpty()) throw new IllegalArgumentException("Seleccione una UEB registrada.");
            String alcance = f.ueb() == null ? (central() ? "Total PICAN (UEB registradas)" : sesion.instalacion().codigoUeb()) : f.ueb();
            String filtros = alcance + (f.tipo() == Tipo.INFRAESTRUCTURA ? " | Infraestructura registrada" : " | " + f.desde() + " a " + f.hasta());
            if (f.tipo() == Tipo.INFRAESTRUCTURA) return infraestructura(c, us, filtros);
            List<Dato> todos = dao.datos(c, f.desde(), f.hasta(), central() ? f.ueb() : sesion.instalacion().codigoUeb());
            List<Dato> datos = operativos(todos, central());
            String nota = (central() ? "Solo versiones aceptadas. " : "Última versión local de cada registro, incluidos los distintos estados. " + estados(todos) + " ") + cobertura(us, partes(datos), f);
            return switch (f.tipo()) {
                case EFICIENCIA -> eficiencia(us, partes(datos), filtros, nota);
                case DISTRIBUCION -> distribucion(c, us, datos, f, filtros, nota);
                case METAS -> metas(c, partes(datos), f, filtros, nota);
                case CONTROL -> control(us, todos, f, filtros);
                default -> throw new IllegalArgumentException("Informe no disponible.");
            };
        }
    }
    private static String estados(List<Dato> datos) {
        return "Estados (producción y distribución): " + Arrays.stream(EstadoRegistro.values())
                .map(e -> e.descripcion() + ": " + datos.stream().filter(d -> d.estado() == e).count())
                .collect(java.util.stream.Collectors.joining("; ")) + ".";
    }
    static String cobertura(List<Ueb> us, List<Dato> partes, Filtro f) {
        long esperados = us.size() * (ChronoUnit.DAYS.between(f.desde(), f.hasta()) + 1);
        return "Cobertura de partes diarios: " + partes.size() + " de " + esperados + " esperados. " +
                (esperados == 0 ? "Sin información." : partes.size() < esperados ? "Resultado parcial; un parte faltante no equivale a cero." : "Cobertura completa.") +
                " Se consideran las UEB actualmente registradas durante todo el período.";
    }
    private Informe infraestructura(Connection c, List<Ueb> us, String filtros) throws SQLException {
        List<List<Object>> filas = new ArrayList<>();
        Map<String,String> municipios = new HashMap<>();
        new InstalacionDAO().consultarMunicipios(c).forEach(m -> municipios.put(m.codigo(), m.nombre()));
        for (Ueb u : us) filas.add(fila(u.codigo()+" - "+u.nombre(), municipios.get(u.municipio()),
                (u.produceHuevos()?"Huevos":"")+(u.produceHuevos()&&u.produceCarne()?" / ":"")+(u.produceCarne()?"Carne":""),
                u.navesTotales(),u.navesPonedoras(),u.capacidadGallinas(),u.equiposBombeo(),u.tractores(),u.camiones()));
        if (!us.isEmpty()) filas.add(fila("TOTAL", "", "", us.stream().mapToLong(Ueb::navesTotales).sum(),us.stream().mapToLong(Ueb::navesPonedoras).sum(),us.stream().mapToLong(Ueb::capacidadGallinas).sum(),us.stream().mapToLong(Ueb::equiposBombeo).sum(),us.stream().mapToLong(Ueb::tractores).sum(),us.stream().mapToLong(Ueb::camiones).sum()));
        return new Informe(Tipo.INFRAESTRUCTURA.toString(), filtros, "Recursos actuales. Los históricos se consultan por separado en Referencias del Programa Avícola.",
                List.of("UEB","Municipio","Actividad","Naves","Ponedoras","Capacidad (aves)","Bombeo","Tractores","Camiones"), filas,"Aves",us.stream().map(u -> new Barra(u.codigo(), BigDecimal.valueOf(u.capacidadGallinas()))).toList());
    }
    private static Informe eficiencia(List<Ueb> us, List<Dato> p, String filtros, String nota) {
        BigDecimal huevos = suma(p,Dato::huevos), promedio = promedioGallinas(p), pienso = suma(p,Dato::pienso), carne = suma(p,Dato::carne);
        List<List<Object>> filas = List.of(fila("Huevos producidos","U",huevos),fila("Huevos producidos","MM/U",dividir(huevos,BigDecimal.valueOf(1000000))),
                fila("Huevos rotos","U",suma(p,Dato::rotos)),fila("Gallinas promedio","aves",promedio),fila("Productividad","huevo/ave",dividir(huevos,promedio)),
                fila("Pienso consumido","kg",pienso),fila("Conversión de pienso","kg/dc",dividir(pienso,huevos==null?null:huevos.movePointLeft(1))),
                fila("Aprovechamiento","%",aprovechamiento(p,us)),fila("Mortalidad acumulada","aves",suma(p,Dato::muertas)),
                fila("Carne producida","kg",carne),fila("Carne producida","t",dividir(carne,BigDecimal.valueOf(1000))));
        List<Barra> barras = us.stream().filter(Ueb::produceHuevos).map(u -> new Barra(u.codigo(),suma(p.stream().filter(d -> d.ueb().equals(u.codigo())).toList(),Dato::huevos))).filter(b -> b.valor()!=null).toList();
        return new Informe(Tipo.EFICIENCIA.toString(),filtros,nota+" Viabilidad de la masa: solo referencia histórica.",List.of("Indicador","Unidad","Resultado"),filas,"Huevos (U)",barras);
    }
    private Informe distribucion(Connection c,List<Ueb> us,List<Dato> datos,Filtro f,String filtros,String nota) throws SQLException {
        boolean comparar = central() && f.ueb()==null && f.desde().equals(f.hasta().withDayOfYear(1));
        List<List<Object>> filas = new ArrayList<>(); List<Barra> barras = new ArrayList<>();
        List<Barra> huevosGrafico = new ArrayList<>(), carneGrafico = new ArrayList<>();
        for (Producto producto : planes.productos(c)) {
            if (!central() && us.stream().noneMatch(u -> producto.codigo().equals("HUEVOS")?u.produceHuevos():u.produceCarne())) continue;
            for (DestinoPlan plan : planes.plan(c,f.hasta().getYear(),producto.codigo())) {
                var d = plan.destino();
                BigDecimal real = suma(datos.stream().filter(x -> x.tipo().equals("DISTRIBUCION") && producto.codigo().equals(x.producto()) && d.codigoDestino().equals(x.destino())).toList(),Dato::cantidad);
                if (comparar) filas.add(fila(producto.nombre(),d.destino(),producto.unidad(),real,plan.cantidad(),porcentaje(real,plan.cantidad())));
                else if (central()) filas.add(fila(producto.nombre(),d.destino(),producto.unidad(),real));
                else {
                    for (EstadoRegistro estado : EstadoRegistro.values()) {
                        BigDecimal porEstado = suma(datos.stream().filter(x -> x.tipo().equals("DISTRIBUCION") && producto.codigo().equals(x.producto()) && d.codigoDestino().equals(x.destino()) && x.estado()==estado).toList(),Dato::cantidad);
                        if (porEstado != null) filas.add(fila(producto.nombre(),d.destino(),producto.unidad(),estado.descripcion(),porEstado));
                    }
                }
                if(real!=null) (producto.codigo().equals("HUEVOS")?huevosGrafico:carneGrafico).add(new Barra(d.destino(),real));
                BigDecimal pct = porcentaje(real,plan.cantidad());
                if (comparar && pct!=null) barras.add(new Barra(producto.nombre()+" - "+d.destino(),pct));
            }
        }
        return new Informe(Tipo.DISTRIBUCION.toString(),filtros,nota+(comparar?" Plan anual global; avance acumulado hasta el corte.":" Para comparar con el plan global, seleccione todas las UEB y el período desde el 1 de enero hasta el corte del mismo año (solo central)."),
                comparar?List.of("Producto","Destino","Unidad","Real","Plan anual","Cumplimiento (%)"):central()?List.of("Producto","Destino","Unidad","Real"):List.of("Producto","Destino","Unidad","Estado","Real"),filas,
                comparar?"Cumplimiento (%)":!huevosGrafico.isEmpty()?"Huevos distribuidos (U)":"Carne distribuida (kg)",comparar?barras:!huevosGrafico.isEmpty()?huevosGrafico:carneGrafico);
    }
    private Informe metas(Connection c,List<Dato> p,Filtro f,String filtros,String nota) throws SQLException {
        List<List<Object>> filas=new ArrayList<>(); List<Barra> barras=new ArrayList<>();
        for (Meta m:planes.metas(c,f.hasta().getYear())) {
            BigDecimal real=suma(p,m.producto().codigo().equals("HUEVOS")?Dato::huevos:Dato::carne), pct=porcentaje(real,m.valor());
            filas.add(fila(m.producto().nombre(),m.producto().unidad(),real,m.valor(),pct));
            if(pct!=null) barras.add(new Barra(m.producto().nombre(),pct));
        }
        return new Informe(Tipo.METAS.toString(),filtros,nota+" Meta anual frente a producción acumulada hasta el corte.",List.of("Producto","Unidad","Real","Meta anual","Cumplimiento (%)"),filas,"Cumplimiento (%)",barras);
    }
    private Informe control(List<Ueb> us,List<Dato> todos,Filtro f,String filtros) {
        Map<String,Map<LocalDate,Dato>> partes=new HashMap<>();
        for(Dato d:partes(todos)) partes.computeIfAbsent(d.ueb(),k->new HashMap<>()).put(d.fecha(),d);
        List<List<Object>> filas=new ArrayList<>(); Map<String,Long> conteos=new LinkedHashMap<>();
        for(Ueb u:us) for(LocalDate dia=f.desde(); !dia.isAfter(f.hasta()); dia=dia.plusDays(1)) {
            Dato d=partes.getOrDefault(u.codigo(),Map.of()).get(dia);
            String estado=d==null?"Faltante":d.estado().descripcion();
            filas.add(fila(u.codigo(),dia,1,d==null?0:1,estado)); conteos.merge(estado,1L,Long::sum);
        }
        return new Informe(Tipo.CONTROL.toString(),filtros,"Un parte de producción esperado por UEB y día. Se muestra el estado de su última versión; las distribuciones no tienen frecuencia diaria obligatoria.",List.of("UEB","Fecha","Esperado","Recibido / registrado","Estado"),filas,"Partes",conteos.entrySet().stream().map(e->new Barra(e.getKey(),BigDecimal.valueOf(e.getValue()))).toList());
    }
    public Informe inicio() throws IOException, SQLException {
        if(sesion.rol()!=Rol.ADMINISTRADOR) {
            LocalDate hoy=LocalDate.now(); return consultar(new Filtro(Tipo.EFICIENCIA,hoy.withDayOfMonth(1),hoy,null));
        }
        try(Connection c=abrir()) { verificar(c); var usuarios=new UsuarioDAO().listar(c,sesion.instalacion().id());
            return new Informe("Administración",sesion.instalacion().descripcion(),"Cuentas de esta instalación.",List.of("Indicador","Cantidad"),List.of(fila("Usuarios activos",usuarios.stream().filter(Usuario::activo).count()),fila("Usuarios inactivos",usuarios.stream().filter(u->!u.activo()).count())),"",List.of()); }
    }
    public void registrarExportacion(Informe informe,String formato) throws IOException,SQLException {
        permisoInformes();
        try(Connection c=abrir()) { verificar(c); new AuditoriaDAO().registrar(c,sesion.idUsuario(),"EXPORTAR_INFORME","INFORME",informe.titulo()+" | "+informe.filtros()+" | "+formato,"CORRECTO"); }
    }
}
