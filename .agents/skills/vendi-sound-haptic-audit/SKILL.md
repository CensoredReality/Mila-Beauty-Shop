---
name: vendi-sound-haptic-audit
description: Audita y diseña la capa sensorial (sonido, vibración y feedback visual) de la app Android "Vendí" (Kotlin + Jetpack Compose + Room + SharedPreferences, offline-first). Úsala cuando pidan «auditar sonido», «feedback háptico», «micro-sonido UI», «sonidos de la app», «vibración de la app» o «revisar el feedback al guardar/cobrar». Detecta hitos sensoriales que faltan, evita sobre-sonorización y mantiene la experiencia "Clay Tech" sin dependencias externas ni cambios en lo existente.
---

# Vendí Sound & Haptic Audit

## Principio rector
En una app de ventas/cobros, el feedback sensorial es **quirúrgico**:
- Base: feedback visual de estado + vibración/háptico.
- Sonido: solo en hitos concretos de alto valor (lista de abajo).
- Prohibido sonorizar scroll, foco, teclado, hover o navegación ordinaria.
- El sonido de cada hito respeta el interruptor general y el suyo propio.

## Estado actual (verificado)
Esto ya existe. La auditoría parte de aquí y **no** lo sustituye.

| Archivo | Qué existe hoy |
| :--- | :--- |
| `app/src/main/java/com/minegociobelleza/Sonido.kt` | `object Sonidos` con `CLAVE_GENERAL = "sonidos"`, `CLAVE_ENTRADA = "sonido_entrada"`, `CLAVE_VENTA = "sonido_venta"`, `CLAVE_EXPORT = "sonido_export"`, `CLAVE_DESHACER = "sonido_deshacer"` y `activo(context, clave)` (general + propia, leídas con `Demo.prefs`). `CLAVE_VIBRACION = "vibracion"` y `vibracionActiva(context)` (defecto `true`); `vibrar()` no vibra si ese interruptor está apagado. `vibrarOk(context)` (60 ms), `vibrarError(context)` (90-70-90 ms) con `Vibrator`/`VibrationEffect` y `VibrationAttributes.USAGE_TOUCH` en API 33+. `sonidoLogro(context)` con `MediaPlayer`, `res/raw/ticket.mp3` (50 KB, 1,593 s), volumen 0.5, solo si `CLAVE_VENTA` está activo. `sonidoExportOk(context)` (`res/raw/export_ok.ogg`, ~0.25 s) y `sonidoDeshacer(context)` (`res/raw/undo.ogg`, ~0.20 s) con `MediaPlayer`, volumen 0.4, con su interruptor propio. |
| `app/src/main/java/com/minegociobelleza/Exito.kt` | `ExitoVenta`: al entrar, `LaunchedEffect(Unit)` llama `sonidoLogro(context)` y `haptic.performHapticFeedback(HapticFeedbackType.LongPress)` con `LocalHapticFeedback.current`. La animación dura `DURACION_MS = 1593`, igual que `ticket.mp3`. |
| `app/src/main/java/com/minegociobelleza/MainActivity.kt` | Muestra `ExitoVenta` cuando `exitoVisible` es true (aprox. línea 662). |
| `app/src/main/java/com/minegociobelleza/Cobros.kt` | Al guardar una venta llama `vibrarOk(ctx)` (aprox. línea 326). El háptico sin uso ya se eliminó. En el botón «Guardar», si la venta no es válida llama `vibrarError(ctx)` (aprox. línea 435). La anomalía de tasa y monto es solo visual (diálogo de confirmación). |
| `app/src/main/java/com/minegociobelleza/SplashVendi.kt` | Sonido de entrada con `MediaPlayer` y audio en partes base64 (`res/raw/splash_audio_00a.txt` … `_09.txt`), armado en `cacheDir`, solo si `CLAVE_ENTRADA` está activo. Se libera en `DisposableEffect.onDispose`. |
| `app/src/main/java/com/minegociobelleza/Ajustes.kt` | Grupo «Sonidos y vibración»: interruptores «Sonidos de la app» (`CLAVE_GENERAL`), «Entrada» (`CLAVE_ENTRADA`), «Venta guardada» (`CLAVE_VENTA`), «Exportar» (`CLAVE_EXPORT`) y «Deshacer» (`CLAVE_DESHACER`), todos bajo el general. «Vibración» (`CLAVE_VIBRACION`) es independiente del general. Guardados en `prefs` de `Demo.prefs`. |
| `app/src/main/java/com/minegociobelleza/Export.kt` | `exportarVentasXlsx`, `exportarVentasCsv`, `exportarCatalogoCsv` y `exportarVentasPdf`. Al terminar llaman `vibrarOk(app)` + `sonidoExportOk(app)`; si fallan, `vibrarError(app)` + `Toast`. Las funciones puras `ventasACsv` y `filasPdfVentas` están probadas en `VentasExportTest`. |
| `app/src/main/java/com/minegociobelleza/Backup.kt` | Copia y restaura `belleza_prefs` (`PREFS = "belleza_prefs"`). Las claves nuevas de preferencias (`sonido_export`, `sonido_deshacer`, `vibracion`, ...) entran solas en la copia. `vibrarError` solo se usa en `PasswordDialog`. |
| `app/src/main/java/com/minegociobelleza/Demo.kt` | `Demo.prefs(context)` devuelve `vendi_demo_prefs` en demo y `belleza_prefs` en real. `Demo.activo` es estado observable. El modo demo **no** silencia los sonidos hoy. |
| `app/src/main/java/com/minegociobelleza/VentasTab.kt`, `Pedidos.kt` | Borrado con confirmación y aviso «Deshacer» de 5 segundos. «Borrar» llama `vibrarOk`; «Deshacer» llama `vibrarOk` + `sonidoDeshacer`. |
| `app/src/main/java/com/minegociobelleza/Inicio.kt` | Al guardar la tasa llama `vibrarOk(context)`. Al cumplirse la meta del día por primera vez vibra con `vibrarOk(context)` y muestra un `Toast` (una vez al día). |
| `gradle/libs.versions.toml` | Compose BOM `2025.09.00`, Room `2.7.2`. `datastore` aparece en el catálogo pero **no** se usa en `app/build.gradle.kts`. |

