# PICAN 1.0.0 — Instalación automática desde el repositorio

## Objetivo

Después de clonar el repositorio, ejecutar un comando que prepare PostgreSQL local,
cree el rol técnico `pican_app`, las bases `pican_central` y `pican_ueb_01`, cargue
el esquema y los catálogos, genere la configuración privada y abra PICAN. No se
crean usuarios internos ni se registra la identidad de las instalaciones: ese
paso corresponde al asistente de la aplicación. Los perfiles de conexión sí se
precrean para evitar introducir los nombres de bases durante la presentación.

## Integración con GitHub

Copiar **el contenido** de este paquete a la raíz del proyecto, junto a `pom.xml`:

```
PICAN/
  pom.xml
  src/
  database/                  (scripts originales, conservar)
  instalar-ubuntu.sh
  instalar-windows.ps1
  INSTALACION_AUTOMATICA.md
  instalacion/
    sql/
      01_cargar_central.sql
      02_cargar_ueb.sql
      verificar.sql
```

El paquete no reemplaza el proyecto, el POM ni las clases Java. Los dos SQL de
carga son los del starter kit original, sin cambios. Mantener las exclusiones ya
presentes en `.gitignore`:

```
/target/
/configuracion.properties
/instalaciones.properties
*.backup
*.dump
```

No publicar archivos de configuración reales, contraseñas, ni datos de pruebas.
Los scripts se pueden versionar: no contienen ninguna contraseña fija.

## Ubuntu (objetivo: Ubuntu Desktop 24.04 LTS)

Se necesita una sesión gráfica, permisos `sudo` e Internet la primera vez para
instalar paquetes y obtener las dependencias Maven. No hace falta instalar
IntelliJ, pgAdmin ni JavaFX manualmente. Si Git no está instalado:

```bash
sudo apt update && sudo apt install -y git
```

Después de clonar el repositorio (sustituir la URL por la real):

```bash
git clone URL_DEL_REPOSITORIO PICAN-proyecto
cd PICAN-proyecto
bash instalar-ubuntu.sh
```

No usar `sudo bash instalar-ubuntu.sh`: el script usa sudo únicamente para
operaciones del sistema y PostgreSQL. Maven y PICAN se ejecutan como el usuario
normal. El script usa PostgreSQL local en `127.0.0.1:5432`, instala los paquetes
faltantes, utiliza JDK 21 y genera la imagen portable con jpackage. Se omite la
compilación/ejecución de tests para el empaquetado, no para certificar pruebas.

Variantes:

```bash
bash instalar-ubuntu.sh --no-abrir  # preparar y empaquetar sin abrir la interfaz
bash instalar-ubuntu.sh --solo-bd   # preparar solo bases y configuracion
```

Para volver a abrir PICAN sin instalar ni compilar:

```bash
./target/distribucion/PICAN/bin/PICAN
```

`mvn clean` elimina `target`. Si se desea conservar una copia portable, copiar
la carpeta `target/distribucion/PICAN` completa fuera del repositorio; abrir
`bin/PICAN` desde esa copia. La imagen Linux se debe generar en Linux; no sirve
la imagen Windows. El runtime incluido es específico de plataforma/arquitectura.

## Windows 11 (alternativa)

La variante PowerShell requiere PostgreSQL local previamente instalado con
servicio iniciado, puerto 5432 y contraseña del administrador `postgres`.
Detecta `psql.exe` en PATH o en `Program Files\PostgreSQL`. No necesita pgAdmin.
Si todavía no existe el ejecutable portable, requiere JDK 21 (`JAVA_HOME`) y
Maven (`mvn.cmd` en PATH). Alternativamente, copiar la distribución Windows
completa previamente generada en `target\distribucion\PICAN`.

Desde PowerShell, situado en el repositorio:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\instalar-windows.ps1
```

La opción Bypass aplica únicamente al proceso de PowerShell lanzado; no modifica
la política del equipo. Revisar el script antes de ejecutarlo. Se pedirá la
contraseña de `postgres` de forma oculta; el rol técnico tiene una contraseña
independiente. Para preparar solo las bases:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\instalar-windows.ps1 -SoloBD
```

Si ya hay una imagen portable, se reutiliza. Si se quiere regenerarla, usar
Maven con JDK 21: `mvn clean package -Pdistribucion -Dmaven.test.skip=true`.
Abrir `target\distribucion\PICAN\PICAN.exe` (conservar toda la carpeta).

