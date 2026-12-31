# Guía de uso de Vendí

Guía práctica para empezar a operar Vendí. Describe solo pantallas, controles y flujos que existen en el código actual del repositorio (Kotlin/Jetpack Compose, Room local). Vendí funciona sin internet y guarda los datos en el teléfono.

> **Sobre las capturas:** las imágenes de apoyo se generaron con Robolectric (JVM) mediante las pruebas existentes. Quedan en `app/build/capturas/` y no se versionan en Git. Los nombres de cada captura se indican en su sección.

## 1. Estructura general de la app

### Barra superior
- **Vendí** (logo y título): toca para abrir **Info del negocio**.
- **Copia de seguridad** (icono de nube): abre la hoja **Copia de seguridad**.
- **Ajustes** (engranaje): abre la pantalla **Ajustes**.

### Rail lateral derecho (pestañas)
Siempre visible a la derecha, con cinco destinos:

| Pestaña | Uso |
|---|---|
| **Inicio** | Resumen del día, tasa, meta, conversión rápida, semana y mes. |
| **Ventas** | Lista de ventas, búsqueda, filtros, exportación, pedidos y cierre de caja. |
| **Cálculo** | Conversor, cobro mixto y precio sugerido. |
| **Alarmas** | Recordatorios con notificación. |
| **Tarjetas** | Tarjetas guardadas y sus QR. |

- **Atajo «+» lateral:** cuando estás en **Ventas**, el ítem de Ventas del rail se convierte en un botón circular con **+**. **Mantén pulsado medio segundo** (se dibuja un aro de progreso) para abrir **Nueva venta**. Con lector de pantalla se activa como **Crear venta**.
- Tocar cualquier otra pestaña cambia de sección. No hay gestos de deslizar entre pestañas en el código actual.

### Menú lateral (hamburguesa)
El botón **Abrir menú** (arriba a la izquierda) abre el menú lateral. Cabecera con estado de **Caja** (`Sin cierre`, `Cerrada hoy` o `Cierre pendiente`), **Tasa** y aviso **Sin conexión** si no hay red. Abajo, selector de tema **Claro / Oscuro**.

Opciones, por grupos:
- **Operación:** `Cierre de caja`, `Pedidos pendientes`, `Catálogo de productos`.
- **Análisis:** `Métricas`, `Informe del mes (imagen)`, `Historial de la tasa`, `Clientes y fiado`.
- **Herramientas:** `Herramientas`, `Ajustes`, `Info del negocio`.

Captura: `app/build/capturas/ancho-tableta-app-menu.png` (menú completo) y `app/build/capturas/ancho-320-app-menu.png` (pantalla estrecha, requiere desplazamiento).

## 2. Inicio

Capturas: `inicio-claro.png`, `inicio-oscuro.png`, `inicio-estrecho.png`, `inicio-alto.png`.

### Cabecera
- Saludo según la hora (**Buenos días / Buenas tardes / Buenas noches**) y nombre del negocio. Si no hay nombre guardado se muestra **Tu negocio**.
- **Lápiz** junto al nombre: abre el diálogo **Nombre del negocio** (`Nombre`, `Guardar`, `Cancelar`).
- Botón **Voz**: abre la hoja de voz de Vendí. Los comandos de voz detallados no se desarrollan en esta guía.

### Tarjeta «Cobrado hoy»
- Muestra **Cobrado hoy** en USD, el número de ventas cobradas, el total cobrado en su moneda y una línea de jornada (`Apertura`, `Media jornada`, `Cierre del día` o `Caja cerrada hoy`).
- **Meta del día:** si no hay meta, el botón **Poner la meta del día** abre el diálogo `Meta del día` (`Meta en USD`, `Guardar`, `Quitar` si ya existe, `Cancelar`). Con meta guardada se muestra `Meta: … · faltan … USD` o `Meta cumplida · … USD`, con barra de avance. El lápiz **Cambiar la meta del día** vuelve a abrir el diálogo.

### Acción principal
- Botón dorado ancho **Nueva venta**: abre directamente el formulario **Nueva venta**.

### Tasa y conversión rápida
Tarjeta **Tasa actual**:
- Muestra `1 USD = … CUP`. El botón **Editar** abre la hoja **Editar tasa USD → CUP**.
  - Campo `1 USD en CUP`, `Cancelar` y `Guardar`.
  - Si el cambio supera el umbral configurado de salto de tasa, aparece el aviso **Revisa la tasa** y el botón cambia a **Guardar igual**; hay que pulsar otra vez para guardar.
