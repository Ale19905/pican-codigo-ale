# PICAN — Versión 1.0.0

## Distribución portátil (1.0.0)

Consulte `docs/EMPAQUETADO.md` para generar y ejecutar PICAN sin IntelliJ ni Maven. El perfil Maven `distribucion` incorpora Java y las bibliotecas de la aplicación en una imagen portátil para el sistema operativo del JDK empleado. PostgreSQL sigue siendo un servicio externo. La distribución usa la carpeta `PICAN` del directorio personal para leer los dos archivos de configuración; el entorno de desarrollo conserva las rutas anteriores. No hay cambios SQL ni funcionalidades de negocio nuevas.

## Actualización desde 0.9.0 (histórico: versión 0.10.0)

Cerrar la aplicación. **Eliminar la carpeta `src` anterior y copiar la nueva completa (no fusionarlas)**, ya que se retiraron tres clases. Reemplazar `pom.xml` y `README.md`; copiar `docs/` para el plan de pruebas. Conservar `configuracion.properties`, `instalaciones.properties` y las bases existentes. No ejecutar scripts SQL. Recargar Maven y ejecutar `clean javafx:run`. El administrador conserva Usuarios, Configuración e Historial de operaciones. Los eventos anteriores permanecen intactos.

Ejecutar el método `main` de `com.pican.PruebasIntegrales` desde IntelliJ después de `clean test-compile`. Agrupa las pruebas de lógica, serialización y exportación; no sustituye la prueba real en las tres instalaciones. Seguir `docs/PRUEBAS_INTEGRALES.md`.

## Guía de producción (desde 0.3.0)

1. Cerrar PICAN. Reemplazar `src` y `pom.xml`, y actualizar este README. Conservar `configuracion.properties` e `instalaciones.properties`. No volver a ejecutar los scripts SQL: no hay cambios de esquema.
2. Recargar Maven y ejecutar `clean javafx:run` desde la ventana Maven de IntelliJ (JDK 21).
3. En una UEB, entrar con el Jefe de UEB. Si aún no existe, crearlo desde Usuarios con el administrador local.
4. Abrir **Partes de producción → Nuevo parte**. El formulario muestra solo los campos aplicables a la actividad definida durante la configuración. Completar las cantidades; se admiten coma o punto decimal, sin separadores de miles. Pienso y carne admiten hasta tres decimales, de acuerdo con PostgreSQL.
5. Guardar y verificar que el parte queda en **Pendiente de envío**, versión 1. Abrir su detalle, editar las cantidades y verificar que conserva la versión. La fecha identifica el parte y permanece fija después del alta. No se eliminan partes desde el módulo.
6. Intentar guardar otro parte para la misma fecha: se debe seleccionar el existente. Probar una fecha futura, huevos rotos superiores a los producidos y cantidades cero: están permitidos. Una cantidad negativa o un campo obligatorio vacío deben bloquear el formulario. La sobreocupación solo requiere confirmar la advertencia.
7. Probar los filtros de fecha y estado, y el historial de versiones. Cerrar sesión y volver a entrar para comprobar la persistencia.
8. Cambiar de instalación y verificar que la otra UEB no ve esos registros. La central no recibe partes automáticamente; utiliza el módulo de intercambio por archivo.

**Versiones y estados:** los partes nuevos y pendientes que no se han exportado mantienen su versión al editarlos. Una corrección de un parte rechazado crea una nueva versión pendiente y conserva la anterior. Los exportados y aceptados son de solo lectura. El flujo de exportación/rechazo se comprueba con el módulo de intercambio. En la lista se muestra la última versión de cada parte; el historial permite consultar todas. Se registra auditoría junto con cada cambio, en la misma transacción.

