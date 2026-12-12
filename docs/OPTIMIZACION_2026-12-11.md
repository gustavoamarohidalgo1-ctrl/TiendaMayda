# Tienda Mayda · Velocidad y presentación

**11 de diciembre de 2026 · FacturaStock 1.0.15 · Código de versión 17 · Room 29**

## Cambios para el uso diario

- **Al abrir la aplicación**, se comparan las definiciones SQL completas de las 102 reglas de integridad de la base. Cuando coinciden, se evitan 190 cambios de esquema por apertura. Si cambia el conjunto se ejecuta la instalación original en una transacción. Se conserva la escritura con `synchronous=FULL`. En una base de prueba se eliminó una regla y se modificó otra. Al reabrirla, se restauraron ambas.
- **En Vender**, al escribir un nombre la espera antes de buscar baja de 250 a 120 ms. Al llegar al límite de 200 candidatos activos distintos se evita consultar más variantes del nombre. Se mantienen el orden, los filtros, las tildes y el límite de resultados.
- **En el carrito**, se reutiliza el importe validado de cada línea que no está en edición. El editor de venta por peso calcula una vez la cantidad y el total para cada cambio. El cierre conserva sus verificaciones de inventario, precios y versión.
- **En Inventario**, volver a tres consultas recientes evita repetir el filtro mientras la lista no cambie. Una prueba con 5.000 fichas verificó cero consultas adicionales al índice al borrar caracteres de «café 2» y volver a «café», «caf» y «ca». Al cambiar los saldos o archivar un artículo se descartan los resultados anteriores.
- **En Reportes**, solo se vuelve a leer el detalle que falta si el reporte anterior del mismo negocio continúa en memoria. Todas las páginas de identificadores se vuelven a verificar, incluidas las ventas anuladas en páginas posteriores. Un abono actualiza los cobros sin reconstruir los totales de ventas. Si Android libera esa memoria, se vuelve a leer el detalle completo.
- **En la navegación**, tocar la sección ya abierta evita reconstruirla. El inicio difiere la creación de dependencias de borradores hasta que se necesitan y sigue recuperando las operaciones pendientes. El diagnóstico de inventario lee saldos y movimientos juntos y después libera la transacción antes de calcular el historial.

## Mediciones

Tiempos en milisegundos, en el orden **original → optimizada**. Un valor menor indica menos espera. La columna de variación corresponde a la serie final, con la compilación ya terminada.

| Operación | Serie 1 | Serie 2 con R8 activo | Serie final | Variación final |
|---|---:|---:|---:|---:|
| Reabrir la base en disco | 93,7 → 16,6 | 162,2 → 24,8 | 49,5 → 9,6 | -80,7 % |
| Consultar 1.000 ventas por primera vez | 146,9 → 163,4 | 256,6 → 219,6 | 127,4 → 126,0 | -1,1 % |
| Repetir la consulta de 1.000 ventas | 145,9 → 18,5 | 240,3 → 26,6 | 124,6 → 13,4 | -89,2 % |
| Cargar 2.000 artículos de un almacén | 49,5 → 48,8 | 140,1 → 100,2 | 40,5 → 43,5 | +7,4 % |
| Actualizar un saldo entre 6.000 y recibir la lista | 89,2 → 102,4 | 234,6 → 184,6 | 71,6 → 83,5 | +16,6 % |

La reapertura y la consulta repetida de ventas mejoraron en las tres series. La carga del equipo varió durante los ensayos. Las cifras de la consulta inicial y de inventario deben interpretarse con cautela. En la primera serie, la consulta inicial tardó un 11,2 % más y la actualización de existencias un 14,9 % más. No se extrapolan los porcentajes a la aplicación completa.

El ensayo compara APK de depuración en el mismo emulador ARM64, API 35, compilados con `cmd package compile -m speed` y datos sintéticos. En cada serie se intercalaron tres ejecuciones por versión. Cada tiempo es la mediana de los tres tiempos centrales por versión. Se descartaron los calentamientos de cada ejecución. No se midió el tiempo de tocar un botón hasta que la pantalla termina de dibujarse en la tablet física.

La prueba de apertura usa 31 reaperturas por tanda de una base de prueba en disco, desde crear el objeto Room hasta obtener la conexión. Para el reporte se compararon 11 consultas con repositorio nuevo y 11 con el mismo resultado aún en memoria. En cada lectura se comprobó la igualdad de los resultados. La primera consulta carga 3.000 líneas repartidas en 10 lotes. La repetición optimizada revisa las claves y evita volver a cargar esas 3.000 líneas. La prueba con 205 ventas confirma que una venta adicional solo requiere sus tres líneas de detalle y que una anulación en la tercera página elimina esa venta del reporte.

La prueba de inventario con 2.000 fichas y un almacén incluye 11 lecturas completas por tanda. La de 6.000 saldos usa el ensayo del proyecto, con 20 cambios de un saldo por tanda tras cinco calentamientos. Incluye la escritura, invalidación, lectura y entrega a los observadores.

