# Tienda Mayda · Segundo ajuste de rendimiento

**11 de diciembre de 2026 · FacturaStock local 1.0.15 · Código de versión 17 · Room 29**

La mayor mejora medida se dio al refrescar el inventario de 2.000 artículos en tres almacenes. La espera típica entre cambiar un saldo y recibir la lista bajó un **34 %**. En un solo almacén, la diferencia fue de medio milisegundo y varió entre las tandas. La primera carga de la lista tardó algo más en los dos escenarios.

## Qué cambia al usar la tienda

- **Inventario** suspende las lecturas de la pestaña al salir. Volver reactiva la sección elegida y recupera la búsqueda. Si la revisión automática quedó pendiente o se interrumpió, se reprograma con la lista de existencias visible. Se conservan las revisiones manuales. Las lecturas de detalle y el registro de productos mantienen su funcionamiento.
- **Existencias** lee los datos del producto, los almacenes y los saldos en una misma transacción. El nombre, la unidad y los datos del almacén ya no se repiten por cada saldo. Se conserva el orden, la precisión de los precios y el tratamiento de artículos sin stock y archivados. La revisión del historial aprovecha el orden por producto para agrupar un producto a la vez. Todavía se carga el historial completo.
- **Vender** reutiliza filas del carrito cuando coinciden los datos de la venta, las líneas y la disponibilidad, siempre que no haya ediciones pendientes. El cobro local confirmado evita abrir otra transacción para borrar de nuevo la intención de cobro. Se conservan las rutas de error y recuperación.
- **Deudores** consulta pendientes y pagadas por separado dentro de la misma sentencia. El filtro de nombres y el saldo se calculan fuera del hilo de la pantalla. Una consulta nueva cancela el filtro anterior. Se mantiene la búsqueda sobre el conjunto completo y el orden por estado, fecha e identificador.
- **Reportes** calcula el total de abonos por moneda una vez por reporte. Los abonos siguen separados de los ingresos por ventas.

## Medición reproducible

Se comparó la entrega anterior con esta revisión usando datos sintéticos en un mismo emulador ARM64 de Android API 35. Los dos APK de depuración se compilaron en el emulador con `cmd package compile -m speed`. La [prueba de inventario](../app/src/androidTest/java/com/facturastock/app/data/repository/InventoryIncrementalReadPerformanceTest.kt) usó el mismo APK de instrumentación en ambas versiones. Se alternó el orden, con seis tandas por versión. Cada tanda incluyó cinco calentamientos y veinte cambios de un saldo por escenario. El cronómetro termina al recibir el listado actualizado en el repositorio. El tiempo de dibujo y el rendimiento de la tablet física quedan fuera de esta medición.

| Operación con 2.000 productos | Anterior | Nueva | Variación |
|---|---:|---:|---:|
| Primera lectura con 1 almacén, mediana de 6 tandas | 78,2 ms | 84,8 ms | +8,4 % |
| Primera lectura con 3 almacenes, mediana de 6 tandas | 117,5 ms | 122,4 ms | +4,1 % |
| Cambio con 1 almacén, mediana de 120 muestras | 20,3 ms | 19,8 ms | −2,7 % |
| Cambio con 1 almacén, percentil 95 | 27,2 ms | 28,3 ms | +4,0 % |
| Cambio con 3 almacenes, mediana de 120 muestras | 50,6 ms | 33,4 ms | −34,0 % |
| Cambio con 3 almacenes, percentil 95 | 75,4 ms | 48,8 ms | −35,3 % |

Se reutilizaron las 1.999 fichas sin cambios en las dos versiones. Cada tanda con tres almacenes tuvo una mediana de actualización menor que su pareja anterior. El percentil 95 corresponde al dato 114 de las 120 muestras ordenadas. [Tiempos por tanda y por cambio](test-evidence/2026-12-11-inventario-2.csv).

## Alcance del lector

