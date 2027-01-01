package com.minegociobelleza

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/**
 * Guía de uso de Vendí dentro de la app.
 * Texto nativo (sin imágenes ni dependencias nuevas): cada sección empieza con
 * «Dónde tocar» y los nombres de botones van resaltados en el texto.
 */

private sealed interface Bloque {
    data class Texto(val texto: String) : Bloque
    data class Subtitulo(val texto: String) : Bloque
    data class Lista(val items: List<String>, val titulo: String? = null, val numerada: Boolean = false) : Bloque
    data class Ruta(val texto: String) : Bloque
    data class Nota(val texto: String) : Bloque
}

private data class SeccionGuia(val titulo: String, val icono: ImageVector, val bloques: List<Bloque>)

private fun lista(vararg items: String) = Bloque.Lista(items.toList())
private fun pasos(vararg items: String) = Bloque.Lista(items.toList(), numerada = true)

private val SECCIONES = listOf(
    SeccionGuia(
        "Primeros pasos", Icons.Default.PlayArrow, listOf(
            Bloque.Texto("Vendí funciona sin internet y guarda todo en este teléfono. Esta guía te dice exactamente dónde tocar en cada tarea."),
            Bloque.Subtitulo("Cómo moverte por la app"),
            lista(
                "**☰ Menú** (arriba a la izquierda): abre el menú lateral con todas las secciones.",
                "**Barra superior:** la **lupa** (Buscar) busca en ventas, clientes, productos, pedidos y notas. Toca **Vendí** para Info del negocio, el icono de **nube** para Copia de seguridad y el **engranaje** para Ajustes.",
                "**Rail derecho:** pestañas **Inicio**, **Ventas**, **Cálculo**, **Alarmas** y **Tarjetas**.",
                "**Atajo «+»:** cuando estás en Ventas, la pestaña Ventas del rail se vuelve un **+**. Mantenla pulsada medio segundo para abrir Nueva venta."
            ),
            Bloque.Subtitulo("Tareas frecuentes"),
            pasos(
                "**Abrir el día:** mira en Inicio la **Tasa actual** y toca el **lápiz** si cambió. Revisa la **Caja** en la cabecera del menú lateral.",
                "**Anotar una venta:** Inicio → **Nueva venta** → elige moneda (USD, CUP, Mixto u Otra) → escribe o elige los productos → revisa el medio de pago → **Guardar**.",
                "**Anotar un fiado:** en Nueva venta activa **Fiado · queda debiendo**, escribe el cliente y, si dejó dinero, el **Pago parcial** → elige el **Recordatorio de cobro** (**Mañana 9:00**, **En 3 días**, **Otra fecha…** o **Sin recordatorio**) → **Guardar**. La venta queda **Por cobrar** y el aviso aparece en **Alarmas**.",
                "**Cobrar una deuda:** Ventas → filtro **Por cobrar** → **Cobrar venta**. O Menú → **Clientes y fiado** → **Cobrar todo**.",
                "**Pedido apartado:** Ventas → **Pedidos pendientes** → **Nuevo pedido**. Puedes elegir un **Recordatorio de cobro** para avisarte. Cuando el cliente pague, pulsa **Cobrar**.",
                "**Cierre del día:** Menú → **Cierre de caja** → revisa **Efectivo** y **Transferencia y tarjetas** → **Cerrar caja de hoy**.",
                "**Copia de seguridad:** toca la **nube** en la barra superior → guarda una copia. Sin copia, los datos se pierden si cambias o pierdes el teléfono."
            )
        )
    ),
    SeccionGuia(
        "Conoce la pantalla", Icons.Default.Menu, listOf(
            Bloque.Ruta("Dónde tocar: la **barra superior**, el **rail derecho** y el botón **☰ Menú** (arriba a la izquierda)."),
            Bloque.Subtitulo("Barra superior"),
            lista(
                "**Vendí** (logo y título): abre **Info del negocio**.",
                "**Lupa** (Buscar): abre la búsqueda global en ventas, clientes, productos, pedidos y notas. Al tocar un resultado abre esa pantalla ya filtrada.",
                "**Nube**: abre **Copia de seguridad**.",
                "**Engranaje**: abre **Ajustes**."
            ),
            Bloque.Subtitulo("Rail lateral derecho"),
            lista(
                "**Inicio:** resumen del día, tasa, meta, conversión rápida, semana y mes.",
                "**Ventas:** lista de ventas, búsqueda, filtros, exportación, pedidos y cierre de caja.",
                "**Cálculo:** conversor, cobro mixto y precio sugerido.",
                "**Alarmas:** recordatorios con notificación.",
                "**Tarjetas:** tarjetas guardadas y sus QR."
            ),
            Bloque.Subtitulo("Menú lateral (☰)"),
            lista(
                "Cabecera con **Caja** (Sin cierre, Cerrada hoy o Cierre pendiente), **Tasa** y aviso **Sin conexión** si no hay red.",
                "**Operación:** Cierre de caja, Pedidos pendientes, Catálogo de productos.",
                "**Análisis:** Métricas, Informe del mes (imagen), Historial de la tasa, Clientes y fiado.",
                "**Herramientas:** Herramientas, Ajustes, Info del negocio.",
                "**Ayuda:** Guía de uso (esta pantalla).",
                "Abajo: selector de tema **Claro / Oscuro**."
            )
        )
    ),
    SeccionGuia(
        "Inicio", Icons.Default.Home, listOf(
            Bloque.Ruta("Dónde tocar: pestaña **Inicio** en el rail derecho."),
            Bloque.Subtitulo("Cabecera"),
            lista(
                "Saludo según la hora y nombre del negocio. Si no hay nombre guardado se muestra **Tu negocio**.",
                "Toca el **lápiz** junto al nombre para abrirlo: campo **Nombre**, **Guardar** y **Cancelar**."
            ),
            Bloque.Subtitulo("Tarjeta «Cobrado hoy»"),
            lista(
                "Muestra lo cobrado hoy en USD, el número de ventas cobradas y la jornada (Apertura, Media jornada, Cierre del día o Caja cerrada hoy).",
                "Sin meta guardada: botón **Poner la meta del día** → campo **Meta en USD** → **Guardar**.",
                "Con meta: barra de avance y el **lápiz** abre **Cambiar la meta del día** (permite **Quitar**)."
            ),
            Bloque.Subtitulo("Acción principal"),
            Bloque.Texto("Botón dorado **Nueva venta**: abre directamente el formulario de venta."),
            Bloque.Subtitulo("Tasa actual y conversión"),
            lista(
                "Línea **1 USD = … CUP**. Toca el **lápiz** (Editar) → campo **1 USD en CUP** → **Guardar**.",
                "Si el cambio supera el umbral configurado aparece **Revisa la tasa** y el botón cambia a **Guardar igual**: pulsa otra vez para confirmar.",
                "Campo **USD** para convertir: muestra el equivalente en CUP al momento.",
                "**Chip de redondeo:** aparece cuando el monto no es un billete exacto; **Usar** aplica el monto redondeado.",
                "**+ Otra moneda temporal:** pide **Nombre** (EUR, MLC…) y **Valor en CUP** → **Usar**. Se muestra una conversión temporal con **⇄ Invertir** y una X para **Quitar moneda temporal**."
            ),
            Bloque.Subtitulo("Semana y Este mes"),
            lista(
                "Cada fila muestra el total aproximado en USD y el número de ventas.",
                "Toca **Semana** para abrir **Registro semanal** (7 días, con **Detalles** por día) o **Este mes** para **Registro mensual**.",
                "**Detalles** abre el resumen del día con botón **Compartir**."
            )
        )
    ),
    SeccionGuia(
        "Ventas", Icons.AutoMirrored.Filled.ReceiptLong, listOf(
            Bloque.Ruta("Dónde tocar: pestaña **Ventas** en el rail derecho."),
            Bloque.Subtitulo("Parte superior"),
            lista(
                "**+ Nueva venta**.",
                "**Pedidos pendientes**.",
                "**Buscar venta:** busca por cliente, producto o monto. La X borra la búsqueda.",
                "Filtros **Todas**, **Cobradas**, **Por cobrar**. Si no hay resultados, **Quitar filtro** limpia búsqueda y filtro.",
                "**Excel**, **CSV**, **PDF**: exportan la lista visible. Nota: si el filtro deja la lista vacía, exportan todas las ventas.",
                "Vistas **Día a día** (agrupa por fecha; toca la cabecera del día para expandir o contraer) y **Todas** (lista plana)."
            ),
            Bloque.Subtitulo("Cada venta"),
            lista(
                "Cliente, hora, folio, insignia **Cobrada** o **Por cobrar** y distintivo **MAYORISTA** si corresponde.",
                "Monto pagado en USD, CUP y/o la otra moneda, producto y medio de pago.",
                "**Cobrar venta** (solo si está por cobrar): cambia la venta a cobrada.",
                "**Lápiz** (Editar): abre **Editar venta**.",
                "**Basura** (Borrar): pide confirmación y luego ofrece **Deshacer** unos segundos."
            ),
            Bloque.Subtitulo("Cierre de caja"),
            Bloque.Ruta("Dónde tocar: **☰ Menú** → **Cierre de caja**."),
            lista(
                "Flechas **Día anterior** / **Día siguiente** para cambiar de fecha.",
                "**Total cobrado del día** en USD, número de ventas y tasa; desglose en **Efectivo** y **Transferencia y tarjetas**. Las ventas fiadas no cuentan como cobro del día.",
                "Si el día es hoy: botón **Cerrar caja de hoy**, que pasa a **Caja cerrada hoy**.",
                "Abajo: **Compartir** (texto del cierre) y **Detalles** (ventas cobradas del día)."
            ),
            Bloque.Subtitulo("Pedidos pendientes"),
            Bloque.Ruta("Dónde tocar: **Ventas** → **Pedidos pendientes**, o **☰ Menú** → **Pedidos pendientes**."),
            lista(
                "**Nuevo pedido**, **Compartir** y **Buscar pedido**.",
                "Al crear un pedido puedes elegir **Recordatorio de cobro** (**Mañana 9:00**, **En 3 días**, **Otra fecha…** o **Sin recordatorio**); el aviso se guarda en **Alarmas**.",
                "Cada pedido muestra cliente, productos, nota, total y acciones **Compartir pedido**, **Editar pedido**, **Borrar pedido** y **Cobrar**.",
                "**Cobrar** abre Nueva venta con los datos del pedido; al guardar la venta, el pedido se elimina.",
                "Los pedidos no cuentan como venta hasta que se cobran."
            ),
            Bloque.Subtitulo("Catálogo de productos"),
            Bloque.Ruta("Dónde tocar: **☰ Menú** → **Catálogo de productos**."),
            lista(
                "**+ Agregar producto** y **Buscar producto**.",
                "**Exportar CSV** y **Importar CSV**: comparten el catálogo como texto separado por comas o lo cargan desde un archivo. Columnas: Categoria, Subcategoria, Nombre, Precio USD, Precio CUP. Si el nombre ya existe, se actualiza; las filas sin nombre o sin precio se omiten.",
                "Botón **Categorías: renombrar y ordenar**: renombra, sube/baja o arrastra con pulsación larga para ordenar.",
                "Lista por categoría; toca una categoría para desplegarla. Cada producto tiene **Editar** y **Borrar**.",
                "El formulario pide Categoría, Subcategoría (opcional), Nombre, Precio en USD y Precio en CUP. Nombre y al menos un precio son obligatorios."
            )
        )
    ),
    SeccionGuia(
        "Nueva venta", Icons.Default.Add, listOf(
            Bloque.Ruta("Dónde tocar: botón **Nueva venta** en Inicio o en Ventas, o mantén pulsado el **+** del rail en Ventas."),
            Bloque.Texto("La hoja tiene cuatro partes: **Cobro**, **Productos**, **Cliente y condiciones** y **Compartir ticket**. Abajo, **Cancelar** y **Guardar** (desactivado mientras faltan datos). Arriba, la **X** para cerrar."),
            Bloque.Nota("Si cierras sin guardar, Vendí conserva un borrador. Al volver a abrir verás **Continuaste tu borrador** y **Empezar de cero**."),
            Bloque.Subtitulo("1. Cobro"),
            lista(
                "Chips de moneda: **USD**, **CUP**, **Mixto**, **Otra**.",
                "**Mixto** pide **Cantidad en USD** y **Cantidad en CUP**; ambas obligatorias.",
                "**Otra** pide moneda, cantidad, tasa, medio de pago y, si quieres, **+ USD**, **+ CUP** o **Solo**.",
                "**Medio de pago:** **Efectivo** o el nombre de tus tarjetas guardadas. Si no hay tarjetas, aparece **Transferencia**.",
                "Si hay una tarjeta con QR guardada aparece **Mostrar QR para cobrar**."
            ),
            Bloque.Subtitulo("2. Productos"),
            lista(
                "Botón **Catálogo de productos** → buscador **Buscar producto**, botones − / + y barra **Cesta**. Pulsa **Usar en la venta** para pasarlos a la venta.",
                "Campo **Producto (opcional)** para escribir a mano.",
                "En modo **Mayorista** el campo Producto se llena desde el catálogo y cada línea permite poner un total especial."
            ),
            Bloque.Subtitulo("3. Cliente y condiciones"),
            lista(
                "Campo **Cliente (opcional)**; debajo aparecen chips con clientes que empiezan por lo escrito.",
                "**Fiado · queda debiendo:** activado, la venta queda **Por cobrar** y no entra en la caja del día. Pide nombre de cliente, permite **Pago parcial** y ofrece **Recordatorio de cobro** para la pestaña Alarmas.",
                "Si el cliente ya debe dinero, aparece un aviso con su deuda y su límite. El aviso informa, no bloquea.",
                "**Mayorista:** activa precios por línea al elegir productos del catálogo."
            ),
            Bloque.Subtitulo("4. Compartir ticket"),
            lista(
                "**Compartir ticket como texto** y **Compartir imagen del ticket**.",
                "**Imprimir ticket por Bluetooth:** usa impresoras Bluetooth vinculadas; en Android 12 o superior pide permiso al usarla por primera vez."
            ),
            Bloque.Subtitulo("Al guardar"),
            lista(
                "**Cobro repetido:** aviso **Puede ser un cobro repetido** con **Seguir revisando** o **Es otro cliente**.",
                "**Sugerencia:** **Como tus últimas ventas…** con **Usar** o **Ahora no**.",
                "**Posible error** por monto o tasa anormal: **Guardar igual** o **Volver a revisar**."
            )
        )
    ),
    SeccionGuia(
        "Cálculo", Icons.Default.Calculate, listOf(
            Bloque.Ruta("Dónde tocar: pestaña **Cálculo** en el rail derecho."),
            Bloque.Subtitulo("Conversor"),
            lista(
                "Muestra **De USD a CUP** o **De CUP a USD**; el botón **Invertir** cambia la dirección.",
                "Escribe la cantidad y mira el resultado debajo.",
                "**Redondeo CUP:** chips **Exacto**, **5**, **10**, **50**. El redondeo se guarda y se usa en toda la app."
            ),
            Bloque.Subtitulo("Cobro mixto"),
            lista(
                "Campos **Total a cobrar (USD)**, **Paga USD** y **Paga CUP**.",
                "Muestra **Falta: …** o **Vuelto: …** con su equivalencia."
            ),
            Bloque.Subtitulo("Precio"),
            lista(
                "Escribe **Costo**, **Gastos** y **Ganancia deseada (%)**.",
                "Muestra **Precio sugerido** y **Ganancia neta** en la moneda elegida."
            )
        )
    ),
    SeccionGuia(
        "Alarmas", Icons.Default.Notifications, listOf(
            Bloque.Ruta("Dónde tocar: pestaña **Alarmas** en el rail derecho."),
            Bloque.Subtitulo("Crear un recordatorio"),
            lista(
                "Campo **Título** (obligatorio).",
                "Categoría: chips **Cobrar**, **Entregar**, **Comprar**.",
                "Cuándo: **En 1 hora**, **Mañana 9:00** o el botón **Alarma: …** para elegir fecha y hora.",
                "Pulsa **+ Agregar recordatorio**. En Android 13 o superior pedirá permiso de notificaciones."
            ),
            Bloque.Subtitulo("Gestionar recordatorios"),
            lista(
                "Marca la casilla para darlo por hecho (cancela la alarma).",
                "La **papelera** borra el recordatorio tras confirmar.",
                "**Recordatorio de cobro:** al sonar, el aviso muestra **Cobrar a …**. Tócalo para abrir **Clientes** en la cuenta de ese cliente. Si viene de una venta fiada, el botón **Cobrar venta** salda esa venta y el recordatorio.",
                "Enlace **¿No suenan las alarmas?**: abre una ayuda con **Abrir ajustes** para revisar notificaciones, inicio automático y batería."
            ),
            Bloque.Nota("En Modo demostración no se programan alarmas reales.")
        )
    ),
    SeccionGuia(
        "Tarjetas", Icons.Default.CreditCard, listOf(
            Bloque.Ruta("Dónde tocar: pestaña **Tarjetas** en el rail derecho."),
            Bloque.Subtitulo("Lista"),
            lista(
                "Botón **Agregar tarjeta**. Si no hay ninguna: «Aún no tienes tarjetas guardadas.».",
                "Cada tarjeta muestra banco, moneda, número enmascarado, titular, **Ver QR** y la estrella de favorita.",
                "El **Nombre del titular** es el nombre visible de la tarjeta en toda la app (no hay campo «alias»)."
            ),
            Bloque.Subtitulo("Abrir una tarjeta"),
            lista(
                "Toca una tarjeta para abrirla a pantalla completa con su QR.",
                "Botones **Copiar número**, **Compartir datos**, **Editar** y **Cerrar**."
            ),
            Bloque.Subtitulo("Crear o editar tarjeta"),
            lista(
                "Formulario: **Nombre del titular** (obligatorio), **Banco**, **Moneda**, **Número de tarjeta**, **Teléfono a confirmar** y **Elegir imagen del QR**.",
                "**Estilo visual:** elige **Automático** o una muestra de la galería.",
                "**Guardar** o **Cancelar**. Para borrar: **Borrar tarjeta** y confirma con **Toca otra vez para borrar**."
            ),
            Bloque.Nota("Los datos de las tarjetas se guardan cifrados en el teléfono y no entran en las copias de seguridad.")
        )
    ),
    SeccionGuia(
        "Otras pantallas", Icons.Default.Build, listOf(
            Bloque.Ruta("Dónde tocar: **☰ Menú** → elige la sección. Ajustes también está en el **engranaje** de la barra superior."),
            Bloque.Subtitulo("Herramientas"),
            lista(
                "**Calc:** calculadora con **Copiar**.",
                "**Peso:** convierte entre g, kg, lb y oz con **⇄ Invertir**.",
                "**Notas:** crea, busca, fija arriba, comparte y borra notas.",
                "**Cont.:** conteo rápido con **-1**, **+1** y **Reiniciar**."
            ),
            Bloque.Subtitulo("Clientes y fiado"),
            lista(
                "Tarjeta **Te deben** en USD y número de clientes con deuda.",
                "**Límite** fija el límite de fiado del cliente.",
                "**Cobrar todo** marca como cobradas todas las ventas pendientes del cliente.",
                "**Estado de cuenta:** cada cliente con deuda tiene un botón que comparte su saldo y sus ventas por cobrar como texto."
            ),
            Bloque.Subtitulo("Métricas"),
            lista(
                "Rangos **Semana**, **Mes**, **Año**.",
                "Indicadores **Ventas**, **Total** y **Ticket** comparados con el periodo anterior.",
                "**Productos más vendidos** y **Horas de más venta**."
            ),
            Bloque.Subtitulo("Informe del mes (imagen)"),
            Bloque.Texto("Genera una imagen del mes con lo cobrado, ventas, clientes y mejor día. Botones **‹ Mes**, **Compartir** y **Mes ›**. Incluye la comparación con el mes anterior: **Subió**, **Bajó** o **Igual que el mes anterior**."),
            Bloque.Subtitulo("Historial de la tasa"),
            Bloque.Texto("Tasa actual, variación frente al cierre anterior y lista de **Registros** con **Copiar** y **Usar** (aplica esa tasa a la app)."),
            Bloque.Subtitulo("Info del negocio"),
            Bloque.Texto("Abre tocando **Vendí** en la barra superior. Guarda logo, **Nombre del negocio**, **Dirección**, **Teléfono** y **Horarios** para los tickets."),
            Bloque.Subtitulo("Ajustes"),
            lista(
                "Grupos: **Sonidos**, **Seguridad y privacidad**, **Registrar venta sin abrir la app**, **Avisos inteligentes**.",
                "Interruptor **Modo demostración**: prueba la app con datos falsos sin tocar tus datos reales. Se muestra la cinta **Modo demo · datos de prueba** con **Salir**."
            ),
            Bloque.Subtitulo("Copia de seguridad"),
            Bloque.Ruta("Dónde tocar: icono de **nube** en la barra superior."),
            lista(
                "**Copia de seguridad:** guardar o restaurar todos los datos, con contraseña opcional. También muestra las copias automáticas diarias.",
                "**Exportar ventas (Excel)**.",
                "**Compartir copia en la nube:** comparte una copia por Drive, correo u otra app.",
                "**Traspaso rápido (sin conexión):** pasa ventas, catálogo y pedidos a otro teléfono."
            )
        )
    ),
    SeccionGuia(
        "Widget y accesos rápidos", Icons.Default.TouchApp, listOf(
            Bloque.Ruta("Dónde tocar: mantén pulsado un espacio libre de la pantalla de inicio → **Widgets** → **Vendí**."),
            Bloque.Subtitulo("Widget «Vendí · Hoy»"),
            lista(
                "Muestra lo cobrado hoy en USD y CUP, el número de ventas, la última venta y los pedidos pendientes, con un anillo que compara USD y CUP.",
                "Botón **Vender** (abre Nueva venta).",
                "Tócalo para abrir Vendí.",
                "Sin ventas hoy muestra **Toca Vender para empezar**."
            ),
            Bloque.Subtitulo("Otros accesos"),
            lista(
                "**Atajo «+»** del rail en Ventas: mantenlo pulsado medio segundo.",
                "**Mosaico de Ajustes rápidos**: toca el mosaico o su botón **Vender** para abrir Nueva venta.",
                "**Aviso de acceso rápido**: el botón **Vender** abre Nueva venta.",
                "**Mantener pulsado el icono de Vendí**: atajos **Nueva venta**, **Cierre** y **Pedidos**."
            )
        )
    ),
    SeccionGuia(
        "Notas importantes", Icons.Default.Info, listOf(
            Bloque.Lista(
                listOf(
                    "**Impresión Bluetooth:** el flujo existe, pero no se probó con una impresora térmica real. Prueba una impresión antes de depender de ella.",
                    "**Alarmas:** si tu teléfono restringe alarmas, usa el enlace **¿No suenan las alarmas?** en Alarmas y revisa notificaciones, inicio automático y batería.",
                    "**Gestos:** desliza a izquierda o derecha sobre el contenido para cambiar de pestaña. Con el teclado abierto el deslizamiento no cambia de pestaña. También hay pulsación larga en el **+** del rail y arrastre para ordenar categorías.",
                    "**Tarjetas:** no existe campo «alias»; el nombre visible es **Nombre del titular**.",
                    "**Exportar con filtro vacío:** si un filtro de Ventas deja la lista vacía, Excel, CSV y PDF exportan todas las ventas."
                )
            )
        )
    )
)

