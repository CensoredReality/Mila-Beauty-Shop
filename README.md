# Vendí

App Android offline-first para el puesto de venta de un negocio pequeño. Permite anotar ventas, cobros, pedidos y cierre de caja sin internet. Hecha en Kotlin con Jetpack Compose y Room (base de datos local del teléfono).

## Ecosistema: Vendí y Vendí-Control

Vendí es la app del **puesto de venta** (caja, ventas, fiado, catálogo, pedidos).  
**Vendí-Control** es la app del **dueño** (inventario/stock, reportes, arqueo contable) y se construye por separado. Vendí no implementa stock, inventario ni arqueo contable de dueño.

Las dos apps se comunican por el **contrato de datos v1**: `docs/contrato-datos-vendi-control.md`.

## Descripción general

- **Offline-first:** todo vive en el teléfono (base de datos `vendi.db` y preferencias).
- **Multi-moneda:** USD y CUP, más una moneda temporal opcional con su tasa.
- **Negocio pequeño:** un solo teléfono o varios por traspaso offline.
- **Sin cuenta ni nube:** no hay sincronización en la nube ni pagos online.

## Funcionalidades actuales

### Navegación
- 5 pestañas: Inicio, Ventas, Cálculo, Alarmas, Tarjetas.
- Rail lateral + `HorizontalPager` con deslizamiento sincronizado.
- Menú lateral, búsqueda global y logo dinámico centrado en la barra superior.

### Ventas y cobros
- Nueva venta, edición, borrado con deshacer.
- Métodos/monedas: USD, CUP, mixto y moneda temporal.
- Vuelto, mayorista, líneas de ticket.
- Filtros, historial por día.
- Aviso de cobro repetido y anomalía de monto/tasa.

### Fiado y clientes
- Límite de deuda por cliente.
- Abonos parciales y saldo a favor por sobrante.
- Estado de cuenta compartible por WhatsApp.

### Catálogo y pedidos
- Productos, categorías y subcategorías.
- Import/export CSV del catálogo.
- Pedidos pendientes: cobro, edición, deshacer.
- Exportación XLSX y CSV de pedidos.

### Cierre de caja
- Resumen diario y historial en preferencias.
- Texto compartible del cierre.
- El arqueo contable profundo corresponde a Vendí-Control.

### Tasa USD/CUP
- Tasa actual e historial.
- Aviso por salto configurable.
- Moneda temporal.

### Tarjetas
- Alta/edición, QR, favorito.
- Cifrado con `AndroidKeyStore`.
- Exportación/importación cifrada con contraseña o PIN.

### Alarmas y recordatorios
- `AlarmManager`, reprogramación tras reinicio.
- Acciones desde la notificación.

### Backup y traspaso offline
- Backup manual JSON con contraseña opcional y checksum SHA-256.
- Copia automática diaria (retención 7) cuando hay datos relevantes.
- Traspaso offline P2P/QR (JSON schema 3) con ventas, productos, pedidos, clientes, abonos, notas, cierres y tasa confirmada.
- Unión segura que no pisa abonos existentes; compatible con schema 1 y 2.
- Tarjetas protegidas fuera de copia general/traspaso; viajan solo por exportación/importación cifrada explícita.

### Integraciones Android
- Impresión Bluetooth SPP con MAC recordada.
- Selector explícito, ticket de prueba, timeout y reintento de permiso Android 12+.
- Widget, mosaico de Ajustes rápidos, atajos.

### Modo Demostración
- Base Room en memoria + preferencias demo aisladas (`vendi_demo_prefs`).
- No toca `vendi.db` ni `belleza_prefs`.

### Inteligencia local
- Sugerencias de cobro, producto habitual, anomalías, borrador, jornada/meta.
- Reactiva a ajustes, explicable, sin auto-guardado.
- Aislada de demo.

### Accesibilidad y feedback
- Descripciones de acciones, grupos semánticos, touch targets ≥ 48 dp.
- Gestión segura de foco.
- Sonido y háptico quirúrgico.
- Animaciones de lista con `VendiMotion`.

## Formatos de exportación e intercambio

- XLSX ventas: hojas `Resumen` y `Detalle de Ventas` (snapshot de tasa). En ventas fiadas pendientes, la columna de composición muestra la deuda restante, no dinero cobrado.
- XLSX pedidos: hojas `Resumen` y `Pedidos`.
- CSV ventas, CSV pedidos, CSV catálogo.
- PDF ventas (entrega rápida).
- Traspaso JSON schema 3 y Backup JSON (protegidos/checksum).
- Especificación detallada: `docs/contrato-datos-vendi-control.md`.

## Privacidad y seguridad

- Datos locales; tarjetas cifradas con `AndroidKeyStore` y nunca en claro.
- Bloqueo/privacidad/capturas y claves protegidas fuera de backup general.
- Backup con contraseña opcional y checksum.

## Arquitectura y estructura