**Código:** `DatosProduccion` y `ParteDiario` representan los datos; `ParteDiarioDAO` trabaja con `registro` y `version_registro`; `ProduccionService` aplica las reglas; `PartesProduccionController` y `FormularioParte` presentan la lista y el formulario. La vista principal está en `fxml/ueb/partes-produccion.fxml` y comparte el CSS existente. Los campos no aplicables se guardan como NULL y las cantidades cero como 0.

**Pruebas:** `com.pican.service.PruebasProduccion` tiene un main ejecutable desde IntelliJ y verifica las reglas puras de producción y edición. No requiere PostgreSQL. Las pruebas de persistencia, JavaFX y del intercambio completo se realizan en las instalaciones locales.

## Actualizar desde 0.2.1 y probar usuarios

1. Cerrar PICAN. Sustituir `src` y `pom.xml` por los de esta versión. Actualizar el README. Conservar `configuracion.properties` e `instalaciones.properties` del equipo.
2. No ejecutar los scripts SQL de nuevo: el esquema y los datos iniciales son los mismos. Las tres instalaciones ya configuradas siguen disponibles.
3. Recargar Maven en IntelliJ y ejecutar `clean javafx:run` en la ventana Maven (no en PowerShell).
4. Acceder a la central con su administrador, entrar en **Usuarios** y crear dos cuentas: `produccion01` (Especialista de Producción) y `estadistica01` (Especialista de Estadística). Elegir contraseñas propias de al menos 8 caracteres y máximo 72 bytes UTF-8.
5. Cambiar a cada UEB, iniciar sesión con su administrador local y crear una cuenta `jefe01` con rol Jefe de UEB. Puede usarse el mismo nombre en distintas instalaciones.
6. Comprobar inicio de sesión con cada cuenta, sus menús y que no aparece la gestión de usuarios para los roles no administradores.
7. Probar nombre duplicado, edición, restablecimiento de contraseña y desactivación/reactivación de una cuenta de prueba. La cuenta inactiva no puede iniciar sesión. No se permite desactivar al administrador autenticado ni retirar su propio rol. No se eliminan cuentas físicamente.
8. Volver a la central y comprobar que sus usuarios no cambiaron al gestionar las UEB.

Los cambios de cuentas y sus eventos de auditoría se guardan en una transacción. Los datos de sesión se renuevan al iniciar sesión (si modifica su propio nombre, cierre y vuelva a entrar para actualizar el encabezado). La gestión de cuentas no sincroniza usuarios con otras bases. Los menús muestran las funciones autorizadas para cada rol.

La prueba `com.pican.service.PruebasUsuarios` tiene un `main` ejecutable desde IntelliJ y verifica validaciones locales sin conectarse a PostgreSQL. `PruebasConexiones` sigue disponible. Las pruebas de persistencia y autenticación completas se realizan en las instalaciones del equipo.

## Actualización: selector de instalaciones

La misma aplicación y un único servidor PostgreSQL permiten trabajar con varias bases independientes. Se conserva el asistente de configuración, autenticación BCrypt, auditoría y menú por rol de la versión 0.2.0. La versión 0.3.0 incorporó la gestión local de usuarios; la 0.4.0 incorpora los partes diarios de producción.

### Si ya tienes el proyecto funcionando

1. Cierra la aplicación y conserva una copia de tu proyecto.
2. Descomprime el ZIP. Reemplaza `src` y `pom.xml` en tu proyecto actual. Puedes reemplazar también `README.md` y `.gitignore` por sus nuevas versiones.
3. Conserva tu `configuracion.properties` real (no se incluye en el ZIP), y `instalaciones.properties` si ya existe. No vuelvas a ejecutar scripts sobre bases que ya estén preparadas: no hay cambios SQL.
4. Recarga Maven en IntelliJ y ejecuta `clean javafx:run` desde la ventana Maven, con JDK 21 y el directorio de trabajo en la raíz del proyecto.

### Selección y cambio de instalación

