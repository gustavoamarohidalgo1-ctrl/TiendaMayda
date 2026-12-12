# Tienda Mayda · Revisión de FacturaStock 1.0.15

**11 de diciembre de 2026 · Código de versión 17 · Base Room 29**

## Decisión recomendada

**Separar la búsqueda por código de la fusión de productos antes de ampliar funciones.** En una prueba, una lectura incompleta convirtió 2 kg de arroz integral y 3 unidades de arroz blanco en 5 kg de arroz integral. El sistema archivó la otra ficha. La operación se completó sin errores de base de datos. El fallo está en cómo se decide que dos artículos son el mismo.

Mantendría la arquitectura local. La app compiló, pasaron sus 1.760 pruebas unitarias y se verificaron las 28 rutas de migración hasta la versión 29. Estas garantías son valiosas, pero no cubren todas las decisiones comerciales que toma el lector.

La segunda prioridad es poder volver a operar después de perder la tablet. Hay mecanismos sólidos para conservar la base durante una actualización. Falta demostrar una restauración completa en otro dispositivo.

Esta revisión usó una copia temporal del proyecto y datos sintéticos. No se consultó ningún registro de la tienda. Los ejemplos demuestran comportamientos del software, sin establecer si ocurrieron con datos reales.

### Qué puede hacer el negocio desde hoy

- En **Ventas**, verificar el nombre y el precio incorporados al carrito, sobre todo con códigos cortos o artículos parecidos. Si hay dudas, buscar por nombre y comprobar la unidad antes de concluir.
- En **Inventario**, preferir la búsqueda por nombre cuando el lector entregue códigos incompletos. Salir del editor puede ser demasiado tarde para evitar una fusión. Para artículos envasados, revisar la unidad asignada al dar de alta después de haber registrado productos por peso.
- En **Deudores**, usar **Registrar abono** para pagos parciales o para indicar el medio. **Registrar pago** registra el saldo íntegro como «Otro». La aplicación registra la operación internamente y no realiza una transferencia bancaria.
- Conservar los respaldos existentes. Evitar desinstalar, borrar datos o cambiar de firma para resolver una actualización fallida. Probar la recuperación en un equipo de pruebas sin reemplazar la base activa.

## Qué producto se entrega

La carpeta corresponde a una app Android nativa en español que registra ventas al contado y a crédito, movimientos de inventario, cobros, anulaciones y reportes. Verifiqué en el APK de depuración el identificador `com.facturastock.app`, versión 1.0.15, código 17, mínimo API 26 y objetivo API 36. El APK examinado carece del permiso `INTERNET`. La variante `local` mantiene Room en el dispositivo como fuente de verdad.