- Campo **USD** (valor inicial `10`) y texto **Convierte a**: muestra el equivalente en CUP con la tasa actual.
- **Chip de redondeo:** aparece cuando el monto no es un billete exacto; muestra `Entregar … USD · cambio …` y **Usar** aplica el monto redondeado al campo.
- **+ Otra moneda temporal:** abre la hoja **Otra moneda (temporal)** con `Nombre (ej: EUR, MLC)` y `Valor en CUP` (`Cancelar`, `Usar`). Al usarla se muestra una conversión temporal con campo de monto, botón **⇄ Invertir** y botón de X **Quitar moneda temporal**. Es una ayuda temporal, no una tasa permanente.

### Resúmenes de periodo
Tarjeta con dos filas: **Semana** y **Este mes**.
- Cada fila muestra el total aproximado en USD y el número de ventas con su detalle en moneda original.
- Tocar **Semana** abre **Registro semanal**: lista de 7 días con conteo, total y botón **Detalles** por día si hay ventas; al final, `Total 7 días` y equivalente.
- Tocar **Este mes** abre **Registro mensual**: días con ventas, total del mes.
- **Detalles** abre **Detalle · …** de un día, con botón **Compartir** que envía el texto del día por el selector de Android.
- Pie de pantalla: **Creado por J.A.P.M**.

## 3. Ventas

Capturas: `ventas-pantalla-completa.png`, `ancho-tableta-ventas.png`, `ticket-ventas-telefono.png`, `cabecera-dia-ventas-telefono.png`, `cabecera-dia-ventas-ancha.png`.

### Parte superior
- **+ Nueva venta**.
- **Pedidos pendientes**.
- **Buscar venta**: busca por cliente, producto o monto sin distinguir mayúsculas. Cuando hay texto aparece la X **Borrar búsqueda**.
- Filtros: **Todas**, **Cobradas**, **Por cobrar**.
- Si hay búsqueda o filtro activo se muestra `N ventas de M ventas`; si no hay resultados, **Quitar filtro** limpia búsqueda y filtro.
- Exportación: **Excel**, **CSV**, **PDF**. Exportan la lista visible filtrada. **Detalle actual del código:** si el filtro deja la lista vacía, exportan todas las ventas.
- Vistas: **Día a día** y **Todas**.
  - **Día a día:** agrupa por fecha. El grupo de hoy comienza expandido. Tocar la cabecera del día la expande o la contrae.
  - **Todas:** lista plana con el contador `Regulares: N · Mayoristas: M`.

### Tarjetas de venta
Cada venta muestra:
- Cliente, hora y folio (`#` + últimos 4 dígitos del id).
- Insignia **Cobrada** o **Por cobrar**.
- Distintivo **MAYORISTA** si corresponde.
- Monto pagado en USD, CUP y/o la otra moneda, con separador de miles.
- Producto o líneas (`cantidad × nombre`).
- Medio de pago: efectivo, transferencia o tarjeta; y vuelto si lo hubo.
- Acciones:
  - **Marcar pagado** (solo si está por cobrar): cambia la venta a cobrada.
  - **Editar**: abre **Editar venta** con el mismo formulario de Nueva venta.
  - **Borrar**: pide confirmación (`¿Borrar esta venta?`, `Borrar venta`, `Cancelar`). Después aparece **Venta borrada** con **Deshacer** durante unos segundos.

### Cierre de caja
Se abre desde **Menú lateral → Cierre de caja**.
- Título **Cierre de caja**, flechas **Día anterior** / **Día siguiente** y fecha seleccionada.
- Tarjeta **Total cobrado del día** en USD, número de ventas y tasa.
- **Efectivo** (por moneda) y **Transferencia y tarjetas** (por método). Las ventas fiadas no cuentan como cobro del día.
- Si el día es hoy: botón **Cerrar caja de hoy**, que pasa a **Caja cerrada hoy**. En días anteriores no aparece.
- Acciones fijas abajo: **Compartir** (texto del cierre) y **Detalles** (lista de ventas cobradas del día con resumen).
- Capturas: `cierre-claro.png`, `cierre-oscuro.png`.