## Mapeo con las funciones existentes
Usa lo que ya hay. No crees un segundo sistema.

| Necesidad | Usar hoy |
| :--- | :--- |
| Confirmación táctil de venta guardada | `vibrarOk(context)` |
| Error de validación o bloqueo | `vibrarError(context)` |
| Sonido de venta guardada | `sonidoLogro(context)` (ya incluye su interruptor) |
| Háptico dentro de Compose | `LocalHapticFeedback.current.performHapticFeedback(HapticFeedbackType.LongPress)` |
| Interruptor de sonido nuevo | Nueva clave en `object Sonidos` + fila en `Ajustes.kt` + lectura con `Sonidos.activo(context, clave)` |
| Interruptor de vibración | `Sonidos.vibracionActiva(context)` (clave `vibracion`, independiente del general); `vibrar()` ya lo respeta |
| Alternativa si un tipo de Compose no existe en la BOM | `LocalView.current.performHapticFeedback(...)` o el wrapper de `Sonido.kt` |

Antes de usar un tipo de `HapticFeedbackType` distinto de `LongPress`, comprueba que existe en Compose BOM `2025.09.00`. Si no existe, no lo propongas: usa la alternativa de la tabla.

## Hitos sensoriales (lista concreta)
No uses porcentajes. Evalúa esta lista y reporta qué falta hoy.

| Hito | Visual | Háptico | Sonido | Estado hoy |
| :--- | :--- | :--- | :--- | :--- |
| Guardar venta/cobro | `ExitoVenta` | `vibrarOk` + `LongPress` | `sonidoLogro` (`ticket.mp3`) | Completo |
| Error de validación / dato faltante | Mensaje en el formulario | `vibrarError` al pulsar «Guardar» inválido; también en contraseña incorrecta y fallo de exportación | No hay | Completo |
| Exportación terminada (xlsx, csv, pdf) | Selector de compartir / `Toast` de error | `vibrarOk`; `vibrarError` si falla | `sonidoExportOk` (`export_ok.ogg`) | Completo |
| Tasa confirmada (cambio manual) | Cambio visible de tasa | `vibrarOk` | No hay | Completo (sin sonido a propósito) |
| Meta del día cumplida | `Toast` una vez al día | `vibrarOk` | No hay | Completo (sin sonido a propósito) |
| Acción destructiva confirmada / borrado | Diálogo de confirmación | `vibrarOk` | No hay | Completo (sin sonido a propósito) |
| Undo / restaurar cobro o pedido | Botón «Deshacer» | `vibrarOk` | `sonidoDeshacer` (`undo.ogg`) | Completo |
| Anomalía de monto o tasa | Diálogo de confirmación | Ninguno | Ninguno | Decisión: solo visual |
| Scroll, foco, teclado, navegación | — | Ninguno | Ninguno | Correcto |

Propón como máximo 3–5 sonidos nuevos, solo donde la lista muestre un hueco. Para cada uno: nombre de archivo `.ogg` (o `.mp3` si se reutiliza `ticket.mp3`), duración objetivo, clave nueva en `Sonidos`, fila en `Ajustes.kt` y punto exacto donde se dispara.

Hoy no hay huecos de sonido en la lista. Los micro-sonidos nuevos solo se añaden con OK humano y un hueco real.

