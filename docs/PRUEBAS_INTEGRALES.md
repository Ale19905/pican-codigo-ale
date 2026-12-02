# PICAN 0.10.0 — Pruebas integrales

Objetivo: comprobar los 14 casos de uso y la coherencia entre las tres instalaciones. No recrear bases existentes. Utilizar usuarios y fechas de prueba, no modificar datos que se quieran conservar. Las copias de seguridad propias de la aplicación quedan fuera del alcance; CU-14 se limita al historial de operaciones. No se modifica el esquema.

## 1. Pruebas automatizadas

En IntelliJ, recargar Maven y ejecutar `clean test-compile`. Abrir `src/test/java/com/pican/PruebasIntegrales.java` y ejecutar su `main` con JDK 21. Las suites no se ejecutan automáticamente con `mvn test`, pues son programas de prueba independientes, no JUnit. El conjunto utiliza las dependencias reales del pom y no necesita una base de datos. Si falla, conservar el mensaje y la traza.

## 2. Matriz de permisos (V: consulta; X: operación)

| Función | Jefe UEB | Estadística central | Producción central | Admin local/central |
|---|---|---|---|---|
| Partes y distribución propios | V/X | — | — | — |
| Exportar información / importar respuesta | X | — | — | — |
| Importar y revisar / exportar respuestas | — | V/X | — | — |
| UEB e infraestructura central | — | V | V/X | — |
| Planes y metas centrales | — | V | V/X | — |
| Informes | V (propios) | V | V | — |
| Usuarios | — | — | — | V/X |
| Configuración | — | — | — | V |
| Historial de operaciones | — | — | — | V |

## 3. Casos de uso: registro de resultados

Marcar aprobado solo después de comprobar el resultado en la aplicación. En caso de fallo, anotar instalación, rol, pasos, resultado observado y captura o traza.

| ID | Prueba | Resultado esperado | Estado |
|---|---|---|---|
| CU-01 | Iniciar sesión con cada rol en su instalación; intentar clave errónea y usuario inactivo; cambiar de instalación | Acceso correcto, error visible, menú adecuado y nueva autenticación | Pendiente |
| CU-02 | Crear parte, editar pendiente, intentar fecha repetida, negativo, vacío, fecha futura y huevos rotos superiores | No duplicado, errores específicos; fecha futura y rotos superiores permitidos; versión 1 antes de enviar | Pendiente |
| CU-03 | Crear y editar distribución; sin producto, sin destino, negativos y huevos fraccionarios | Alertas diferenciadas, conserva datos, bloquea valores inválidos; destino filtrado | Pendiente |
| CU-04 | Exportar registros de ambas UEB, repetir exportación sin respuesta | JSON válido, registros exportados bloqueados; reenvío permitido | Pendiente |
| CU-05 | Importar respuesta propia, repetir archivo, probar respuesta de otra UEB | Estado correcto; duplicados inocuos; respuesta ajena bloqueada | Pendiente |
| CU-06 | Importar ambos JSON, rechazar uno con motivo y aceptar otros; importar repetido y versión corregida | Sin duplicados; revisión individual; motivo obligatorio; versión nueva visible | Pendiente |
| CU-07 | Exportar respuestas por UEB, volver a generar | Cada archivo corresponde a su UEB; respuestas recuperables | Pendiente |
| CU-08 | Consultar fichas y registrar ficha de nueva UEB de prueba si hace falta | Identidad única, infraestructura no negativa, ficha fija | Pendiente |
| CU-09 | Consultar plan histórico y crear/editar plan de prueba | Total correcto, persistencia, Estadística solo lectura | Pendiente |
| CU-10 | Consultar metas 2030 y crear/editar meta de prueba | Valores positivos, incremento respecto a 2019, permisos correctos | Pendiente |
| CU-11 | Cinco informes, filtros, período sin datos, PDF/XLSX | Cálculos coherentes, solo aceptados en central (salvo control de estados), tabla y pastel en control; exportación abre | Pendiente |
| CU-12 | Crear, editar, desactivar, reactivar y restablecer contraseña de cuenta de prueba | Roles válidos por instalación, cuenta inactiva bloqueada, no se elimina el último administrador | Pendiente |
| CU-13 | Consultar configuración en las tres instalaciones | Identidad y catálogos correctos; infraestructura fija y sin credenciales | Pendiente |
| CU-14 | Filtrar historial por fecha, usuario y acción; detalle; invertir fechas; limpiar filtros | Solo lectura, eventos locales, error de fecha; no aparece opción de respaldo | Pendiente |