- Con la configuración habitual de las versiones anteriores (cualquiera de las bases `pican_central`, `pican_ueb_01`, `pican_ueb_02`), la primera ejecución muestra las tres conexiones sugeridas. No crea bases ni usuarios automáticamente. Si faltan bases o permisos, la pantalla de diagnóstico permite identificarlos y volver al selector.
- Selecciona la central o una UEB y pulsa **Continuar**. Si la base está preparada pero no configurada, se abre el asistente inicial. Si ya está configurada, se abre directamente el inicio de sesión. En caso de errores se muestra el diagnóstico.
- Para una base central elige CENTRAL, y para cada base de UEB elige UEB (la modalidad se preselecciona según los nombres convencionales). Confirma el nombre de la base antes de guardar: su modalidad queda fija. Crea un administrador local con al menos 8 caracteres y hasta 72 bytes UTF-8. La cuenta pertenece a esa instalación, no al usuario técnico PostgreSQL.
- Desde la ventana principal, pulsa **Cambiar instalación**: se registra el cierre de sesión en la base anterior y se regresa al selector. Desde el inicio de sesión o la configuración inicial también se puede regresar. El cierre de sesión habitual lleva al inicio de sesión de la misma instalación.
- **Agregar, Editar y Quitar** permiten gestionar las conexiones desde la interfaz. Quitar una conexión solo elimina su entrada de la lista; jamás borra la base ni sus datos. Los nombres y bases se conservan en `instalaciones.properties`, sin contraseñas. Todas las conexiones comparten el servidor, puerto, usuario y contraseña definidos en `configuracion.properties` (o variables `PICAN_DB_*`). Si solo dejas una conexión, se omite el selector al arrancar; podrás volver a él desde la interfaz.
- El archivo `instalaciones.properties` se crea al guardar un cambio en la lista. Si no existe, se ofrecen los tres nombres de desarrollo conocidos, o únicamente la base de la URL original si tiene otro nombre. No es necesario editar manualmente ninguno de los archivos al cambiar de instalación.

### Prueba recomendada

1. Configura `pican_central` e inicia sesión con su administrador.
2. Usa **Cambiar instalación** y elige `pican_ueb_01`. Configúrala como UEB y crea su propio administrador. Usa el mismo código de UEB que posteriormente registrarás en la central.
3. Regresa a la central y verifica que no solicita configuración otra vez y que sus credenciales son independientes.
4. Si preparaste `pican_ueb_02`, repite la prueba con esa base. Renombra las conexiones para identificarlas fácilmente.
5. Opcional: en pgAdmin consulta `SELECT current_database(), modalidad, codigo_ueb FROM instalacion;` en cada base configurada.

La aplicación no consulta directamente los datos de otra instalación desde una sesión activa. Cada servicio conserva su perfil de conexión; el intercambio productivo utiliza JSON mediante USB o una carpeta local para las pruebas. La gestión de conexiones no prepara bases nuevas ni requiere instalar otro PostgreSQL.

Las pruebas sin base de datos se encuentran en `src/test/java/com/pican/config/PruebasConexiones.java`: puedes ejecutar su método `main` en IntelliJ. Comprueban persistencia de perfiles, duplicados, selección individual y construcción de URL. Las pruebas de interfaz y autenticación contra PostgreSQL se deben realizar en el entorno de ejecución.

---

# Instalación desde cero

## Requisitos

- JDK 21.
- IntelliJ IDEA con soporte Maven (puede utilizar su Maven integrado).
- PostgreSQL 17 recomendado, ejecutándose localmente en el puerto 5432; pgAdmin o psql.
- Conexión a Internet para la primera descarga de dependencias Maven. No es necesaria para usar la base local una vez preparadas las dependencias.

## Crear las bases de datos

Para comenzar basta con `pican_central`. Se pueden crear además `pican_ueb_01` y `pican_ueb_02` para simular dos unidades. Ninguna base se conecta a las otras.

### Opción A — pgAdmin