| Área | Comportamiento observado en el código |
|---|---|
| Entrada y navegación | Tras la configuración se abre Vender. El menú principal ofrece Vender, Inventario y Reportes. Crédito, Deudores, Ajustes y exportaciones se abren desde acciones secundarias. [AppRoutes.kt, línea 285](../app/src/main/java/com/facturastock/app/navigation/AppRoutes.kt#L285) · [FacturaStockApp.kt, línea 172](../app/src/main/java/com/facturastock/app/navigation/FacturaStockApp.kt#L172) |
| Ventas y crédito | El cierre comprueba versión y huella del contenido. Al confirmar la venta se descuentan existencias, se registran movimientos y se crea la deuda cuando corresponde. Las anulaciones conservan el historial. [RoomSaleRepository.kt, línea 735](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleRepository.kt#L735) · [RoomSaleVoidRepository.kt, línea 293](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleVoidRepository.kt#L293) |
| Lectores y facturas | El lector físico entra como teclado HID. La cámara se dedica al OCR local. Las rutas antiguas Inicio y Facturas redirigen a Vender. Hay código de compras que no se expone como una pestaña en esta versión. [FacturaStockApp.kt, línea 642](../app/src/main/java/com/facturastock/app/navigation/FacturaStockApp.kt#L642) · [FacturaStockApp.kt, línea 817](../app/src/main/java/com/facturastock/app/navigation/FacturaStockApp.kt#L817) |
| Ingreso por OCR | El emparejamiento guarda ajustes de stock y un recibo por borrador. Repetir el mismo envío queda cubierto. Fotografiar el comprobante otra vez crea otra identidad. El circuito de publicación formal tiene sus propios controles de duplicados. [RoomInvoiceMatchingCommitRepository.kt, línea 80](../app/src/main/java/com/facturastock/app/data/repository/RoomInvoiceMatchingCommitRepository.kt#L80) · [RoomInvoiceMatchingCommitRepository.kt, línea 225](../app/src/main/java/com/facturastock/app/data/repository/RoomInvoiceMatchingCommitRepository.kt#L225) · [RoomPurchasePostingRepository.kt, línea 184](../app/src/main/java/com/facturastock/app/data/repository/RoomPurchasePostingRepository.kt#L184) |
| Datos y recuperación | El JSON es una exportación parcial. El transporte de respaldo está desactivado por diseño. Las operaciones que quedan pendientes en la cola interna no equivalen a copias externas. [WorkManagerPurchaseBackupScheduler.kt, línea 49](../app/src/main/java/com/facturastock/app/data/sync/WorkManagerPurchaseBackupScheduler.kt#L49) · [PrivacyModels.kt, línea 410](../app/src/main/java/com/facturastock/app/domain/model/PrivacyModels.kt#L410) |

## Hallazgos que priorizaría antes de otra entrega

### 1. Una consulta de inventario puede fusionar productos

**Prioridad alta · Reproducido en un emulador Android API 35 con la función de búsqueda de la app y una base Room de prueba**

Preparé dos productos activos en el mismo almacén, al mismo precio de venta y sin líneas de carrito. «Arroz integral» tenía código `7750001234616` y saldo 2. «Arroz blanco» tenía código `775000123461` y saldo 3. Ambos códigos pasan el control de dígito verificador de la aplicación y sus identificadores canónicos difieren. La lectura parcial fue `75000123461`.

La consulta archivó «Arroz blanco», borró su código y registró dos ajustes. Los saldos cambiaron de 2 y 3 a 5 y 0. Repetí el caso con la primera ficha en kilogramos y la segunda en unidades. El resultado fue **5 kg tras sumar 2 kg y 3 unidades**. No invoqué directamente la función de fusión. La llamó la búsqueda antes de devolver el resultado.

El algoritmo agrupa recortes de códigos válidos, prefiere una ficha según la actividad y, si los precios coinciden, basta una palabra significativa en común para permitir la unión automática. Se comprueban versiones, saldos, moneda, competidores y carritos abiertos. Esas defensas evitan varias carreras de escritura, pero la regla de identidad es insuficiente. La fusión también puede redirigir alias de proveedores. Esto contradice el [carácter de consulta descrito en la guía](RUNBOOK.md#L285).

**Cambio propuesto.** Hacer que buscar y escoger un producto sean operaciones de lectura. Reservar la fusión para una acción independiente, con revisión de ambas fichas, códigos, cantidades, costos y alias. Rechazar automáticamente la unión de unidades incompatibles y de identificadores válidos distintos. Conservar las comprobaciones transaccionales del repositorio.

**Criterio de aceptación.** Escanear, abrir y cancelar debe dejar idénticos los productos, alias, saldos y movimientos. Si ya hubo casos, revisar en una copia de trabajo los pares de ajustes con prefijo `product-merge:v1:` y el historial de ambas fichas. No invertirlos en bloque, pues pueden existir ventas posteriores.

La ruta que resuelve una selección manual también puede fusionar las fichas. Conviene revisar las dos entradas. Ver [InventoryViewModel.kt, línea 735](../app/src/main/java/com/facturastock/app/feature/inventory/InventoryViewModel.kt#L735), [CatalogScannerResolution.kt, línea 52](../app/src/main/java/com/facturastock/app/feature/common/CatalogScannerResolution.kt#L52), [CatalogScannerResolution.kt, línea 84](../app/src/main/java/com/facturastock/app/feature/common/CatalogScannerResolution.kt#L84), [BarcodeFamilies.kt, línea 44](../app/src/main/java/com/facturastock/app/domain/usecase/BarcodeFamilies.kt#L44), [ScannerDuplicateNames.kt, línea 15](../app/src/main/java/com/facturastock/app/domain/usecase/ScannerDuplicateNames.kt#L15), [RoomProductRepository.kt, línea 566](../app/src/main/java/com/facturastock/app/data/repository/RoomProductRepository.kt#L566) y [RoomScannerProductMerge.kt, línea 68](../app/src/main/java/com/facturastock/app/data/repository/RoomScannerProductMerge.kt#L68).

### 2. Una coincidencia exacta puede añadir otro producto al carrito

**Prioridad alta · Reproducido en el ViewModel con repositorios de prueba**

Registré «Producto» con el código personalizado `753176004930` y «Jabón neutro» con `7753176004930`. Las dos fichas estaban activas y tenían existencias. Al enviar el primer código exactamente como estaba guardado, el ViewModel pidió agregar «Jabón neutro» sin mostrar opciones ni adjuntar la evidencia de recuperación de código al guardado.

El código corto personalizado se considera una posible lectura truncada. La referencia preferida del grupo entra sin comprobar su relación con el nombre de la ficha exacta. El filtro de nombres solo se aplica a las alternativas. El producto se añade automáticamente al carrito. Para contabilizar la venta hace falta concluirla.

**Cambio propuesto.** Cuando haya identidades distintas y vendibles, priorizar el código exacto o pedir elección explícita con nombre, precio, unidad y código. Reservar la sustitución automática para equivalencias inequívocas. Comprobar que varios escaneos del mismo producto conserven la política actual de cantidad manual.

La sustitución general ya está contemplada por [SalesViewModelTest.kt, línea 3518](../app/src/test/java/com/facturastock/app/feature/sales/SalesViewModelTest.kt#L3518). La prueba adicional usa nombres no relacionados. Ver [SalesViewModel.kt, línea 1273](../app/src/main/java/com/facturastock/app/feature/sales/SalesViewModel.kt#L1273), [SalesViewModel.kt, línea 1326](../app/src/main/java/com/facturastock/app/feature/sales/SalesViewModel.kt#L1326) y [SalesBarcodeFamilies.kt, línea 40](../app/src/main/java/com/facturastock/app/feature/sales/SalesBarcodeFamilies.kt#L40).

### 3. El alta por lector puede asignar kilogramos a productos envasados

**Prioridad alta · Reproducido en el ViewModel de catálogo**

Con NIU (unidad) y KGM (kilogramo) activas, di de alta «Galletas envasadas» por lector e ingresé 12. El comando de registro llevó el identificador de KGM. La pantalla de alta por código no ofrece un selector de unidad.

La consulta ordena por código. El registro manual elige NIU o UND y el especial elige KGM o KG. La ruta por escáner utiliza la primera unidad activa. Además, Ventas reconoce como producto por peso únicamente al que carece de código de barras y tiene unidad de kilogramo. El editor normal mantiene inmutable la unidad.

**Cambio propuesto.** Compartir la política NIU/UND para el alta normal por lector, mostrar la unidad antes de guardar y pedir confirmación si no hay una opción segura. Revisar por separado los productos con código y unidad de peso. Algunos pueden ser legítimos. Corregir solo tras comprobar el artículo y las cantidades físicas.

Ver [UnitDao.kt, línea 29](../app/src/main/java/com/facturastock/app/data/local/dao/UnitDao.kt#L29), [CatalogsViewModel.kt, línea 959](../app/src/main/java/com/facturastock/app/feature/catalogs/CatalogsViewModel.kt#L959), [CatalogsViewModel.kt, línea 1224](../app/src/main/java/com/facturastock/app/feature/catalogs/CatalogsViewModel.kt#L1224), [CatalogsViewModel.kt, línea 1528](../app/src/main/java/com/facturastock/app/feature/catalogs/CatalogsViewModel.kt#L1528), [CatalogsRoute.kt, línea 905](../app/src/main/java/com/facturastock/app/feature/catalogs/CatalogsRoute.kt#L905), [SalesCatalogProjection.kt, línea 153](../app/src/main/java/com/facturastock/app/feature/sales/SalesCatalogProjection.kt#L153) y [RoomProductEditingRepository.kt, línea 139](../app/src/main/java/com/facturastock/app/data/repository/RoomProductEditingRepository.kt#L139).

### 4. La recuperación integral en otra tablet sigue sin demostrarse

**Prioridad alta · Contratos de código, guía operativa y pruebas de componentes**

| Mecanismo | Qué permite recuperar o consultar | Límite relevante |
|---|---|---|
| Base local | Ventas, productos, movimientos, deudas y abonos | La única instancia activa está en la tablet. Android Backup está deshabilitado. |
| Exportar libro contable | Catálogo, compras, saldos, movimientos y metadatos | El JSON v4 excluye ventas, deudas, abonos, preferencias, borradores y fotos. También omite el precio de venta vigente y su moneda en cada producto. No existe importación de ese JSON. |
| Archivo manual de la Mac | Copia del directorio privado con base, archivos WAL, preferencias e imágenes | El procedimiento alterna temporalmente la app instalada con una compilación depurable de igual firma. La guía indica cómo verificar SQLite y los conteos. Eso no comprueba que las fotos cifradas se abran en otro dispositivo. |
| Restauración interna | Validación previa de archivos y base separada | El coordinador devuelve `NOT_READY` incluso con un recibo válido. La protección evita sustituir una base activa sin coordinar a todos los escritores. |

La clave de firma de la Mac sirve para actualizar la aplicación. Las imágenes retenidas ya cifradas usan otra clave AES de [Android Keystore](https://developer.android.com/privacy-and-security/keystore), cuyo material no se exporta con los archivos de la aplicación. Si la clave original ya no está disponible, la nueva clave generada no puede descifrar las fotos anteriores. Este límite se refiere a las imágenes cifradas y no invalida por sí mismo la copia de las tablas de Room.

**Cambio propuesto.** Establecer una frecuencia de copia acorde con lo que el negocio tolera perder y ensayar una recuperación con datos ficticios en otra instalación. Cotejar conteos, ventas netas, saldos por ubicación, deuda pendiente, abonos, precios y apertura de imágenes. Para las fotos, definir una exportación cifrada portable desde el equipo que aún puede leerlas. Medir el tiempo hasta volver a vender y documentar el último punto recuperable.

En las pantallas heredadas de compras, sustituir el mensaje de [respaldo pendiente](../app/src/main/res/values/strings.xml#L416) por «Guardado en este dispositivo. Esta versión no hace copias automáticas».

Evidencia en [procedimiento de copia](RUNBOOK.md#L127), [límite de restauración](FULL_DEVICE_SNAPSHOT_FOUNDATION.md#L62), [RetainedImageCipher.kt, línea 389](../app/src/main/java/com/facturastock/app/data/files/RetainedImageCipher.kt#L389), [FullDeviceSnapshotRestoreReadiness.kt, línea 194](../app/src/main/java/com/facturastock/app/data/restore/FullDeviceSnapshotRestoreReadiness.kt#L194), [PrivacyUseCases.kt, línea 1147](../app/src/main/java/com/facturastock/app/domain/usecase/PrivacyUseCases.kt#L1147) y [PrivacyModels.kt, línea 485](../app/src/main/java/com/facturastock/app/domain/model/PrivacyModels.kt#L485).

### 5. El manual de cobros puede inducir a cerrar una deuda por error

**Prioridad alta · Comportamiento intencional, cubierto por pruebas**

El [manual](MANUAL_USUARIO.md#L435) indica que «Registrar pago» abre el editor de importe y medio. El botón en realidad registra el saldo completo como «Otro» con un toque. La interfaz muestra el saldo debajo y ofrece «Registrar abono» para elegir importe y medio. Con saldo de S/ 100 y un pago recibido de S/ 20, seguir el manual puede cerrar la deuda por S/ 100 y ocultar los S/ 80 que siguen pendientes.

**Cambio propuesto.** Mostrar «Cobrar saldo completo de S/ 100» en el propio botón y «Registrar abono» como acción separada. Actualizar la guía. Evaluar una corrección de abono con trazabilidad. Anular la venta completa también repone mercadería, por lo que resulta inadecuado para corregir solo un importe mal registrado.

Ver [DebtorsScreens.kt, línea 267](../app/src/main/java/com/facturastock/app/feature/debtors/DebtorsScreens.kt#L267), [DebtorsViewModel.kt, línea 439](../app/src/main/java/com/facturastock/app/feature/debtors/DebtorsViewModel.kt#L439), [DirectDebtPaymentViewModelTest.kt, línea 52](../app/src/test/java/com/facturastock/app/feature/debtors/DirectDebtPaymentViewModelTest.kt#L52) y [efectos de eliminar la deuda](../app/src/main/res/values/debt_delete_strings.xml#L5).

## Riesgos de consistencia y casos condicionados

La prioridad depende de las operaciones que use la tienda. Los tres primeros casos se ejecutaron con Room en el emulador. Las condiciones iniciales se prepararon de forma sintética.

| Caso | Resultado y alcance | Corrección y prueba de aceptación |
|---|---|---|
| **Venta en soles con saldo costeado en dólares** | Preparé el saldo en USD y el precio de venta en PEN. El cierre pasó y el saldo bajó de 5 a 3. La vista previa de anulación devolvió `InvalidHistory`. El reporte considera el costo incompatible. Solo afecta a saldos de moneda diferente. [RoomSaleRepository.kt, línea 784](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleRepository.kt#L784) · [RoomSaleVoidRepository.kt, línea 173](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleVoidRepository.kt#L173) | Antes de guardar la intención de cierre y otra vez en la transacción, exigir moneda compatible o conversión documentada. Probar que toda venta aceptada admita anulación sobre un historial íntegro. |
| **Una fracción genera salida sin importe** | Con 5 de stock, precio S/ 1,00, cantidad 0,004 y sin descuento, el repositorio confirmó una venta al contado por S/ 0,00 y dejó 4,996. La ruta de peso ya rechaza el mismo caso. [Sales.kt, línea 144](../app/src/main/java/com/facturastock/app/domain/model/Sales.kt#L144) · [RoomSaleRepository.kt, línea 626](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleRepository.kt#L626) · [WeightSaleCalculatorTest.kt, línea 35](../app/src/test/java/com/facturastock/app/domain/model/WeightSaleCalculatorTest.kt#L35) | Exigir que el bruto redondeado sea positivo antes de aceptar una línea ordinaria. Verificar ambos lados del límite, 0,004 y 0,005. Preservar la política diferenciada de descuento explícito del 100 %. |
| **Negocio con enlace antiguo a la nube** | Al sembrar una fila en `cloud_business_bindings`, dos intentos de cerrar devolvieron `OnlineRequired`. La intención persistió y editar devolvió `CheckoutPending`. El stock se mantuvo. Una instalación local nueva no crea ese vínculo. [RoomSaleRepository.kt, línea 507](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleRepository.kt#L507) · [UnavailableRemoteSaleSyncRepository.kt, línea 14](../app/src/local/java/com/facturastock/app/data/sync/UnavailableRemoteSaleSyncRepository.kt#L14) | Detectar el estado heredado al actualizar. Conciliar las operaciones pendientes antes de habilitar el negocio como exclusivamente local. Nunca borrar la intención sin comprobar qué se llegó a registrar. |
| **Existencias en fichas archivadas** | Eliminar un producto con stock o historial puede archivarlo. Una anulación posterior devuelve las unidades a la ficha histórica aunque ya esté archivada. El inventario visible la filtra y Ventas la excluye. Los saldos permanecen en la base. [InventoryViewModel.kt, línea 274](../app/src/main/java/com/facturastock/app/feature/inventory/InventoryViewModel.kt#L274) · [RoomSaleVoidRepositoryTest.kt, línea 450](../app/src/androidTest/java/com/facturastock/app/data/repository/RoomSaleVoidRepositoryTest.kt#L450) · [InventorySearchIndex.kt, línea 99](../app/src/main/java/com/facturastock/app/feature/inventory/InventorySearchIndex.kt#L99) · [SalesCatalogProjection.kt, línea 153](../app/src/main/java/com/facturastock/app/feature/sales/SalesCatalogProjection.kt#L153) | Mostrar «Archivados con saldo», permitir reactivación explícita y advertir al reponer. Probar venta de la última unidad, archivo y anulación en un solo recorrido. |
| **Costo cero al unir fichas** | La prueba de fusión mantiene el promedio de S/ 9 al sumar dos unidades con costo 0 a una que costó S/ 9. Si el cero era una gratuidad confirmada, las tres se valoran en S/ 27 frente a S/ 9 de costo acumulado. Un cero sin evidencia requiere un tratamiento propio. [ScannerCatalogQueryTest.kt, línea 204](../app/src/androidTest/java/com/facturastock/app/data/repository/ScannerCatalogQueryTest.kt#L204) · [RoomScannerProductMerge.kt, línea 144](../app/src/main/java/com/facturastock/app/data/repository/RoomScannerProductMerge.kt#L144) · [RoomProductEditingRepository.kt, línea 371](../app/src/main/java/com/facturastock/app/data/repository/RoomProductEditingRepository.kt#L371) | Diferenciar costo ausente y gratuito con evidencia de movimientos. Para el ejemplo gratuito, exigir promedio S/ 3. Si falta información, pedir conciliación. |
| **Reanudación antes de confirmar crédito** | Se reutiliza un carrito por negocio y moneda. Antes del cierre, entrar por Vender puede retomar las líneas como contado. Se requiere acción del usuario para concluir. Cuando ya hay un cierre pendiente, el nombre y los términos guardados prevalecen. [SaleDao.kt, línea 231](../app/src/main/java/com/facturastock/app/data/local/dao/SaleDao.kt#L231) · [SalesViewModelTest.kt, línea 526](../app/src/test/java/com/facturastock/app/feature/sales/SalesViewModelTest.kt#L526) · [SalesViewModel.kt, línea 2296](../app/src/main/java/com/facturastock/app/feature/sales/SalesViewModel.kt#L2296) | Al retomar líneas desde otra ruta, destacar la modalidad y pedir confirmación si cambió. Cubrir cierre del proceso antes y después de persistir la intención. |

## Arquitectura y mantenimiento

El proyecto usa dos módulos Gradle, `:app` y `:benchmark`. En `app/src/main` y `app/src/local` conté **560 archivos Kotlin y 123.555 líneas físicas**, incluidos comentarios y líneas en blanco. El código de la carpeta principal concentra 44.343 líneas en funcionalidades y pantallas, 42.981 en datos y 28.311 en dominio. El resto corresponde a navegación, configuración, inyección, componentes y utilidades.

### Qué conservar

- **Dinero y cantidades.** Los importes se representan en unidades menores y las cantidades y costos con decimales exactos. Los controles de dominio impiden dependencias Android y tipos binarios de coma flotante. [Money.kt, línea 1](../app/src/main/java/com/facturastock/app/domain/model/Money.kt#L1) · [Quantity.kt, línea 1](../app/src/main/java/com/facturastock/app/domain/model/Quantity.kt#L1) · [verificador](../app/build.gradle.kts#L667).
- **Persistencia.** Room 29 contiene 35 tablas, 85 índices explícitos y 63 claves foráneas en el esquema exportado. Hay migraciones consecutivas, protección contra recuperación destructiva, WAL y comprobación de `synchronous=FULL`. Los cierres y las anulaciones usan transacciones, comprobaciones de versión y movimientos compensatorios. [FacturaStockDatabase.kt, línea 1607](../app/src/main/java/com/facturastock/app/data/local/FacturaStockDatabase.kt#L1607) · [FailClosedSQLiteOpenHelperFactory.kt, línea 23](../app/src/main/java/com/facturastock/app/data/local/FailClosedSQLiteOpenHelperFactory.kt#L23) · [PersistenceInvariants.kt, línea 1047](../app/src/main/java/com/facturastock/app/data/local/PersistenceInvariants.kt#L1047).
- **Interfaz.** Compose con estado observable, operaciones fuera del hilo de interfaz y rutas por identificador. Hay pruebas de navegación y componentes específicos de tablet. El lector HID trabaja con el ciclo de vida de cada pantalla. [InventoryRoute.kt, línea 48](../app/src/main/java/com/facturastock/app/feature/inventory/InventoryRoute.kt#L48) · [FacturaStockApp.kt, línea 378](../app/src/main/java/com/facturastock/app/navigation/FacturaStockApp.kt#L378).
- **Entrega.** El flujo de [integración continua](../.github/workflows/ci.yml#L56) comprueba reglas arquitectónicas, cambios de esquema, cobertura y pruebas en emulador. Incluye pruebas de rendimiento y verificación del empaquetado. Su existencia no demuestra que la última ejecución remota esté en verde.

### Dónde simplificar

Encontré 23 archivos de producción de al menos 1.000 líneas. Destacan [SalesViewModel.kt, línea 72](../app/src/main/java/com/facturastock/app/feature/sales/SalesViewModel.kt#L72) con 2.845, [InvoiceLineReviewScreen.kt, línea 1](../app/src/main/java/com/facturastock/app/feature/linereview/InvoiceLineReviewScreen.kt#L1) con 1.920, [FacturaStockApp.kt, línea 1](../app/src/main/java/com/facturastock/app/navigation/FacturaStockApp.kt#L1) con 1.759 y [CatalogsViewModel.kt, línea 1](../app/src/main/java/com/facturastock/app/feature/catalogs/CatalogsViewModel.kt#L1) con 1.700. Siete ViewModels reciben directamente interfaces de repositorio. El [diseño documentado](ARCHITECTURE.md#L3) describe el paso por casos de uso.

La consecuencia más clara es que un auxiliar compartido de interfaz decide realizar una fusión persistente. Extraería primero la resolución de identidad del lector como función sin escrituras, con resultados «exacto», «equivalente», «ambiguo» y «desconocido». La confirmación de una unión tendría un caso de uso propio. Después aislaría el registro de productos y la sesión del carrito. Mantendría las pruebas de comportamiento durante cada extracción.

Los adaptadores remotos retirados, las tablas de compatibilidad y la cola pendiente añaden trabajo de mantenimiento. Medir su crecimiento y decidir qué historial se necesita conservar antes de retirar componentes. Las bases heredadas requieren migración explícita.

## Rendimiento y puntos de medición

Recreé el esquema 29 en SQLite 3.54.0 de escritorio e inserté dos tamaños de catálogo de un negocio, todos los productos con código. Ejecuté las consultas de [ProductDao.kt, línea 215](../app/src/main/java/com/facturastock/app/data/local/dao/ProductDao.kt#L215) y [ProductDao.kt, línea 317](../app/src/main/java/com/facturastock/app/data/local/dao/ProductDao.kt#L317) con el contador de instrucciones de la máquina virtual de SQLite. Es una comparación de trabajo SQL. No son milisegundos ni mediciones de la tablet.

| Consulta | 1.000 productos | 10.000 productos | Resultado |
|---|---:|---:|---|
| Código exacto | 31 | 31 | Una fila usando el índice de negocio y código |
| Candidatos con código o SKU | 22.023 | 220.023 | Todas las filas con identificador |
| Código como subsecuencia | 10.094 | 100.094 | Una coincidencia y ordenación temporal en este ensayo |

El camino exacto se beneficia del índice. La alternativa por lectura incompleta puede transferir al proceso todo el catálogo identificado. Medir la latencia p95 de lectura a carrito en el hardware de uso con códigos correctos, incompletos, duplicados y ausentes. Si hace falta, proyectar solo las columnas necesarias y mantener un índice de variantes invalidado al cambiar el catálogo. Seguir considerando posibles competidores archivados y sin existencias.

Otros dos puntos requieren medición o pruebas controladas.

- Los [15 límites de rendimiento](../scripts/macrobenchmark-budgets.json) actuales cubren inicio, cámara, procesamiento y desplazamiento. Añadir venta diaria con lector y cierre, alta de artículo y reporte mensual. El mantenimiento de fotos retenidas recorre las referencias y vuelve a autenticar archivos cifrados. Si se conserva esta función, separar la revisión inmediata del borrador de una revisión global periódica por lotes. [PrivacyUseCases.kt, línea 731](../app/src/main/java/com/facturastock/app/domain/usecase/PrivacyUseCases.kt#L731) · [PrivacyUseCases.kt, línea 819](../app/src/main/java/com/facturastock/app/domain/usecase/PrivacyUseCases.kt#L819).
- El reporte en pantalla pagina de 100 en 100, conserva los resultados del período y exige que el detalle coincida con las cabeceras. Una anulación entre consultas podría producir un error transitorio antes de la siguiente actualización. **Hipótesis pendiente de reproducción.** Probar una anulación intercalada y comparar con la lectura transaccional del PDF. [RoomSaleRepository.kt, línea 132](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleRepository.kt#L132) · [RoomSaleRepository.kt, línea 1074](../app/src/main/java/com/facturastock/app/data/repository/RoomSaleRepository.kt#L1074) · [RoomReportPdfRepository.kt, línea 35](../app/src/main/java/com/facturastock/app/data/repository/RoomReportPdfRepository.kt#L35).

## Privacidad y operación en la tienda

La variante local elimina el permiso de Internet. El manifiesto evita copias automáticas del sistema y la actividad protege la pantalla frente a capturas. Las exportaciones manuales requieren custodia porque pueden contener datos comerciales y de clientes. El cifrado implementado para fotos retenidas no debe interpretarse como cifrado integral de la base ni del archivo manual.

El modelo local atribuye las autorizaciones al propietario del negocio. Si la tablet se comparte entre varias personas, la identidad de quien autoriza una anulación no se distingue mediante cuentas de empleado. Valdría la pena exigir confirmación del responsable para anulaciones, fusiones y exportaciones si el negocio necesita separar funciones. Ver [LocalOwnerPurchaseOverrideAuthorizationRepository.kt, línea 10](../app/src/local/java/com/facturastock/app/data/repository/LocalOwnerPurchaseOverrideAuthorizationRepository.kt#L10), [MainActivity.kt, línea 114](../app/src/main/java/com/facturastock/app/MainActivity.kt#L114) y [manifiesto](../app/src/main/AndroidManifest.xml#L18).

Antes de una actualización, conservar por separado el certificado de referencia y una copia protegida de la clave de firma original. El [script de la tablet](../scripts/build-tablet-optimized-apk.sh#L42) compara dos APK de la misma compilación. Por sí solo no demuestra que la clave local sea la de la aplicación instalada. Comparar también con la huella de una entrega conocida y ensayar el procedimiento con un dispositivo de prueba.

## Qué se comprobó el 11 de diciembre

Trabajé en una copia temporal con OpenJDK 21, Gradle 8.13, SDK 36, Build Tools 36.0.0 y emulador ARM64 API 35 aislado. La copia descargada carece de carpeta `.git`. No se comprobó el historial de cambios ni la comparación de formato Kotlin contra el commit base. Los conteos excluyen repeticiones y las siete pruebas que agregué para investigar.

| Comprobación | Resultado |
|---|---|
| Compilación `localDebug` y APK de pruebas | Correcta. El APK de depuración universal pesó aproximadamente 65,1 MiB. No es una medida del tamaño optimizado. |
| Controles previos y `ciStaticAnalysis` | Pasaron los siete controles de compilación y las verificaciones de formato aplicables. Se omitió la comparación contra la revisión base de Git. |
| Pruebas unitarias originales | 1.760 de 1.760 en 179 conjuntos, sin omisiones. |
| Kover antes de las pruebas adicionales | 12.896 de 14.925 líneas del dominio, **86,41 %**. Ramas del dominio, **66,68 %**. El [umbral del 80 %](../app/build.gradle.kts#L597) se aplica solo a líneas del dominio. |
| Analizador de facturas | 7 de 7 ejemplos y 144 de 144 comprobaciones desde texto sintético. También pasaron las pruebas Android de ML Kit con imágenes sintéticas. No se estimó precisión con documentos reales. |
| Esquemas y migraciones | Creé los 29 esquemas exportados en SQLite. La exportación de KSP coincidió con la entregada. Pasaron las 28 rutas pobladas desde cada versión previa hacia la 29 en [FullPathMigrationTest.kt, línea 116](../app/src/androidTest/java/com/facturastock/app/data/local/FullPathMigrationTest.kt#L116). |
| Pruebas Android de datos | **591 de 597 originales pasaron.** Seis fallaron en tres clases. El paquete ejecutado incluyó además cinco casos de diagnóstico, por lo que el registro bruto muestra 602. |
| Pruebas Android adicionales del proyecto | 14 de 14, repartidas entre navegación (10), pago directo (3) y protección de pantalla (1). En total se ejecutaron **611 pruebas Android originales distintas**, con 605 superadas y seis fallidas. |
| Lint y manifiestos | Android Lint terminó con 0 errores y 78 advertencias, incluidas 29 por recursos sin usar y 34 sobre versiones de herramientas y dependencias. Pasó la verificación del manifiesto de la variante de distribución. |
| Scripts auxiliares | Pasaron las cuatro pruebas de contratos de entrega, preparación de artefactos, base de Spotless y resumen de rendimiento. |

No ejecuté toda la batería de interfaz, las variantes de rendimiento, las pruebas en API 26 y 36, ni el empaquetado optimizado y firmado para distribución. No evalué un lector USB o Bluetooth físico ni la restauración de una copia real.

### Por qué fallaron seis pruebas de datos

| Clase | Causa detectada | Ajuste ensayado exclusivamente en la copia temporal |
|---|---|---|
| [FullDeviceSnapshotSQLitePreflightTest.kt, línea 170](../app/src/androidTest/java/com/facturastock/app/data/restore/FullDeviceSnapshotSQLitePreflightTest.kt#L170) | Dos casos crean una base actual y asignan a su manifiesto la identidad de Room 27. La validación rechaza esa discrepancia antes de comprobar las claves foráneas. | Calcular la identidad esperada con la versión actual, tanto al armar el ejemplo como al comparar. Mantener la prueba histórica de la versión 24. |
| [RoomCloudBusinessBindingMigrationIntegrationTest.kt, línea 180](../app/src/androidTest/java/com/facturastock/app/data/repository/RoomCloudBusinessBindingMigrationIntegrationTest.kt#L180) | Dos casos abren la versión 19 con un constructor de pruebas que registra migraciones solo hasta la 25. Uno de los casos también exige la versión 24 tras la migración. El constructor de producción sí alcanza la 29. | Usar el constructor de producción con un nombre de base aislado, conservando los datos iniciales de la versión 19. Comparar con la constante del esquema vigente. |
| [InvoiceDraftRepositoryTest.kt, línea 398](../app/src/androidTest/java/com/facturastock/app/data/repository/InvoiceDraftRepositoryTest.kt#L398) | Dos pruebas de repetición de foto asignan el [proveedor 70](../app/src/androidTest/java/com/facturastock/app/data/repository/InvoiceDraftRepositoryTest.kt#L1198) sin haberlo creado. SQLite rechaza el borrador antes de ejecutar la acción que se quería verificar. | Inicializar el proveedor con el preparador existente, manteniendo activas las claves foráneas. |

**En la segunda ejecución pasaron las 597 pruebas de datos.** Comparé los nombres de las clases y los métodos para verificar que fueran los mismos 597 casos originales. Retiré las pruebas añadidas para el diagnóstico y comprobé que solo diferían los tres archivos de pruebas de la tabla. El código de la aplicación y los esquemas exportados permanecieron intactos.

La comprobación de identidad en [FullDeviceSnapshotSQLitePreflight.kt, línea 108](../app/src/main/java/com/facturastock/app/data/restore/FullDeviceSnapshotSQLitePreflight.kt#L108) y la [clave foránea del proveedor](../app/src/main/java/com/facturastock/app/data/local/entity/InvoiceDraftEntity.kt#L42) deben permanecer activas. La configuración de [pruebas de datos en integración continua](../.github/workflows/ci.yml#L228) incluye las tres clases.

### Cómo interpretar la evidencia adjunta

El [parche de diagnóstico](test-evidence/2026-12-11-casos-mayda.patch) contiene siete casos identificados con el prefijo `maydaReview`. Son pruebas de caracterización. **Que pasen confirma que se produjo el comportamiento señalado.** Antes de convertirlas en criterios de regresión, cambiar las expectativas para exigir la conducta deseada. Se comprobaron en una copia sin modificar código de producción.

| Caso | Comprobación |
|---|---|
| `CatalogScan` y `CatalogCrossUnit` | La búsqueda genera la unión de fichas, incluso con KGM y NIU. |
| `ExactProduct` | El ViewModel solicita otro producto al introducir el código corto exacto. |
| `UnitSelected` | El alta por lector solicita KGM al coexistir con NIU. |
| `ZeroAmount` | El repositorio publica por cero y descuenta la fracción. |
| `MixedCurrency` | El cierre acepta el saldo en otra moneda y la anulación lo rechaza. |
| `LegacyBinding` | Un vínculo de nube heredado deja el cierre pendiente y las líneas bloqueadas. |

El segundo archivo, [ajustes de las pruebas existentes](test-evidence/2026-12-11-pruebas-android.patch), actualiza la preparación y las expectativas de las tres clases descritas arriba. Ambos parches son independientes y se entregan sin aplicar. Para reproducirlos, trabajar en otra copia, verificar con `git apply --check` y aplicar solo el parche de interés. Para los dos casos del ViewModel se puede filtrar `:app:testLocalDebugUnitTest --tests '*maydaReview*'`. Ejecutar la instrumentación exclusivamente en un emulador de pruebas aislado. El [procedimiento del proyecto](RUNBOOK.md#L36) advierte del riesgo de desinstalación sobre la tablet comercial.

## Orden de trabajo sugerido

1. **Evitar cambios silenciosos en caja e inventario.** Separar consulta y fusión, proteger el código exacto y hacer explícita la unidad. Aceptar el cambio cuando escanear no modifique saldos y quede confirmado qué producto se va a vender.
2. **Prevenir errores operativos.** Aclarar el pago completo y el abono, revisar fichas archivadas con saldo y confirmar la modalidad de carritos retomados. Verificar que la guía y los botones describan la misma acción.
3. **Recuperar la confianza en las pruebas.** Revisar e integrar los ajustes de las tres clases y repetir el paquete completo en integración continua. Añadir pruebas de moneda, fracciones y valoración de artículos gratuitos desde la misma operación que inicia el usuario.
4. **Demostrar continuidad del negocio.** Completar un simulacro de recuperación en otra instalación. Documentar qué se recupera, qué requiere intervención y cuánto tarda la tienda en volver a vender.
5. **Medir y simplificar.** Con la integridad protegida, medir el lector y los reportes con un catálogo representativo. Extraer las decisiones comerciales de los ViewModels y revisar la carga de mantenimiento de componentes históricos.