## 4. Escenario de extremo a extremo con resultados conocidos

Elegir una fecha sin parte previo en ambas UEB, que produzcan huevos; usar una sola fecha como filtro para evitar mezclar otros datos. Si no producen huevos ambas, adaptar el ejemplo a la actividad registrada. Las fichas de ambas deben estar registradas en central. El ejemplo presupone capacidades de 50 y 100 gallinas; si son distintas, recalcular el aprovechamiento con la capacidad real. Las distribuciones de ejemplo son hacia Turismo, si el catálogo lo admite.

| Dato | UEB 1 | UEB 2 |
|---|---:|---:|
| Gallinas vivas al cierre | 45 | 80 |
| Gallinas muertas | 1 | 2 |
| Huevos producidos | 40 | 70 |
| Huevos rotos | 2 | 3 |
| Pienso kg | 6 | 9 |
| Huevos distribuidos | 25 | 35 |

1. Crear registros y exportar por separado. En central, aceptar ambos registros de distribución y el parte de UEB 1; rechazar el parte de UEB 2 con motivo. Antes de aceptar la corrección, comprobar que eficiencia central muestra 40 huevos y cobertura 1 de 2; control muestra 1 aceptado y 1 rechazado (50 % cada uno). Distribución real de huevos a Turismo: 60, independiente de los estados de los partes diarios.
2. Exportar respuestas por UEB e importarlas localmente. Verificar que el parte rechazado puede corregirse y el aceptado no. Mantener los valores de ejemplo al corregir observaciones, guardar la versión 2. Exportar nuevamente, importar y aceptar. Reexportar respuestas e importarlas localmente. Verificar que una respuesta anterior no altera la versión 2 aceptada.
3. Consultar eficiencia central filtrando exclusivamente la fecha: 110 huevos; 5 rotos; 125 gallinas promedio; 3 muertas; 15 kg pienso; productividad 0,88 huevo/ave; conversión 15/11 = 1,363636 kg/decena; aprovechamiento 125/150 = 83,333333 % si las capacidades son 50 y 100. Control: 2 aceptados, 100 %; distribución: 60 huevos. Las cifras se pueden redondear para presentación. La comparación con plan global solo aplica al rango anual acumulado.
4. Consultar un día sin parte en ninguna UEB: control faltantes, eficiencia sin información. Si se registraron otras UEB, filtrar o ajustar el total esperado. Probar que otra UEB no visualiza registros locales ajenos y que el historial registra las operaciones en su base.
5. Cerrar completamente la aplicación, volver a abrirla y verificar que cuentas, partes, distribuciones, versiones, planes y auditoría se conservan.

## 5. Revisión visual y criterios de cierre

- Menú activo coincide con pantalla, incluyendo la primera opción debajo de Inicio.
- Formularios redimensionables, etiquetas completas, campos de consulta legibles y botones sin recorte; alertas modales mantienen valores ingresados.
- Control de partes: pastel con estados y porcentajes, tabla intacta, actualización al filtrar; otros informes conservan sus gráficos.
- PDF y XLSX abren correctamente y coinciden con las tablas de pantalla; exportación contiene filtros y notas.
- El administrador no dispone de opciones de creación/restauración de respaldos. Eventos previos de auditoría no se borran.
- Cerrar esta etapa cuando no queden fallos bloqueantes en los 14 casos de uso; no afirmar que se ha probado el instalador hasta ejecutar el empaquetado en Windows y Linux.