## Requisitos técnicos Android
1. **Preferencias:** `Sonidos` en `Sonido.kt` + `Demo.prefs` + filas en `Ajustes.kt`. **Cero DataStore.** Conserva `CLAVE_GENERAL`, `CLAVE_ENTRADA` y `CLAVE_VENTA` con su valor por defecto actual. Las claves nuevas entran en la copia de seguridad por estar en `Demo.prefs`.
2. **Sonidos existentes:** no migres, no borres y no cambies `sonidoLogro` (`MediaPlayer`, `ticket.mp3`) ni `SplashVendi`. `ticket.mp3` no se toca.
3. **Micro-sonidos nuevos:** primero evalúa reutilizar `Sonido.kt`. Solo propón `SoundPool` si es imprescindible, y espera OK humano antes de implementarlo. Si se aprueba, `SoundPool` se crea y se libera con `release()` (`DisposableEffect` o ViewModel), con `AudioAttributes.USAGE_ASSISTANCE_SONIFICATION` + `CONTENT_TYPE_SONIFICATION`.
4. **Recursos:** `.ogg` cortos (< 30 KB) en `res/raw/`. Ningún binario nuevo sin OK humano.
5. **Hápticos:** mantén `vibrarOk`/`vibrarError` (`Vibrator`, `USAGE_TOUCH`) y `HapticFeedbackType.LongPress` donde ya existe.
6. **Modo Demo:** mantén el aislamiento actual con `Demo.prefs`. **No** silencies el modo demo por defecto. Solo garantiza que las preferencias demo no contaminan las reales ni al revés.
7. **Prohibiciones Clay Tech:** cero dependencias externas nuevas. Cero `blur`, `BlendMode.DstIn` ni `rememberInfiniteTransition`.

## Intocables de Vendí
- Modo Demostración aislado (preferencias y base en memoria; sin cambios de conducta).
- Métricas internas de depuración ocultas en UI.
- Snapshot congelado de tasa en `.xlsx` intacto.
- Override manual de tarjeta intacto.
- Animaciones estables de apertura/cierre de ventas intactas.
- `ticket.mp3`, su duración (`DURACION_MS = 1593`), `sonidoLogro` y `SplashVendi` intactos.

## Protocolo de auditoría (Fase 0 solo lectura)
1. Lee y busca con `rg` por nombres reales de archivo y clase:
   `rg "Sonidos|sonidoLogro|vibrarOk|vibrarError|HapticFeedbackType|LocalHapticFeedback|performHapticFeedback|SoundPool|MediaPlayer|ToneGenerator|AudioManager|ringerMode|Demo\\.prefs" app/src/main/java/com/minegociobelleza/Sonido.kt app/src/main/java/com/minegociobelleza/Exito.kt app/src/main/java/com/minegociobelleza/SplashVendi.kt app/src/main/java/com/minegociobelleza/Ajustes.kt app/src/main/java/com/minegociobelleza/Cobros.kt app/src/main/java/com/minegociobelleza/Export.kt app/src/main/java/com/minegociobelleza/VentasTab.kt app/src/main/java/com/minegociobelleza/Pedidos.kt app/src/main/java/com/minegociobelleza/Demo.kt app/src/main/java/com/minegociobelleza/Backup.kt app/src/main/java/com/minegociobelleza/MainActivity.kt`
2. Revisa también `app/src/main/res/raw/` para inventariar los recursos de audio actuales.
3. Localiza los flujos clave: inicio, venta/cobro, tasa, exportación `.xlsx`, borrado/deshacer, modo demo.
4. Construye la matriz: `Hito | Pantalla/Flujo | Visual | Háptico | Sonido | Estado | Veredicto`.
5. Reporta huecos y sobre-sonorización (si existe) contra la lista concreta de hitos.
6. Propón máximo 3–5 sonidos nuevos, con archivo, duración, clave, fila en Ajustes y punto de disparo.
7. No edites archivos, no compiles y no instales nada en Fase 0.

## Criterios de aceptación al implementar
- Interruptor del sonido nuevo en `Sonidos` + `Demo.prefs`, con fila en `Ajustes.kt`; el interruptor general manda.
- Conducta demo explícita: sin cambios en el aislamiento actual; demo y real no se contaminan.
- Preferencias existentes (`sonidos`, `sonido_entrada`, `sonido_venta`) conservan su valor y su defecto.
- La copia de seguridad de `Backup.kt` incluye las claves nuevas (por estar en `Demo.prefs`).
- 0 sonidos en scroll, teclado y navegación ordinaria.
- `sonidoLogro`, `ticket.mp3` y `SplashVendi` sin cambios.
- Sin dependencias nuevas ni binarios externos sin OK humano.
- `./gradlew assembleDebug` en verde.
- Pruebas de `Sonidos` y de aislamiento del modo demo (`DemoTest`) en verde.

## Cuándo detenerse y pedir OK
- Cualquier cambio en `sonidoLogro`, `SplashVendi`, `ticket.mp3` o en las claves de sonido existentes.
- Probar la vibración o el sonido en un teléfono real: la compilación no verifica el resultado sensorial.
- La anomalía de monto y tasa se dejó solo visual para no confundir su aviso con un error de guardado.
- Cualquier Sonido nuevo con archivo binario (`.ogg`/`.mp3`).
- Uso de `SoundPool` o de un tipo de `HapticFeedbackType` distinto de `LongPress`.
- Cualquier cambio en `Demo.kt`, en el modo demo o en el esquema de `Backup.kt`.
