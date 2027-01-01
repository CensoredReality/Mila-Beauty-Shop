# Vendí

App Android para anotar ventas, cobros y pedidos de un negocio pequeño. Funciona sin internet.
Hecha en Kotlin con Jetpack Compose y Room (base de datos local del teléfono).

## Qué hace

- **Inicio:** resumen del día, tasa de cambio y accesos rápidos.
- **Ventas:** nueva venta, lista por día, cierre de caja, exportar a Excel, cobrar pedidos.
- **Catálogo:** productos y precios en USD y CUP, por categoría y subcategoría.
- **Pedidos, clientes y notas:** pedidos pendientes, límite de fiado por cliente, recordatorios.
- **Tarjetas:** datos de tarjetas guardados cifrados en el teléfono.
- **Copia de seguridad:** guardar y restaurar en un archivo (con contraseña opcional) y copia automática diaria dentro de la app.
- **Traspaso rápido:** pasar ventas, catálogo o pedidos a otro teléfono sin internet (Wi-Fi Direct o código QR). El teléfono que envía elige qué información va en el paquete; lo que no elige no sale de su teléfono.
- **Widget y mosaico de Ajustes rápidos.**

## Probarlo y compilarlo

Requisitos: JDK 17, Gradle 8.9 y Android SDK (compileSdk 35).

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

En GitHub Actions (`.github/workflows/build-release-apk.yml`) cada envío a `main` corre las pruebas,
firma el APK y lo deja como artefacto `Vendi-APK`. El `versionCode` es `1000 + número de corrida`,
así cada versión nueva se puede instalar encima de la anterior.

## Firma de la app (importante)

Android solo deja instalar una actualización si viene firmada con la **misma clave** que la versión instalada.
La clave es el archivo dentro del secreto `KEYSTORE_B64` del repositorio (Actions secrets), y el flujo de
trabajo también usa los secretos opcionales `KEYSTORE_PASSWORD`, `KEY_PASSWORD` y `KEYSTORE_ALIAS`.

- **Haz una copia de seguridad** del valor de `KEYSTORE_B64` y de las contraseñas, fuera de GitHub (por ejemplo, en un gestor de contraseñas).
- Si se pierde esa clave, no se podrán instalar actualizaciones encima de la app ya instalada: habría que desinstalar y reinstalar (perdiendo los datos, salvo que antes se haga una copia de seguridad desde la app).
- No cambies las contraseñas ni el alias mientras uses la misma clave. Si algún día se cambian, guarda también los valores nuevos.
- No compartas estos secretos ni los pongas en archivos del repositorio.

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