## Primera apertura

El selector muestra Dirección Central y UEB 01. Elegir Central y Continuar:
seleccionar modalidad CENTRAL y crear su administrador. Volver al selector,
elegir UEB 01, seleccionar modalidad UEB, introducir su infraestructura y crear
su administrador. Los perfiles son nombres visibles, no fijan automáticamente
la modalidad: elegir la correcta en cada asistente. Luego se puede iniciar
sesión normalmente. Si se quiere intercambiar registros, registrar la ficha de
la UEB también en Central antes de importar sus partes.

El usuario `pican_app` solo sirve para JDBC; nunca se utiliza para iniciar sesión
en la interfaz. Los usuarios internos se crean desde PICAN y sus contraseñas se
almacenan mediante el mecanismo existente de la aplicación.

En una instalación nueva se esperan:

| Elemento | Central | UEB |
|---|---:|---:|
| Tablas | 15 | 15 |
| Municipios | 11 | 11 |
| Productos | 2 | 2 |
| Destinos | 6 | 6 |
| Combinaciones | 8 | 8 |
| Referencias históricas | 244 | 0 |
| Planes | 60 | 0 |
| Metas | 2 | 0 |
| Instalaciones / usuarios internos | 0 / 0 | 0 / 0 |

## Seguridad y reejecución

- La contraseña técnica se genera aleatoriamente y se almacena localmente en
  `~/PICAN/configuracion.properties` y en el repositorio local (para IntelliJ).
  En Linux ambos archivos se crean con permisos 600. Windows usa los permisos
  heredados del perfil local y del repositorio; mantenerlos en una ubicación
  privada y no compartida. Los archivos no se deben publicar.
- Si existe una configuración local compatible se conserva. No se restablece
  automáticamente la contraseña de un rol preexistente. Si ya existe el rol y
  faltan los archivos, recuperar la configuración original en vez de inventar
  otra contraseña. Los formatos existentes complejos, puertos distintos o
  credenciales no compatibles requieren ajuste manual; no se sobrescriben.
- Si una base contiene tablas, no se recarga ni se borran sus datos: solo se
  comprueba acceso, las 15 tablas, permisos y los catálogos. Una base parcialmente
  preparada o de otra versión puede requerir revisión manual. No se aplica una
  migración automática, ni se otorgan permisos indiscriminados a bases ajenas.
- En una base nueva, el rol técnico es propietario y ejecuta los SQL. Esto evita
  el problema de tablas creadas como `postgres` sin permisos para la aplicación.
- Si ya hay perfiles guardados se conservan; añadir manualmente cualquier
  conexión que falte. En una instalación limpia se generan exactamente dos.
- Los scripts no cambian pg_hba.conf, no habilitan conexiones remotas, no eliminan
  bases, ni trasladan los datos de pruebas de otra PC.
- La instalación inicial puede necesitar descargas. Para la evaluación conviene
  realizar una prueba previa en la PC destino. Después de preparar PostgreSQL y
  la distribución, el uso de PICAN no requiere Internet.

## Diagnóstico

En Ubuntu: `pg_lsclusters` y `pg_isready -h 127.0.0.1 -p 5432`. Si el servicio
usa otro puerto, el instalador se detiene sin cambiarlo. La consola indica la
etapa que falló. Comprobar que la configuración y el servidor corresponden a
la misma instalación. No ejecutar los SQL de carga de nuevo sobre bases usadas.

## Alcance de la validación del paquete

Los SQL de carga se conservaron del starter kit, y las rutas y propiedades se
contrastaron con el código de PICAN 1.0.0. Se comprobó la sintaxis Bash y se ejecutó dos veces la rama `--solo-bd` con comandos PostgreSQL/sudo simulados: la segunda ejecución no volvió a crear el rol, las bases ni a cargar los SQL. Se compilaron y ejecutaron las clases Java originales de configuración para verificar que ambas ubicaciones reconocen los dos perfiles generados. Estas pruebas no sustituyen una ejecución con PostgreSQL real. La instalación real, el empaquetado y la interfaz deben verificarse en Ubuntu Desktop y, si se utiliza, en Windows. PowerShell no se ejecutó en este entorno. El script PowerShell no instala el
servidor PostgreSQL de Windows. No se promete un tiempo fijo de instalación:
las descargas iniciales pueden ser la parte más lenta.