### Pedidos pendientes
Se abre desde **Ventas → Pedidos pendientes** o **Menú lateral → Pedidos pendientes**.
- Controles: **Nuevo pedido**, **Compartir** (si hay pedidos), **Buscar pedido** (`Ej.: María, esmalte rojo`).
- Cada pedido muestra cliente, productos con cantidades, nota si existe, total y acciones: **Compartir pedido**, **Editar pedido**, **Borrar pedido** y **Cobrar**.
- **Cobrar** abre **Nueva venta** con los datos del pedido; al guardar la venta, el pedido se elimina.
- Los pedidos no cuentan como venta hasta que se cobran. Si tiene más de 4 productos, aparece **Ver los N productos / Ver menos**.

### Catálogo de productos
Se abre desde **Menú lateral → Catálogo de productos**. (El texto del selector de venta menciona «Ventas › Catálogo», pero en el código actual la entrada está en el menú lateral.)
- **+ Agregar producto**.
- **Buscar producto**.
- Botón de categorías (**Categorías: renombrar y ordenar**): permite renombrar, subir/bajar y arrastrar con pulsación larga para ordenar.
- Lista agrupada por categoría y subcategoría; tocar una categoría la despliega.
- Cada producto tiene **Editar** y **Borrar**. El formulario de producto pide: `Categoría`, `Subcategoría (opcional)`, `Nombre`, `Precio en USD`, `Precio en CUP`. Se exige nombre y al menos un precio; la moneda que falte se calcula con la tasa.

## 4. Nueva venta

Capturas: `nueva-venta-secciones.png`, `nueva-venta-productos.png`, `nueva-venta-compartir.png`, `ancho-tableta-nueva-venta.png`.

Se abre con **+ Nueva venta** en Ventas, el botón de Inicio o el **+** del rail. En edición el título es **Editar venta**.

La hoja tiene tres secciones opacas y el bloque **Compartir ticket**:
1. **Cobro**
2. **Productos**
3. **Cliente y condiciones**
4. **Compartir ticket**

Botones fijos abajo: **Cancelar** y **Guardar** (deshabilitado mientras faltan datos obligatorios). Arriba, X para cerrar.

### Borrador
- Al crear una venta nueva, Vendí guarda un borrador automático. Al volver a abrir aparece **Continuaste tu borrador** y el botón **Empezar de cero**.

### Sección «Cobro»
- Chips de moneda: **USD**, **CUP**, **Mixto**, **Otra**.
  - **USD** / **CUP:** pide una cantidad en esa moneda.
  - **Mixto:** pide `Cantidad en USD` y `Cantidad en CUP`; ambas son obligatorias. El texto indica que en mixto los precios del catálogo no se copian automáticamente.
  - **Otra:** pide `Moneda (EUR, MLC…)`, `Cantidad en …`, `Tasa: 1 … = ¿cuántos CUP?`, medio de pago y opcionalmente **+ USD**, **+ CUP** o **Solo**. Todos los datos son obligatorios.
- Cada monto tiene su campo y, cuando aplica, el **chip de redondeo**.
- Medio de pago: chips **Efectivo** y los nombres de las tarjetas guardadas en Tarjetas. Si no hay tarjetas guardadas aparece **Transferencia**.
- Si alguna tarjeta guardada tiene QR, aparece **Mostrar QR para cobrar**.
- Resumen de tasa, redondeo y total aproximado en USD.
- Errores visibles: `Completa todos los datos para guardar.` (Otra) y `Escribe las dos cantidades para guardar.` (Mixto).

### Sección «Productos»
- Botón **Catálogo de productos**: abre **Elegir productos**.
  - Buscador **Buscar producto**, categorías desplegables, botones − / + por producto y contador de cantidad.
  - Barra **Cesta** con totales en USD y CUP.
  - Botón **Usar en la venta** (habilitado si hay productos) y **Volver a la venta**.
  - La cesta se conserva al cerrar y reabrir el selector.
  - Si **Mayorista** está activo, cada producto en la cesta muestra campos `Total USD (N u.)` y `Total CUP (N u.)` para poner un total especial por línea.
  - En modo USD/CUP, al usar el catálogo los campos de monto del formulario quedan de solo lectura con los totales calculados.
- Campo **Producto (opcional)** para escribir a mano. Si hay texto, aparece un botón para **Expandir productos / Contraer productos**.
- En modo **Mayorista**, el campo Producto se vuelve de solo lectura y se llena desde el catálogo.