- Kotlin, Jetpack Compose, Room v9.
- Entidades principales: `products`, `sales`, `pedidos`, `notas`, `clientes`.
- Preferencias: `Demo.prefs`.
- Pantallas y módulos principales: `MainActivity`, `VentasTab`, `Cobros`, `Clientes`, `Catalogo`, `Pedidos`, `Tarjetas`, `Impresion`, `Traspaso`, `Backup`, `Export`/`PedidosXlsx`, `Inteligencia`/`Habitos`, `Sonido`, `LogoDinamico`.
- Gobernanza para agentes: `AGENTS.md` y skills versionadas en `.agents/skills/`.

## Compilación, pruebas y CI

Requisitos: JDK 17, Gradle 8.11 y Android SDK (compileSdk 35).

```bash
export JAVA_HOME=~/jdk17
export ANDROID_HOME=~/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
export PATH=$JAVA_HOME/bin:$PATH

./gradlew testDebugUnitTest   # pruebas automáticas
./gradlew assembleDebug       # APK de prueba
./gradlew assembleRelease     # APK final (Vendi.apk)
```

Para comprobar un cambio pequeño sin correr todas las pruebas:

```bash
./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:testDebugUnitTest --tests "com.minegociobelleza.DemoTest"
```

El APK sale en `app/build/outputs/apk/release/Vendi.apk`.

En GitHub Actions (`.github/workflows/build-release-apk.yml`) cada envío a `main` corre las pruebas, firma el APK y lo deja como artefacto `Vendi-APK`. El `versionCode` es `1000 + número de corrida`, así cada versión nueva se puede instalar encima de la anterior.

`CapturasPantallaTest` y `CapturasAnchoTest` validan regresiones visuales.

## Firma de la app (importante)

Android solo deja instalar una actualización si viene firmada con la **misma clave** que la versión instalada. La clave es el archivo dentro del secreto `KEYSTORE_B64` del repositorio (Actions secrets), y el flujo de trabajo también usa los secretos opcionales `KEYSTORE_PASSWORD`, `KEY_PASSWORD` y `KEYSTORE_ALIAS`.

- **Haz una copia de seguridad** del valor de `KEYSTORE_B64` y de las contraseñas, fuera de GitHub (por ejemplo, en un gestor de contraseñas).
- Si se pierde esa clave, no se podrán instalar actualizaciones encima de la app ya instalada: habría que desinstalar y reinstalar (perdiendo los datos, salvo que antes se haga una copia de seguridad desde la app).
- No cambies las contraseñas ni el alias mientras uses la misma clave. Si algún día se cambian, guarda también los valores nuevos.
- No compartas estos secretos ni los pongas en archivos del repositorio.

## Firma de release y CI (estado temporal)

Estado actual:

- El workflow de GitHub Actions entrega `KEYSTORE_FILE` desde `KEYSTORE_B64`.
- `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD` todavía NO se pasan desde el workflow.
- Por eso, `app/build.gradle.kts` conserva temporalmente el respaldo histórico `"minegocio"` para contraseña/alias si faltan esas variables.
- El release NO usa la firma debug; `KEYSTORE_FILE` sigue siendo obligatorio.

Por qué está así:

- El token usado en la sesión no tenía permiso `workflow` para editar `.github/workflows`.

TODO antes de distribuir la app a terceros:

1. Crear en GitHub (Settings → Secrets and variables → Actions) los secretos `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD` (además de `KEYSTORE_B64`).
2. Editar `.github/workflows/...` desde la web de GitHub (o con un token con scope `workflow`) para pasar esas tres variables al paso de release.
3. Quitar el respaldo `"minegocio"` de `app/build.gradle.kts` para que el build release falle explícitamente si falta algún secreto.
4. Opcional recomendable: rotar contraseña/alias del keystore con `keytool` (misma clave de firma, no rompe actualizaciones) y actualizar los secrets.
5. Probar un APK release real (R8/ProGuard) en dispositivo: ventas, fiado/abonos, backup/restauración, traspaso, tarjetas, exportaciones y widget.

Nota de seguridad: el archivo `.jks` nunca debe subirse al repo; `"minegocio"` es un respaldo temporal, no una contraseña adecuada para distribución pública.

## Datos y privacidad

- La base de datos (`vendi.db`) y las preferencias viven solo en el teléfono.
- Las tarjetas se guardan cifradas con una clave del almacén del sistema Android (`AndroidKeyStore`) y no entran en las copias de seguridad.
- La app no tiene copia automática de Android (`allowBackup=false`).
- La copia automática diaria se guarda en la carpeta privada de la app y se conservan las últimas 7.
- Si la app se cierra por un error, guarda el detalle en privado y ofrece compartirlo la próxima vez que se abre.

## Estructura

- `app/src/main/java/com/minegociobelleza/`: pantallas y lógica (Kotlin).
- `app/src/main/res/`: recursos, iconos y textos.
- `app/src/test/`: pruebas unitarias y capturas con Robolectric.
- `app/build.gradle.kts`: configuración de compilación, firma y versión.
- `docs/`: documentación (contrato de datos, etc.).

## Roadmap y límites

Vendí **no** hace:
- Stock/inventario ni alertas de existencias.
- Arqueo contable de dueño.
- Multiusuario complejo.
- Sincronización en la nube.
- Pagos online.

El siguiente paso del ecosistema es Vendí-Control, que consume el contrato v1.

## Créditos y licencia

Proyecto interno. Sin licencia pública declarada en el repositorio.