/** Pinta en negrita y color de acento los trozos entre **dobles asteriscos** */
@Composable
private fun conEstilo(texto: String): AnnotatedString {
    val acento = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        var resto = texto
        while (resto.isNotEmpty()) {
            val ini = resto.indexOf("**")
            if (ini < 0) {
                append(resto)
                break
            }
            append(resto.substring(0, ini))
            val fin = resto.indexOf("**", ini + 2)
            if (fin < 0) {
                append(resto.substring(ini))
                break
            }
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = acento))
            append(resto.substring(ini + 2, fin))
            pop()
            resto = resto.substring(fin + 2)
        }
    }
}

@Composable
fun GuiaUsoDialog(onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Índice de cada cabecera de sección dentro de la lista: [0] intro, [1] contenido
    val indices = remember {
        val lista = mutableListOf<Int>()
        var n = 2
        SECCIONES.forEach { s ->
            lista.add(n)
            n += 1 + s.bloques.size
        }
        lista
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = cs.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = cs.primary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Guía de uso",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = cs.onSurfaceVariant)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().testTag("guia-lista"),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "intro") {
                        Surface(shape = RoundedCornerShape(16.dp), color = cs.primaryContainer) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.TouchApp, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Cada sección empieza con «Dónde tocar». Los nombres de botones van resaltados así.",
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = cs.onPrimaryContainer
                                )
                            }
                        }
                    }

                    item(key = "contenido") {
                        Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerLow) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(
                                    "CONTENIDO",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.sp,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 4.dp)
                                )
                                SECCIONES.forEachIndexed { i, s ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { scope.launch { listState.animateScrollToItem(indices[i]) } }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(s.icono, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            s.titulo,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = cs.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    SECCIONES.forEachIndexed { i, seccion ->
                        item(key = "cab-$i") {
                            Column(Modifier.padding(top = 14.dp)) {
                                HorizontalDivider(color = cs.outlineVariant)
                                Spacer(Modifier.height(14.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(36.dp)
                                            .padding(end = 0.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Icon(seccion.icono, contentDescription = null, tint = cs.primary, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        seccion.titulo,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.onBackground
                                    )
                                }
                            }
                        }
                        items(seccion.bloques.size, key = { b -> "bloque-$i-$b" }) { b ->
                            BloqueVista(seccion.bloques[b])
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BloqueVista(bloque: Bloque) {
    val cs = MaterialTheme.colorScheme
    when (bloque) {
        is Bloque.Texto -> Text(
            conEstilo(bloque.texto),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = cs.onSurface
        )

        is Bloque.Subtitulo -> Text(
            bloque.texto,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = cs.primary,
            modifier = Modifier.padding(top = 6.dp)
        )

        is Bloque.Lista -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            bloque.titulo?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface) }
            bloque.items.forEachIndexed { i, item ->
                Row(verticalAlignment = Alignment.Top) {
                    if (bloque.numerada) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .background(cs.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = cs.onPrimary, textAlign = TextAlign.Center)
                        }
                    } else {
                        Text("•", fontSize = 14.sp, lineHeight = 20.sp, color = cs.primary, fontWeight = FontWeight.Bold, modifier = Modifier.width(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        conEstilo(item),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        is Bloque.Ruta -> Surface(shape = RoundedCornerShape(14.dp), color = cs.primaryContainer) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.TouchApp, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    conEstilo(bloque.texto),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = cs.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is Bloque.Nota -> Surface(shape = RoundedCornerShape(14.dp), color = cs.tertiaryContainer) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.Info, contentDescription = null, tint = cs.onTertiaryContainer, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    conEstilo(bloque.texto),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = cs.onTertiaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