1. Conéctese al servidor local como administrador de PostgreSQL (habitualmente `postgres`).
2. En **Login/Group Roles**, cree `pican_app`. En Definition introduzca una contraseña propia; en Privileges habilite **Can login**. No requiere ser superusuario.
3. En **Databases**, cree `pican_central`, `pican_ueb_01` y `pican_ueb_02`, asignando `pican_app` como propietario de cada base. Use UTF-8.
4. Abra Query Tool de la base concreta y conéctese como `pican_app` (puede registrar una segunda conexión al servidor con ese usuario). Es importante que el propietario de las tablas sea `pican_app`.
5. Abra y ejecute `database/01_schema.sql` y luego `database/02_catalogos.sql` en cada base nueva.
6. Solo en `pican_central`, ejecute `database/03_historicos.sql`.

No ejecute `01_schema.sql` dos veces sobre la misma base ni sobre una base que contenga información que quiera conservar. No elimina datos ni contiene DROP TABLE. Los scripts 02 y 03 se pueden repetir sin duplicar ni sobrescribir los valores existentes.

### Opción B — psql

Desde la raíz del proyecto, en una terminal con `psql` disponible:

```sh
psql -h localhost -U postgres -d postgres -f database/00_bases_desarrollo.sql
```

El script solicita la contraseña del nuevo usuario técnico. Si ya existe el rol o alguna base, utilice la opción A o cree únicamente las bases faltantes.

Luego ejecute:

```sh
psql -h localhost -U pican_app -d pican_central -v ON_ERROR_STOP=1 -f database/01_schema.sql
psql -h localhost -U pican_app -d pican_central -v ON_ERROR_STOP=1 -f database/02_catalogos.sql
psql -h localhost -U pican_app -d pican_central -v ON_ERROR_STOP=1 -f database/03_historicos.sql
```

Repita los dos primeros comandos cambiando `pican_central` por `pican_ueb_01` y `pican_ueb_02` si quiere preparar las UEB.

## Configurar el acceso JDBC

Copie `configuracion.properties.example` a `configuracion.properties` en la raíz del proyecto y complete los tres campos:

```properties
db.url=jdbc:postgresql://localhost:5432/pican_central
db.usuario=pican_app
db.contrasena=SU_CONTRASENA_DE_POSTGRESQL
```

No confunda el usuario técnico de PostgreSQL con los usuarios de PICAN. Los usuarios de PICAN se crean en el asistente de configuración inicial. El archivo local está excluido de Git; no lo comparta ni incluya contraseñas en el código. Las variables `PICAN_DB_URL`, `PICAN_DB_USUARIO` y `PICAN_DB_CONTRASENA` son una alternativa que tiene prioridad sobre el archivo. Si la contraseña contiene barras inversas, puede usar variables de entorno para evitar las reglas de escape de Java Properties.

## Abrir y ejecutar en IntelliJ IDEA

1. **File → Open** y seleccione la carpeta `PICAN` (la que contiene `pom.xml`). Abra como proyecto Maven y permita que IntelliJ cargue las dependencias.
2. En **File → Project Structure → Project SDK**, elija JDK 21. En **Settings → Build Tools → Maven → Runner**, seleccione también JDK 21.
3. En la ventana Maven, seleccione **Execute Maven Goal** (o cree una configuración Maven), introduzca `clean javafx:run` y utilice la raíz del proyecto como directorio de trabajo.
4. Ejecute. Si tiene Maven instalado en la terminal, también puede usar:

```sh
mvn clean javafx:run
```

No es necesario añadir manualmente `--module-path`. Maven descarga JavaFX para la plataforma y ejecuta el lanzador `Main`.

## Resultado esperado

Si la comprobación detecta problemas, la ventana de diagnóstico muestra el nombre de la base seleccionada, la versión del servidor, el número de tablas, los catálogos, la modalidad y la cantidad de referencias. En la base central nueva, después de ejecutar los tres scripts, se espera:

| Campo | Valor |
|---|---|
| Estado | Base de datos preparada |
| Tablas del modelo | 15 de 15 |
| Catálogos iniciales | Cargados |
| Modalidad | Sin configurar |
| Referencias históricas | 244 |

En las UEB, después de los scripts 01 y 02, habrá 0 referencias históricas. La modalidad se define en el asistente de configuración inicial. El botón **Volver a comprobar** repite el diagnóstico de la base seleccionada.

Si falla la conexión, compruebe que PostgreSQL esté iniciado, que la base exista y que las credenciales coincidan. Si aparecen menos de 15 tablas, revise en qué base ejecutó el esquema y si pican_app tiene permisos sobre las tablas. Si faltan los catálogos, ejecute el script 02. El diagnóstico comprueba presencia de las tablas y cantidades de catálogos; no sustituye una verificación completa del esquema.

## Estructura del código

```text
src/main/java/com/pican/
  Main.java                         Punto de entrada
  App.java                          Carga la ventana JavaFX
  config/                           Configuración y conexión JDBC
  model/                            Enumeraciones de dominio
  dto/                              Resultado del diagnóstico
  dao/                              Consultas SQL
  service/                          Coordinación y lógica de negocio
  controller/                       Eventos y estado visual
  security/ y util/                  Autenticación y funciones auxiliares
src/main/resources/
  fxml/common/                       Selector, diagnóstico, configuración, login y ventana principal
  css/pican.css                     Paleta y estilos compartidos
  images/                           Logotipo e icono reemplazables
database/                           Creación y preparación de PostgreSQL
```

El diagnóstico utiliza `DiagnosticoService → DiagnosticoDAO → PostgreSQL`. El selector y los servicios comparten el perfil activo sin mezclar datos entre bases. JDBC se ejecuta fuera del hilo gráfico. Las conexiones se cierran con try-with-resources. El código mantiene los términos del negocio en español, sin abreviaturas innecesarias ni SQL en los controladores. No se usa Spring ni Hibernate.

## Datos iniciales

El script 02 contiene los 11 municipios de Pinar del Río (códigos internos de PICAN), 2 productos, 6 destinos y 8 combinaciones válidas. Los datos productivos iniciales de cada UEB se introducirán mediante el asistente, no se inventan unidades ni partes.

El script 03 contiene 244 referencias de las cuatro tablas del DCUS actualizado; 60 filas de planes de huevos (2021–2030, unificando ambos renglones municipales en la categoría acordada), y dos metas 2030: 241.400.000 huevos y 10.051.900 kg de carne. Las proyecciones de carne de la tabla 3 se preservan con `conciliado = false`; no se usan como planes operativos. Los históricos no se mezclan con registros de producción.

## Comprobaciones

Puede ejecutar `database/04_pruebas_integridad.sql` en una base de desarrollo preparada para comprobar las restricciones básicas. En psql:

```sh
psql -h localhost -U pican_app -d pican_central -v ON_ERROR_STOP=1 -f database/04_pruebas_integridad.sql
```

El script crea registros temporales dentro de una transacción y los revierte. Comprueba que se permiten fechas futuras, sobreocupación y huevos rotos superiores a los producidos; y que se rechazan duplicados, cantidades negativas, rechazos sin motivo, dos versiones aceptadas y combinaciones producto/destino inválidas. No prueba la lógica de estados ni los permisos de la aplicación; para ello se requieren las pruebas de servicios e integración.

## Próximo incremento

Intercambio mediante archivos JSON (producción y distribución).

## Recursos

- JavaFX y Maven: https://openjfx.io/openjfx-docs/maven
- Catálogo territorial: https://es.wikipedia.org/wiki/Municipios_de_Cuba (nombres de municipios; los códigos internos no son códigos administrativos oficiales).
- Datos de negocio: DCUS PICAN actualizado, DCUN PICAN actualizado y Modelo de datos PICAN.
- El recurso `logo-pican.png` es provisional. Se puede sustituir, junto con el icono, sin modificar los controladores.