### Sección «Cliente y condiciones»
- Campo **Cliente (opcional)**. Debajo pueden aparecer chips con nombres de clientes que empiezan por lo escrito (hasta 6); tocar uno lo usa.
- **Fiado · queda debiendo**:
  - Apagado: la venta se guarda como cobrada.
  - Activado: la venta queda **Por cobrar** y no entra en la caja del día. Pide un nombre de cliente (no vacío ni «Cliente»).
  - Con fiado activo aparecen chips de moneda del pago parcial (**USD**, **CUP** y, si aplica, **Otra**) y el campo **Pago parcial (cuánto pagó en parte)**. La deuda es el total menos ese pago. El texto explica que si se deja vacío, la deuda es el total.
  - Si el cliente ya debe dinero, aparece un aviso con la deuda y, si tiene límite configurado, el límite. El aviso **informa, no bloquea** el guardado.
- **Mayorista**: activa precios por línea al elegir productos del catálogo (ver arriba).

### Compartir ticket
- **Compartir ticket como texto** (habilitado si hay producto o monto).
- **Compartir imagen del ticket**.
- **Imprimir ticket por Bluetooth** (habilitado si hay producto o monto). Usa impresoras Bluetooth vinculadas; en Android 12 o superior pide permiso `BLUETOOTH_CONNECT`. El resultado muestra `Impreso ✓` o el error.

### Guardado y avisos
- Al pulsar **Guardar** se valida lo obligatorio y aparecen avisos no bloqueantes cuando corresponden:
  - **Aviso de cobro repetido:** `Puede ser un cobro repetido` con **Seguir revisando** o **Es otro cliente**.
  - **Sugerencia de lo último usado:** `Como tus últimas ventas…` con **Usar** o **Ahora no**.
  - **Posible error** por monto o tasa anormal: `Guardar igual` o `Volver a revisar`.
- Si la venta viene de voz, aparece un recuadro con los campos que Vendí llenó, opción **Deshacer** y la indicación de revisar antes de guardar.

## 5. Cálculo

Capturas: `calculo-claro.png`, `calculo-oscuro.png`, `calculo-estrecho.png`.

Tres pestañas dentro de la pantalla:
- **Conversor**:
  - Cabecera `De USD a CUP` o `De CUP a USD` y botón **Invertir**.
  - Campo de cantidad; resultado debajo.
  - **Redondeo CUP:** chips `Exacto`, `5`, `10`, `50`. El redondeo se guarda y también se usa en la app.
- **Cobro mixto**:
  - Campos `Total a cobrar (USD)`, `Paga USD`, `Paga CUP`.
  - Calcula y muestra `Falta: …` o `Vuelto: …`, con equivalencia en USD y CUP.
- **Precio**:
  - En USD: `Costo USD`, `Gastos USD`, `Ganancia deseada (%)`. Calcula `Precio sugerido` en USD y CUP, y `Ganancia neta` en USD.
  - En CUP: `Costo CUP`, `Gastos CUP`; usa el mismo porcentaje de ganancia y muestra precio sugerido y ganancia neta en CUP y USD.

## 6. Alarmas

Capturas: `alarmas-claro.png`, `alarmas-oscuro.png`, `alarmas-estrecho.png`.

### Crear un recordatorio
Tarjeta **Nuevo recordatorio**:
- **Título** (obligatorio; ejemplo `Cobrar pedido a Ana`). Si está vacío se muestra `Escribe un título para el recordatorio.`.
- **Categoría:** chips `Cobrar`, `Entregar`, `Comprar`.
- **Cuándo:** chips rápidos `En 1 hora` y `Mañana 9:00`, o botón `Alarma: …` que abre selector de fecha y hora.
- Botón **+ Agregar recordatorio**. Si la fecha no es futura muestra `Elige una fecha y hora futuras.`. En Android 13 o superior pide permiso de notificaciones si falta.

### Lista y gestión
- Cada recordatorio muestra título, categoría y hora.
- Casilla para marcar como hecho (al marcarlo se cancela la alarma).
- Botón de papelera; confirma con `¿Borrar este recordatorio?`, `Borrar recordatorio`, `Cancelar`.
- Enlace **¿No suenan las alarmas?** abre una ayuda para móviles que restringen alarmas (notificaciones, inicio automático, batería sin restricciones) con **Abrir ajustes** y **Cerrar**.
- La alarma suena como notificación en el canal **Recordatorios Vendí**. En Modo demo no se programan alarmas reales.

## 7. Tarjetas

Capturas: `tarjetas-claro.png`, `tarjetas-oscuro.png`, `tarjetas-estrecho.png`.