La selección automática conserva las reglas de la entrega anterior. Se compararon byte por byte los 18 archivos de códigos, captura y lector, además de los bloques de resolución de Ventas e Inventario. No se añadieron preguntas ni cambios de prioridad. Se mantienen las sugerencias que ya existían para ciertos códigos dudosos y el riesgo conocido de que una lectura incompleta fusione fichas distintas en Inventario. [Ejemplo reproducido y precauciones](ANALISIS_PROFUNDO_2026-12-11.md#1-una-consulta-de-inventario-puede-fusionar-productos).

## Trabajo evitado al cobrar

Se repitieron dos recorridos en cada APK con las sentencias SQLite registradas en el emulador. Se contaron las lecturas de la lista posteriores al último descuento de stock y los borrados directos de la intención de cobro. El disparador de la base se conservó en ambas versiones.

| Recorrido de prueba | Listados completos antes | Listados completos ahora | Borrados directos antes y ahora |
|---|---:|---:|---:|
| Cobrar directamente y tocar varias veces | 1 | 1 | 2 → 1 |
| Registrar dos artículos en Inventario, volver a Vender y cobrar | 2 | 1 | 2 → 1 |

Un listado de la versión anterior usaba una consulta con todos los datos combinados. Cada listado nuevo usa tres consultas más pequeñas dentro de una sola transacción. El recuento muestra reconstrucciones del listado y cubre una ejecución por recorrido y versión. No mide el tiempo total de cobro. Los recorridos se pueden repetir con `directCheckoutIgnoresRapidRepeatedTapsAndDeductsStockOnlyOnce` y `twoRegistrationsReturnToReaderAndRepeatedScanKeepsQuantityUntilManuallyChangedAndSold` de [ScannerSaleJourneyTest](../app/src/androidTest/java/com/facturastock/app/navigation/ScannerSaleJourneyTest.kt).

## Comprobaciones

- Pasaron las 1.773 pruebas unitarias y los 32 recorridos de Android. Estos últimos incluyen 20 del lector y ventas, 9 de inventario, 2 de venta por peso y uno de abono con verificación del reporte y el PDF.
- En la ráfaga de 32 lecturas se mantuvieron una sola unidad y la confirmación visible. En otra prueba se omitieron dos dígitos de un mismo código y se recuperó automáticamente la ficha esperada en las 300 repeticiones con 2.000 artículos y en las 300 con 5.000.
- De las 122 pruebas de interfaz pasaron 121 en la pantalla de 411 dp. La que exige visualizar 960 dp falló con ese ancho en ambos APK. Las diez pruebas del grupo de accesibilidad, incluida la de 960 dp, pasaron a 1.920 × 1.200 píxeles y 160 ppp.
- Profgen resolvió las 2.720 reglas exactas contra el código sin minimizar. Pasaron los controles de manifiesto, configuración R8 y esquema de Room. Se conservaron los archivos de esquema y la versión 29.
- Se reprodujeron seis fallos en la versión anterior y la optimizada. Se corrigieron los datos y la configuración de esas pruebas. Ahora incluyen al proveedor de la factura, usan la cadena real de migraciones desde la versión 19 y contrastan el respaldo actual con la identidad exportada de Room 29. Se mantuvieron las comprobaciones de integridad y el rechazo de claves externas inválidas. Pasaron los 34 casos de esos tres grupos. Esto verifica la validación previa del respaldo, sin certificar una restauración completa en otra tablet.

En el pase final pasaron las 602 pruebas de datos. Al incluir la interfaz, los recorridos y el ensayo de recuperación, pasaron **757 casos distintos de Android** en las configuraciones indicadas. Los APK de depuración usados para validar los ajustes de pruebas conservaron los mismos archivos DEX y manifiesto.

## Archivo para la tienda

El APK optimizado de esta revisión `FacturaStock-1.0.15-optimizada-2.apk` se generó con el [procedimiento del proyecto](../scripts/build-tablet-optimized-apk.sh). Se guardó por separado para conservar el APK anterior `app-local-release-debugsigned.apk`. Ambos son del paquete `com.facturastock.app`, versión 1.0.15, código 17, y comparten el certificado local de depuración. El nuevo APK usa R8, incluye el perfil compilado, lleva firmas v2 y v3, está alineado para páginas de 16 KB, impide la depuración y carece del permiso de Internet.

| Identificación | SHA-256 |
|---|---|
| Archivo de esta revisión | `f444836cf765b21d80fff45a33477cd5d7d838018d11d7e24f6cd13091813cfe` |
| Certificado de ambos APK | `45517803615814af70b686d7a30cb2d01da4d693c3fe4b83a38a80e22bd94805` |

### Actualización de prueba

En el emulador aislado se instaló el APK anterior, se configuró el negocio ficticio MaydaDemo y se actualizó mediante `install -r` al archivo nuevo. La aplicación abrió Vender con «Lector listo» y el control de reinicio habilitado. En Ajustes se conservó el nombre del negocio. La prueba se hizo con los dos APK firmados de la tienda y datos sintéticos.

La tablet física y los registros reales quedaron intactos. Antes de actualizar la tablet, conviene comprobar el respaldo y comparar la firma de la instalación siguiendo la [guía del proyecto](RUNBOOK.md). Si Android rechaza la actualización, conservar la aplicación instalada y sus datos.