## Versión 0.5.0 — Distribución

Para actualizar una instalación existente, cierre la aplicación, sustituya `src`, `pom.xml` y este README. Conserve `configuracion.properties` e `instalaciones.properties`. No requiere migraciones SQL ni cambios en los datos existentes.

Entre como Jefe de UEB y abra **Distribución**. Seleccione fecha, producto y destino; introduzca la cantidad total distribuida en esa fecha y observaciones opcionales. El catálogo de PostgreSQL determina los destinos y la actividad de la UEB determina los productos. Los huevos se registran en unidades enteras y la carne en kg (hasta tres decimales). Se admite cero y fechas futuras. No se controla inventario ni se exige un parte productivo del mismo día.

Cada combinación de fecha, producto y destino tiene un único registro. Para añadir una segunda entrega del mismo día, edite la cantidad total si el registro está pendiente. La fecha, producto y destino permanecen fijos. Los registros rechazados generan una nueva versión al corregirlos; los exportados y aceptados no se editan. Todas las operaciones se restringen a la instalación y usuario activo. Los registros permanecen pendientes hasta que se exporten mediante el módulo de intercambio.

Se conserva el ajuste de tamaño y contraste de `FormularioParte.java`. El menú utiliza una clase de estilo específica para la sección activa, independiente del foco del teclado.

Pruebas locales recomendadas: comprobar los dos productos y sus destinos, cantidades cero/negativas/decimales, duplicados, edición del total, detalle e historial; cambiar de UEB y comprobar la independencia de los registros. Verificar también que la primera opción después de Inicio permanece marcada cuando termina una consulta y que la selección no cambia al usar Tab.


## Versión 0.6.0 — Intercambio de información y validaciones

No requiere ejecutar nuevamente los scripts de base de datos. Conservar
`configuracion.properties` e `instalaciones.properties`. Recargar Maven para
obtener Jackson, dependencia utilizada para leer y escribir JSON.

### Circuito de prueba con las tres bases existentes

1. Iniciar sesión como Jefe de UEB. Crear dos partes y una distribución.
2. En Exportar información, generar un archivo JSON en una carpeta local o USB.
3. La primera vez para cada UEB, cambiar a la central y entrar como Especialista
   de Producción. Abrir Unidades productivas → Registrar ficha desde JSON y
   seleccionar el mismo envío. Confirmar la ficha. Esto solo registra su
   infraestructura; no importa todavía los partes. Repetir para la otra UEB.
4. Iniciar sesión como Especialista de Estadística. En Importar y revisar,
   importar el archivo. Seleccionar un parte, consultar su detalle, rechazarlo
   con un motivo y aceptar los restantes. Los aceptados quedan bloqueados.
5. En Exportar respuestas, seleccionar la UEB y guardar el JSON correspondiente.
6. Regresar a la UEB y utilizar Importar respuesta. Comprobar los estados en
   Partes de producción y Distribución. Corregir el rechazado y comprobar que
   aumenta su versión. Exportar de nuevo junto con los registros nuevos.
7. Repetir el circuito hasta aceptar la corrección. Importar dos veces el mismo
   archivo para comprobar que no se duplica la información. Importar una
   respuesta antigua: no debe cambiar una versión más reciente.
8. Intentar importar una respuesta de otra UEB o un archivo de tipo incorrecto:
   debe mostrarse un error sin alterar la información.
9. Probar cantidades negativas y fraccionarias de huevos, tanto al crear como al
   editar distribuciones: debe aparecer un diálogo y el formulario debe permanecer
   abierto con los datos introducidos. Comprobar también producción y usuarios.