- Botón **Agregar tarjeta**. Si no hay ninguna: `Aún no tienes tarjetas guardadas.`.
- Cada tarjeta muestra emisor/banco, moneda, número enmascarado, titular, calificativo si existe, **Ver QR** y estrella de favorita (**Marcar como favorita / Quitar de favoritas**). Las favoritas se muestran primero.
- **Alias:** no existe un campo llamado «alias» en el código actual de Tarjetas; el **Nombre del titular** es la etiqueta visible que se usa en las tarjetas, en el QR de cobro y en los chips de pago de Nueva venta.

### Abrir una tarjeta
Al tocar una tarjeta se abre a pantalla completa con brillo alto y protección de capturas:
- Imagen del QR si está cargada; si no, `Sin código QR`.
- **Copiar número** (copia solo los dígitos).
- **Compartir datos** (texto y QR como imagen si existe).
- **Editar** y **Cerrar**.

### Crear o editar tarjeta
Formulario **Nueva tarjeta** / **Editar tarjeta**:
- Vista previa en vivo y etiqueta del estilo.
- `Nombre del titular` (obligatorio), `Banco`, `Moneda`, `Número de tarjeta` (hasta 16 dígitos, con contador y formato `####-####-####-####`), `Teléfono a confirmar`.
- Botón `Elegir imagen del QR` (cambia a `QR cargado ✓ (cambiar)`).
- **Estilo visual:** chip `Automático` o muestras de estilos de la galería. El sistema clasifica banco/moneda/emisor a partir del número salvo que elijas un estilo manual.
- Botones `Cancelar` y `Guardar`. Para borrar una tarjeta existente: `Borrar tarjeta` y confirmación `Toca otra vez para borrar`.
- Los datos de las tarjetas se guardan cifrados en el teléfono y no entran en las copias de seguridad.

### QR para cobrar
- En **Nueva venta → Cobro** aparece **Mostrar QR para cobrar** si hay al menos una tarjeta con QR.
- Abre **QR para cobrar** con `Muestra la imagen sin salir de la venta.`; si hay varias tarjetas con QR, chips para elegir; botón **Cerrar**.

## 8. Otras pantallas y herramientas

### Herramientas (Menú lateral → Herramientas)
Hoja **Más herramientas** con pestañas:
- **Calc:** calculadora con `C`, `⌫`, operaciones `÷ × − +`, `=`, decimal y **Copiar**.
- **Peso:** conversión entre `g`, `kg`, `lb`, `oz`, botón **⇄ Invertir**.
- **Notas:** `+ Nueva nota`, `Buscar en notas`, lista de notas, **Compartir**; al editar: `Título`, `Nota`, `📌 Fijar arriba`, `Guardar`, `Compartir nota`, `Borrar nota`, `Cancelar cambios`.
- **Cont.:** conteo rápido de piezas/cajas con `-1`, `+1` y `Reiniciar`.

### Clientes y fiado (Menú lateral → Clientes y fiado)
Captura: `ancho-320-clientes.png`.
- Tarjeta **Te deben** en USD y número de clientes con deuda.
- **Buscar cliente**.
- Cada ficha muestra deuda, ventas por cobrar, límite si existe y acciones **Límite** y **Cobrar todo** (si debe).
- **Límite** abre `Límite de fiado` (`Límite en USD`, `Guardar`, `Quitar` si ya tiene, `Cancelar`).
- **Cobrar todo** pide confirmación y marca como cobradas todas las ventas pendientes del cliente.

### Métricas (Menú lateral → Métricas)
Captura: `ancho-320-metricas.png`.
- Rangos **Semana**, **Mes**, **Año**.
- Indicadores **Ventas**, **Total**, **Ticket** con comparación contra el periodo anterior.
- **Productos más vendidos** y **Horas de más venta**.

### Informe del mes (Menú lateral → Informe del mes (imagen))
Captura: `ancho-320-informe.png`.
- Genera una imagen del mes con cobrado, ventas cobradas/por cobrar, clientes distintos, ventas mayoristas, mejor día y lo más vendido.
- Botones **‹ Mes**, **Compartir**, **Mes ›**.

### Historial de la tasa (Menú lateral → Historial de la tasa)
Captura: `ancho-320-tasa.png`.
- Tarjeta **Tasa actual**, variación frente al cierre anterior y tendencia.
- Lista **Registros** con acciones **Copiar** y **Usar** por registro. **Usar** aplica esa tasa a la app.