### Comprobación adicional de inventario

La serie final registró un aumento de 3,0 ms al cargar la lista y de 11,9 ms al actualizar un saldo. Para separar estas operaciones de las pruebas de ventas y de apertura, se ejecutaron seis tandas más por versión dedicadas a inventario, alternando cuál versión se probaba primero. En todos los cambios se reutilizaron 1.999 de 2.000 fichas en ambas versiones.

| Operación | Original | Optimizada |
|---|---:|---:|
| Cargar 2.000 fichas con un almacén, mediana de seis tandas | 26,7 ms | 25,4 ms |
| Recibir un cambio de saldo, mediana de los seis percentiles 50 | 51,9 ms | 54,0 ms |
| Recibir un cambio de saldo, mediana de los 120 cambios por versión | 52,3 ms | 54,5 ms |
| Recibir un cambio de saldo, percentil 95 de los 120 cambios por versión | 111,5 ms | 111,7 ms |

[Resultados de las 30 ejecuciones, 15 por versión](test-evidence/2026-12-11-mediciones.csv). El archivo contiene los resultados por tanda, con los percentiles 50 y 95 de cada grupo de 20 cambios. Las últimas 12 ejecuciones midieron solo inventario. Las diferencias cambian entre series. La mejora comprobada en el buscador al retroceder proviene de evitar el filtrado repetido. No se demostró una reducción uniforme del tiempo de recarga ni del de escritura de saldos.

## Pantallas y lector

Se eliminó la repetición del nombre en el detalle de inventario y se reservó espacio para el almacén y el tipo de movimiento. Al disponer de 320 dp y letra al 160 %, el título de Inventario quedaba recortado en un espacio de 64 píxeles en el emulador. Ahora puede ocupar otra línea. La prueba de Compose comprueba el texto completo y un tamaño táctil mínimo de 48 × 48 dp en los cuatro botones.

Se compararon 18 archivos de códigos, lector y entrada física con la copia inicial, además de los bloques de lectura de Ventas e Inventario. Se conservaron las reglas de identificación, sugerencias, fusión, repetición y captura. Esto incluye las limitaciones de la fusión automática descritas en el [análisis anterior](ANALISIS_PROFUNDO_2026-12-11.md). Los esquemas de Room permanecen intactos.

## Comprobaciones

- Pasaron las 1.766 pruebas unitarias. En el emulador se ejecutaron 719 casos distintos de Android. Pasaron 592 de 598 de datos, 115 de 115 de interfaz y 6 de 6 recorridos de uso.
- Los recorridos cubrieron la búsqueda por nombre, el lector físico simulado con cero inicial, 32 lecturas sucesivas con una sola unidad en el carrito, la venta por peso y la anulación con devolución de existencias.
- Reproduje los mismos seis fallos en la versión inicial. Dos casos de borradores usan un proveedor ausente, dos de migración de vinculación registran una ruta incompleta y dos de restauración usan la identidad de Room 27 con una base 29. Se mantienen los controles y las pruebas originales. [Diagnóstico anterior](ANALISIS_PROFUNDO_2026-12-11.md#L185).
- La compilación local con R8 pasó las verificaciones de manifiesto y perfil. Profgen resolvió las 2.663 reglas exactas contra el código sin minimizar. El APK final incluye el perfil compilado y se verificaron firma y alineación para páginas de 16 KB.
- Para repetir las mediciones en copias de prueba se incluye el [parche de instrumentación](test-evidence/2026-12-11-mediciones.patch). Añade las pruebas de apertura, consulta y carga de inventario. La actualización incremental ya está en `InventoryIncrementalReadPerformanceTest`. Los tiempos se registran en Logcat bajo `MaydaSpeed` e `InventoryReadBenchmark`. El parche no se incluye en la aplicación.

## APK para la tablet

Se usó el [procedimiento del proyecto](../scripts/build-tablet-optimized-apk.sh) para generar el APK optimizado `app-local-release-debugsigned.apk` de `com.facturastock.app`. Conserva la versión 1.0.15, código 17. Está firmado con la clave local de depuración, coincide con la firma de `localDebug` en esta Mac, no permite depuración y carece del permiso de Internet. Tras la instalación limpia en el emulador, la pantalla «Tu negocio» se abrió correctamente.

La tablet de la tienda quedó intacta. No se verificó el certificado de su instalación ni la actualización con sus datos. Antes de actualizar, conviene comprobar que existe un respaldo reciente y que coincide el certificado siguiendo la [guía de la tienda](RUNBOOK.md). Si la firma difiere, conservar la instalación actual sin desinstalar ni borrar datos.

| Identificación | SHA-256 |
|---|---|
| Archivo APK | `a79dddd15efb965b3352143319ce1d15752bdc9c78ef62554d524c4886fe4837` |
| Certificado | `45517803615814af70b686d7a30cb2d01da4d693c3fe4b83a38a80e22bd94805` |