Los archivos contienen la ficha fija de la UEB, UUID, número de versión y datos
productivos o decisiones. No incluyen contraseñas ni conexiones a otras bases.
Las respuestas incluyen decisiones anteriores para recuperar archivos perdidos.
Los registros exportados sin respuesta pueden reenviarse sin cambiar la versión.
No se admiten archivos mayores de 25 MB. Los errores estructurales de formato
cancelan la importación; los errores de negocio de registros identificables
se conservan en el historial de intercambio y generan una decisión de rechazo.
Las identidades de registro (fecha, producto y destino) siguen siendo inmutables;
si un archivo externo las altera o contiene una secuencia de versiones inválida,
se rechaza la importación. Las validaciones no bloqueantes permanecen visibles.
El archivo temporal de exportación se publica después de confirmar la transacción;
si falla la escritura final, se pueden repetir las exportaciones sin respuesta.

### Pruebas sin PostgreSQL

Con las dependencias reales disponibles, ejecutar desde Maven:

```
test-compile exec:java -Dexec.mainClass=com.pican.service.PruebasIntercambio -Dexec.classpathScope=test
test-compile exec:java -Dexec.mainClass=com.pican.service.PruebasJson -Dexec.classpathScope=test
```

Las clases de pruebas también pueden ejecutarse directamente en IntelliJ mediante
sus métodos `main`. La prueba del ciclo completo requiere las bases configuradas.


## Versión 0.7.0 — Planificación e infraestructura

**Actualización:** reemplazar `src`, `pom.xml` y `README.md` por los de esta versión.
Conservar `configuracion.properties` e `instalaciones.properties`. No ejecutar de nuevo
los scripts SQL: las tablas, datos históricos y registros existentes permanecen intactos.
No hay dependencias nuevas respecto de 0.6.0.

### Especialista de Producción (central)

- **Unidades productivas:** consultar las UEB, abrir su ficha completa, ver los totales de
  infraestructura y registrar una unidad manualmente o desde un envío JSON. El código y
  la infraestructura deben coincidir con la instalación local; no se consultan otras bases.
  Las fichas registradas se conservan sin edición ni eliminación.
- **Plan de destinos:** elegir año y producto y pulsar Consultar. Aparecen todos los destinos
  autorizados y el plan existente, si lo hay. Editar plan anual abre el formulario completo;
  indicar cantidades para todos los destinos (0 si no se planifica distribución). El total
  se actualiza al escribir. Guardar aplica los cambios en una transacción. Los datos de
  huevos son unidades enteras; los de carne son kg con hasta tres decimales, y se muestra
  la conversión a toneladas. Cancelar no modifica el plan. Los valores que no se cambien
  mantienen el origen original. Los cambios se registran en auditoría.
- **Metas productivas:** seleccionar año y producto; registrar o editar una meta positiva.
  Por defecto se abre 2030, con las metas precargadas si se ejecutó 03_historicos.sql.
  La base 2019 procede de la Tabla 4 y el incremento se recalcula al escribir. La base
  permanece de solo lectura. Si falta una base positiva, no se calcula el incremento.
- **Referencias del Programa Avícola:** botón de consulta disponible en las tres pantallas.
  Filtrar por tabla o año; seleccionar filas para conocer la fuente y las observaciones.
  No altera las cifras ni copia proyecciones pendientes de conciliación a los planes.

El Especialista de Estadística dispone de las mismas consultas de UEB, planes, metas y
referencias en modo de solo lectura. El Jefe de UEB y el Administrador no pueden modificar
la planificación. Los cambios se validan también en el servicio.

### Correcciones

- Distribución: fecha, producto y destino se validan por separado antes de la cantidad.
  Dejar el destino vacío tras elegir el producto muestra «Seleccione un destino válido».
  También hay mensajes independientes para cantidades vacías, negativas y fraccionarias
  de huevos. El formulario permanece abierto y se enfoca el campo que debe corregirse.
- Menú lateral desplazable para que los nuevos accesos de Estadística sean visibles con
  una ventana pequeña.
- Las nuevas altas de UEB que producen huevos requieren capacidad positiva, según CU-08.
  No se modifican las fichas ya registradas. Las instalaciones locales nuevas aplican la
  misma regla. No se añade una restricción SQL que afecte a los datos ya guardados.

