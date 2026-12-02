# PICAN 1.0.0 — Generación y ejecución de la distribución

## 1. Actualizar el proyecto existente

Cerrar PICAN. Guardar una copia del código y de `configuracion.properties` e `instalaciones.properties` (si existe). Sustituir `src` completo, `pom.xml`, `README.md` y `docs/`. Mantener los archivos de configuración reales de la raíz. No volver a ejecutar los scripts SQL sobre las bases existentes. No se modifican tablas ni datos.

## 2. Generar la aplicación portátil

Usar JDK 21 completo (con `jpackage`) y Maven, que también puede ejecutarse desde IntelliJ. En el panel Maven, recargar el proyecto y ejecutar el siguiente objetivo con JDK 21 seleccionado como JRE del ejecutor Maven:

```
clean package -Pdistribucion
```

Desde una terminal con Maven instalado, el equivalente es `mvn clean package -Pdistribucion`.

La primera compilación puede requerir conexión a Internet para descargar plugins y dependencias. El perfil copia las bibliotecas de ejecución a `target/app-input`, empaqueta el código y ejecuta `jpackage`. El resultado esperado está en `target/distribucion/PICAN/`. Conservar esta carpeta COMPLETA, no solo el ejecutable. El comando `clean` elimina `target`; copiar la distribución fuera del proyecto antes de volver a compilar.

- Windows 11: generar en Windows con JDK 21 para Windows. Abrir `PICAN.exe` dentro de la carpeta de distribución. No requiere WiX porque no se crea un instalador MSI.
- Linux: generar en Linux con JDK 21 para Linux. Abrir `bin/PICAN` dentro de la carpeta de distribución (`./bin/PICAN` desde esa carpeta). Si se traslada a otro equipo, conservar permisos de ejecución y usar una distribución/arquitectura compatible. JavaFX requiere las bibliotecas gráficas nativas habituales (por ejemplo GTK 3) del sistema.

No se puede generar la distribución de Windows ejecutando jpackage en Linux, ni al revés. El runtime incluido es específico del sistema y arquitectura de la compilación.

## 3. Conservar la conexión a las bases existentes

La versión portátil busca la configuración en la carpeta `PICAN` del directorio personal del usuario. Crear esa carpeta si no existe.

- Windows: abrir `%USERPROFILE%` en el Explorador y crear `PICAN` (por ejemplo, `C:\Users\usuario\PICAN`).
- Linux: crear `~/PICAN`.

Copiar a esa carpeta `configuracion.properties` del proyecto actual y `instalaciones.properties` si existe. No copiar credenciales a la carpeta de distribución ni incluirlas en un ZIP a entregar. No confundir la carpeta de configuración del directorio personal con la carpeta que contiene el ejecutable.

El entorno de desarrollo (`javafx:run`) sigue leyendo los archivos de la raíz del proyecto. La distribución portátil usa su propia copia de estos dos archivos; si se cambian conexiones en un entorno, el otro no se actualiza automáticamente. Ambos pueden apuntar a las mismas bases PostgreSQL, aunque se recomienda cerrar una ejecución antes de abrir otra durante las pruebas. Las variables `PICAN_DB_*` continúan teniendo prioridad sobre la configuración JDBC.

En un equipo nuevo, PostgreSQL debe instalarse y configurarse una sola vez. Preparar las bases según el README y usar `configuracion.properties.example` como plantilla privada. No se incluye el servidor PostgreSQL ni sus datos en la aplicación portátil. No se incluye una contraseña real.

## 4. Ejecutar y verificar

1. Comprobar que PostgreSQL está iniciado y abrir el ejecutable correspondiente, sin IntelliJ.
2. Seleccionar cada instalación y comprobar que los usuarios y los datos anteriores siguen disponibles.
3. Probar el circuito UEB–Central mediante JSON, las consultas de informes, la exportación PDF y XLSX, y el historial de operaciones.
4. Cerrar y volver a abrir para comprobar la persistencia. Verificar que la aplicación no requiere Maven o un JDK instalado para ejecutarse.
5. Si se va a distribuir a otro equipo, probar en una máquina equivalente y entregar toda la carpeta portátil y las instrucciones de configuración, sin credenciales.

El perfil genera una imagen de aplicación, no un instalador ni una copia de la base de datos. El empaquetado completo y la ejecución real deben verificarse en cada sistema operativo de destino.

## Diagnóstico

- Si `jpackage` no existe, revisar que Maven utilice el JDK 21 completo, no otro runtime. En IntelliJ: Settings > Build Tools > Maven > Runner > JRE.
- Si existe ya la carpeta de salida, repetir con `clean package -Pdistribucion` después de conservar cualquier distribución que se quiera mantener.
- Si falla una descarga Maven, desactivar el modo offline y reintentar con conexión. No sustituir las dependencias por archivos manuales.
- Si PICAN no encuentra sus conexiones, comprobar la ubicación de los archivos del apartado 3 y que PostgreSQL está activo.
- Para descartar un problema de empaquetado, comprobar primero `clean javafx:run` en el proyecto.