### Info del negocio
- Se abre tocando **Vendí** en la barra superior o desde el menú.
- Datos que aparecen en los tickets: logo, **Nombre del negocio**, **Dirección**, **Teléfono**, y **Horarios** (apertura y cierre).
- Captura: `ancho-320-negocio.png`.

### Ajustes (engranaje o menú)
Captura: `ancho-320-ajustes.png`.
Grupos superiores: **Sonidos**, **Seguridad y privacidad**, **Registrar venta sin abrir la app**, **Avisos inteligentes**, **Voz** y el interruptor **Modo demostración**.
- En Modo demostración se muestra la cinta `Modo demo · datos de prueba` con **Salir**; los datos reales no se modifican y las acciones de copia/traspaso se bloquean.

### Copia de seguridad (icono de nube superior)
Hoja **Copia de seguridad** con:
- **Copia de seguridad:** guardar o restaurar todos los datos (ventas, catálogo, pedidos, clientes y ajustes). Permite contraseña opcional; **Restaurar** pide la contraseña si la copia la tiene y permite unir o reemplazar. También muestra las copias automáticas diarias guardadas dentro de la app.
- **Exportar ventas (Excel)**.
- **Compartir copia en la nube:** crea una copia JSON y la comparte con Drive, correo u otra app mediante el selector del sistema.
- **Traspaso rápido (sin conexión):** pasa ventas, catálogo y pedidos a otro teléfono.

## 9. Flujos recomendados para personal nuevo

1. **Al abrir el día:** revisa en Inicio la **Tasa actual** (edítala si cambió) y el estado de **Caja** en el menú lateral. Si la app está sin conexión, el aviso aparece en la cabecera del menú, pero la venta se puede anotar igual.
2. **Anotar una venta normal:** Inicio → **Nueva venta** → elige moneda (USD/CUP/Mixto/Otra) → escribe o elige del catálogo los productos → revisa el medio de pago → añade cliente si lo hay → **Guardar**.
3. **Anotar un fiado:** activa **Fiado · queda debiendo**, escribe el nombre del cliente, añade un **Pago parcial** si dejó dinero → **Guardar**. La venta queda **Por cobrar**.
4. **Cobrar una deuda:** Ventas → filtra **Por cobrar** → abre la venta y pulsa **Marcar pagado**, o usa Menú → **Clientes y fiado** → **Cobrar todo**.
5. **Pedido apartado:** Ventas → **Pedidos pendientes** → **Nuevo pedido**. Cuando el cliente lo pague, pulsa **Cobrar** y completa la venta.
6. **Cierre del día:** Menú → **Cierre de caja** → revisa **Efectivo** y **Transferencia y tarjetas** → **Cerrar caja de hoy** → **Compartir** o **Detalles** si necesitas el desglose.
7. **Copia de seguridad:** icono de nube → **Guardar** (con contraseña recomendada) o **Compartir copia en la nube**. Los datos viven en el teléfono; sin copia, se pierden si cambias o pierdes el dispositivo.

## 10. Detalles no confirmados en código

- **Alias de tarjeta:** no existe un campo «alias» en la pantalla de Tarjetas. El nombre visible es `Nombre del titular`.
- **Impresión Bluetooth:** el flujo y los permisos están en el código, pero la impresión en una impresora térmica real no se probó en dispositivo físico en esta auditoría.
- **Permiso de notificaciones exactas y ajustes de batería:** el código intenta alarma exacta y, si no puede, usa una alarma estándar. El comportamiento real depende del fabricante; la ayuda de Alarmas indica revisar notificaciones, inicio automático y batería.
- **Gestos:** no se confirmaron gestos de deslizamiento entre pantallas. Los gestos visibles en código son pulsación larga en el **+** del rail y arrastre con pulsación larga para ordenar categorías.
- **Barra de estado real:** las capturas son de Robolectric; no sustituyen la comprobación visual del encabezado con la barra de estado en un teléfono real.
- **Capturas en Git:** los PNG generados están en `app/build/capturas/` y no se versionan. Para regenerarlos en local se ejecutan las pruebas `CapturaNuevaVentaTest`, `CapturasInicioTest`, `CapturaVentasPantallaTest`, `CapturaTicketVentasTest`, `CapturasOtrasPantallasTest` y `CapturasAnchoTest`. La prueba `CapturaVentasPantallaTest.pantalla_ventas_completa_con_rail` elige la lista vertical (LazyColumn) para desplazarse hasta el día lejano; así no la confunde con las filas que tienen desplazamiento horizontal.