### Pruebas de esta versión

Ejecutar el método `main` de `com.pican.service.PruebasPlanificacion` y de
`com.pican.service.PruebasDistribucion` desde IntelliJ. Las pruebas puras no necesitan
PostgreSQL. Para comprobar la persistencia, entrar como Especialista de Producción,
consultar los planes de huevos de 2021–2030 y las metas de 2030, registrar un plan para
un año de prueba y editar una meta de otro año. Cerrar sesión y comprobar que se conservan.
Entrar como Estadística y comprobar que puede consultar, pero no guardar. Verificar que
las UEB registradas mediante JSON siguen disponibles para el intercambio.

En las versiones posteriores se incorporaron informes e indicadores consolidados (CU-11) y consulta de auditoría (CU-14).


## Versión 0.8.0 — Indicadores e informes (CU-11)

Actualizar `src`, `pom.xml` y este README. Mantener `configuracion.properties` e
`instalaciones.properties`. No ejecutar SQL ni recrear bases existentes. Maven
resolverá PDFBox y Apache POI para las exportaciones PDF y XLSX.

- Inicio: indicadores del mes actual para roles productivos; cuentas activas e
  inactivas para administradores. No concede permisos adicionales.
- Indicadores e informes: infraestructura actual; eficiencia; distribución;
  cumplimiento de metas (solo central, acumulado desde 1 de enero hasta corte);
  control diario de partes esperados y estados. Los informes centrales de
  producción/distribución utilizan solo registros aceptados. En local se utilizan
  últimas versiones propias, con indicación de estados.
- Filtros: rango inclusivo hasta 3660 días; infraestructura sin período. Central
  puede filtrar por UEB salvo metas. Para comparar distribución contra el plan,
  elegir todas las UEB y desde 1 de enero hasta el corte del mismo año. No se
  prorratea el plan anual. La cobertura toma las UEB actualmente registradas
  durante todo el rango solicitado; un faltante no equivale a cero. No se
  recalcula la viabilidad de la masa. Los históricos siguen separados en
  Referencias del Programa Avícola.
- Exportaciones: tablas, filtros, fecha de emisión, notas y unidades (no gráficos),
  auditoría de exportación. Excel conserva números salvo valores con más de 15
  cifras significativas, exportados como texto para evitar pérdida de precisión.
  Si el archivo se guarda pero falla la auditoría, se indica expresamente.
- Pruebas: ejecutar `com.pican.service.PruebasInformes` y
  `com.pican.util.PruebasExportacionInforme` mediante sus main en IntelliJ.
  La segunda requiere las dependencias reales de Maven. Verificar JavaFX y las
  consultas SQL en las instalaciones locales. Las pruebas de reglas de cálculo
  no requieren PostgreSQL.

La configuración administrativa y el historial de operaciones se incorporaron en la versión siguiente.

## Administración (CU-13 / CU-14)

Actualizar `src`, `pom.xml` y este README; conservar los dos archivos locales
`configuracion.properties` e `instalaciones.properties`. No hay migración SQL
ni dependencias Maven nuevas.

- **Configuración:** consulta de identidad, base, ficha local de UEB (si procede),
  municipios, productos, destinos y roles. Los datos de infraestructura y la
  modalidad quedan fijos. La coincidencia con la ficha central se verifica manualmente.
- **Historial de operaciones:** filtros por fecha, nombre de usuario y acción;
  páginas de 500 eventos, detalle, resultado y motivo si están disponibles. El
  nombre del usuario se consulta en el catálogo actual, no se reconstruye su
  nombre histórico si posteriormente fue editado.
- **Control de partes:** conserva tabla y filtros; incorpora gráfico circular
  con leyenda de cantidades y porcentajes, coloreados por estado. Los otros
  informes mantienen sus gráficos de barras.

