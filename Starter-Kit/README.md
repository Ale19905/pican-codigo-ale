# PICAN 1.0.0 — Instalación en otra computadora

## 1. Requisitos

- Windows 11 (o Linux compatible con la distribución generada para Linux).
- PostgreSQL 17 recomendado, instalado localmente. Puerto habitual: 5432.
- pgAdmin 4 recomendado para preparar las bases (no es necesario para usar PICAN).
- Carpeta portátil completa de PICAN, generada con `clean package -Pdistribucion`.

No se necesita instalar Java, IntelliJ, Maven, Excel ni un lector PDF para ejecutar PICAN. Para visualizar los PDF exportados se puede utilizar un navegador o lector local. No se necesita Internet durante el uso: los datos son locales y el intercambio se realiza por USB o archivos. Se necesita Internet solo si hay que descargar los instaladores o dependencias del sistema. En Linux, JavaFX requiere las bibliotecas gráficas nativas habituales, como GTK 3. El paquete debe corresponder al sistema y arquitectura del equipo.

## 2. Trasladar la aplicación

Copiar **toda** la carpeta `target/distribucion/PICAN` de la computadora original a la nueva, por ejemplo a `C:\Aplicaciones\PICAN`. No copiar solo `PICAN.exe`: las carpetas `app` y `runtime` también son necesarias. En Linux, utilizar el paquete generado en Linux, conservar permisos y ejecutar `bin/PICAN`.

## 3. Preparar PostgreSQL (una sola vez)

1. Instalar PostgreSQL, preferentemente 17, con el servidor local activo y puerto 5432. Guardar la contraseña del administrador `postgres`. Instalar pgAdmin 4 si no está incluido.
2. En pgAdmin, conectarse al servidor local como `postgres`.
3. En **Login/Group Roles → Create → Login/Group Role**, crear `pican_app`. En **Definition**, definir una contraseña propia; en **Privileges**, activar **Can login**. No activar Superuser, Create roles ni Create databases. Si el rol ya existe, reutilizarlo con su contraseña actual.
4. En **Databases → Create → Database**, crear solo las bases necesarias, con propietario `pican_app` y codificación UTF-8:

| Uso | Base sugerida | Archivo SQL |
|---|---|---|
| Central | `pican_central` | `01_cargar_central.sql` |
| Primera UEB | `pican_ueb_01` | `02_cargar_ueb.sql` |
| Segunda UEB (opcional) | `pican_ueb_02` | `02_cargar_ueb.sql` |

5. Seleccionar la base recién creada en pgAdmin y abrir **Query Tool**. Abrir el archivo SQL correspondiente con el icono de carpeta y ejecutarlo completo (F5, sin seleccionar fragmentos). Puede hacerse conectado como `postgres`: el script asume el rol `pican_app` para que este sea propietario de las tablas. También puede ejecutarse directamente como `pican_app`.
6. Repetir el paso anterior en cada base nueva. El archivo UEB sirve para cualquier unidad: no contiene códigos ni nombres de UEB fijos. El tipo de instalación se elige al abrir PICAN.

**Importante:** no ejecutar estos scripts en bases con datos, ni en `postgres`. No borran tablas. La carga es transaccional y se cancela si hay un error. Si pgAdmin indica error, revisar Messages y ejecutar `ROLLBACK;` antes de reintentar en una base vacía.

Resultado esperado de la última consulta del archivo SQL:

| Dato | Central | UEB |
|---|---:|---:|
| Tablas | 15 | 15 |
| Municipios | 11 | 11 |
| Productos | 2 | 2 |
| Destinos | 6 | 6 |
| Combinaciones producto-destino | 8 | 8 |
| Referencias históricas | 244 | 0 |
| Planes de destinos (filas) | 60 | 0 |
| Metas | 2 | 0 |

## 4. Configurar PICAN

Crear una carpeta **PICAN** en el directorio personal del usuario que ejecutará la aplicación: en Windows, pulsar `Win + R`, escribir `%USERPROFILE%` y crear la carpeta allí; en Linux, crear `~/PICAN`.

Copiar allí `configuracion.properties.example` y renombrarlo a **`configuracion.properties`** (sin `.example` ni `.txt`; mostrar extensiones de archivos en Windows). Abrirlo con un editor de texto y completar:

```properties
db.url=jdbc:postgresql://localhost:5432/pican_central
db.usuario=pican_app
db.contrasena=SU_CONTRASENA_DE_POSTGRESQL
```

Cambiar `pican_central` por el nombre de la base si se trata de una UEB; cambiar el puerto si no es 5432. Usar la contraseña del rol técnico `pican_app`, no la de `postgres` ni la de un usuario de PICAN. Si contiene una barra inversa (`\`), duplicarla en el archivo para que Java la lea literalmente. Guardar el archivo en privado: contiene credenciales.

Copiar también el archivo **`instalaciones.properties`** de la carpeta `perfiles` que corresponda:

- `central/`: solo central.
- `ueb/`: solo una UEB (por defecto `pican_ueb_01`; editar `perfil.1.base` si se usa otro nombre).
- `demostracion/`: central y dos UEB en una misma PC. Crear las tres bases previamente.

La lista debe contener únicamente las bases existentes. Si se omite este archivo y se usa uno de los tres nombres convencionales, PICAN ofrece automáticamente las tres conexiones de desarrollo, aunque no se hayan creado todas. Con un solo perfil omite el selector. Todas las conexiones comparten usuario, contraseña, servidor y puerto.

La carpeta personal de configuración es independiente de la carpeta portátil que contiene el ejecutable.

## 5. Primer inicio

1. Verificar que PostgreSQL esté iniciado. Abrir `PICAN.exe` (Windows) o `bin/PICAN` (Linux).
2. En una base nueva, completar el asistente: modalidad CENTRAL o UEB; en UEB, código único, municipio, actividad e infraestructura. Crear el administrador inicial (contraseña de al menos 8 caracteres y hasta 72 bytes UTF-8).
3. Iniciar sesión como administrador y crear los usuarios de trabajo: Especialistas de Producción y Estadística en central, Jefe de UEB en cada unidad.
4. Para el intercambio, exportar JSON desde la UEB y registrar su ficha en la central desde **Unidades productivas → Registrar ficha desde JSON** como Especialista de Producción. Luego importar y revisar como Especialista de Estadística. No hace falta comunicar las bases por red.

## 6. Datos y errores frecuentes

Esta instalación empieza con usuarios y registros nuevos; no copia los datos de prueba de la computadora original. La central incluye los históricos, planes conciliados de huevos y metas originales. Si se desean trasladar datos existentes, utilizar una exportación/restauración completa de PostgreSQL por separado, no estos scripts de carga inicial.

Si falla la conexión, comprobar el servicio PostgreSQL, puerto, nombre de base, contraseña de `pican_app` y ubicación/extensión del archivo de configuración. Si aparecen menos de 15 tablas, revisar que se ejecutó el SQL en la base correcta y con el rol propietario indicado.

El kit no incluye el ejecutable portátil ni el instalador de PostgreSQL. Llevarlos por separado. No contiene contraseñas reales.
