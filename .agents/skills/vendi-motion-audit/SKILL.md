---
name: vendi-motion-audit
description: Audita y diseña las animaciones y transiciones (motion UI) de la app Android "Vendí" (Kotlin + Jetpack Compose + Room + SharedPreferences, offline-first). Úsala cuando pidan «auditar animaciones», «transiciones», «motion UI», «micro-animaciones», «jank», «percepción de velocidad» o «pulir animaciones». Detecta transiciones faltantes o innecesarias, protege las estables existentes y mantiene el estilo sobrio "Clay Tech" sin dependencias externas.
---

# Vendí Motion Audit

## Principio rector
En una app de ventas/cobros, el movimiento es **funcional y quirúrgico**:
- Debe explicar un cambio de estado, jerarquía o continuidad espacial.
- Debe sentirse rápido y físico (120–260 ms; la app usa `tween` con `FastOutSlowInEasing`).
- Prohibido animar decorativamente, retrasar acciones críticas o añadir trabajo por frame.
- **Reutilizar `VendiMotion`** (`Theme.kt`). No inventar duraciones ni curvas nuevas. Si ninguna constante sirve, propónlo y espera OK.
- **0 `rememberInfiniteTransition` nuevas.** La única que existe es `RadarCircular` (`TraspasoUI.kt:108`); es una decisión humana existente y no se toca.
- Cero `blur`, `BlendMode.DstIn` o sombras pesadas.
- Esta skill no toca sonido ni háptico: eso es de `vendi-sound-haptic-audit`. El caso «Día a día» en Ventas (ventas del día dentro de un solo `item` perezoso) es rendimiento, no motion.

## Estado actual (verificado)
Esto ya existe. La auditoría parte de aquí y **no** lo sustituye.

| Archivo | Qué existe hoy |
| :--- | :--- |
| `Theme.kt` | `object VendiMotion`: `FAST_MS = 160`, `PRESS_MS = 120`, `TAB_MS = 180`, `THEME_MS = 220`, `ENTER_MS = 260`, `EXIT_MS = 180`, `easing = FastOutSlowInEasing`. Transición de colores de tema con `updateTransition` y `tween(VendiMotion.THEME_MS)`. |
| `Exito.kt` | `ExitoVenta`: `DURACION_MS = 1593` sincronizado con `ticket.mp3`; `tiempo.animateTo(...)` lineal; el velo oscuro entra con `tween(VendiMotion.ENTER_MS)`. Intocable salvo OK explícito. |
| `VentasTab.kt` | `AnimatedVisibility` con `expandVertically`/`shrinkVertically` + fade (`ENTER_MS`/`EXIT_MS`) al expandir un día en la lista «Día a día». |
| `InfoNegocio.kt` | `AnimatedVisibility` con `expandVertically`/`shrinkVertically` + fade (`FAST_MS`/`EXIT_MS`). |
| `UIComponents.kt` | `pressFeedback` con `graphicsLayer`; `SegmentedPillBar` con `animateFloatAsState`/`animateColorAsState` (`TAB_MS`, `THEME_MS`) y `graphicsLayer { translationX }`. |
| `MainActivity.kt` | Barra lateral de navegación con `Crossfade` (`height(64.dp).width(56.dp)`) y animación de press del título; botón de nueva venta con `graphicsLayer`. |
| `BackupUI.kt` | Botón de copia de seguridad con `animateFloatAsState` de press y `graphicsLayer`. |
| `TraspasoUI.kt` | `RadarCircular` con `rememberInfiniteTransition` (pulso 1800 ms, giro 4500 ms). Decisión existente; no se cambia. |
| `Exito.kt`, `SplashVendi.kt` | `graphicsLayer` para escalas y transiciones de entrada. Intocables. |

Reglas de nombres reales:
- «Venta borrada + Deshacer» y «Pedido borrado» son `AlertDialog`, no banners ni snackbars.
- Los periodos de Inicio son **Semana** y **Mes** (no hay Año).
- La navegación principal es una barra lateral con `Crossfade` (`MainActivity.kt`), no una barra inferior.

## Hitos y flujos a auditar
Evaluar al menos:
1. Navegación principal entre Inicio / Ventas / Cálculo / Alarmas / Tarjetas (barra lateral y `Crossfade`) y apertura de Ajustes.
2. Apertura/cierre de diálogos (tasa, confirmación de borrado, exportación) y hojas modales (`VendiSheet`).
3. Cambio de periodo en Inicio (Semana / Mes) y diálogos de detalle: transición de cifras sin saltos de ancho (`tnum`).
4. Aparición/desaparición de avisos: `AlertDialog` «Venta borrada + Deshacer», «Pedido borrado + Deshacer», banner de cobro repetido, aviso de tasa.
5. Estados de carga / vacío / error y transición de lista vacía a lista con datos.
6. Expansión/colapso o preview en pantalla de Tarjetas.
7. Feedback visual en validación de formularios (borde/mensaje de error).
8. `ExitoVenta` y transición de salida posterior.
9. Inserción/borrado/undo en listas (`LazyColumn`): evitar saltos o desplazamientos bruscos.

## Reglas técnicas (Compose BOM 2025.09.00)
1. Preferir `graphicsLayer { ... }` (lambda) o `Modifier.offset`/`scale`/`alpha` para no recomponer por frame.
2. **Permitido** `expandVertically`/`shrinkVertically` donde ya existe (`VentasTab.kt`, `InfoNegocio.kt`). Prohibido animar `width`/`height`/`padding` en casos nuevos sin justificación y OK humano.
3. Usar `AnimatedVisibility` / `AnimatedContent` con `tween` sobrio de `VendiMotion` (120–260 ms).
4. Animaciones críticas (guardar, confirmar, borrar): feedback inmediato; nunca bloquear la acción esperando una animación larga.
5. **Escala de animación del sistema:** Compose ya la respeta en `tween`, `animate*AsState`, `AnimatedVisibility` y `Animatable`. Solo audita `delay` manuales dentro de animaciones. Excepción documentada: con escala 0, `ExitoVenta` salta al final y se rompe la sincronía con `ticket.mp3`; no se «corrige».
6. Accesibilidad: no depender solo de la animación para comunicar estado (texto, vibración o sonido acompañan).
7. Cero dependencias externas nuevas. Cero cambios en `Sonidos`, `Demo.prefs`, `Backup.kt` salvo que sea imprescindible y con OK.

## Intocables de Vendí
- `ExitoVenta` (`DURACION_MS = 1593`, sincronía con `ticket.mp3`).
- `RadarCircular` (`TraspasoUI.kt:108`), decisión humana existente.
- Animaciones estables existentes de apertura/cierre de ventas.
- Constantes de `VendiMotion` y componentes compartidos (`pressFeedback`, barra de pestañas) sin OK.
- Aislamiento de Modo Demostración (`Demo.prefs`).
- Snapshot congelado de tasa en `.xlsx`, override manual de tarjeta.
- `ticket.mp3`, `SplashVendi`, `sonidoLogro`, `vibrarOk`, `vibrarError`.

## Protocolo Fase 0 (solo lectura)
1. `rg` en `app/src/main/java/com/minegociobelleza/` por APIs de animación (`animate*AsState`, `AnimatedVisibility`, `AnimatedContent`, `Crossfade`, `updateTransition`, `tween`, `spring`, `graphicsLayer`, `rememberInfiniteTransition`, `MotionDurationScale`, `ANIMATOR_DURATION_SCALE`, `delay`) y por `VendiMotion`/`ExitoVenta`/`DURACION_MS`.
2. Localizar transiciones actuales en navegación, diálogos, periodos, avisos, estados vacíos, Tarjetas y listas.
3. Construir matriz: `Hito/Flujo | Archivo/Pantalla | Motion actual | Problema o hueco | Veredicto`.
4. Reportar: trabajo por frame, animaciones decorativas o infinitas, `delay` manuales, ausencias donde el cambio de estado se siente brusco.
   Jank real **no se puede medir** en Fase 0: usa criterios revisables en código (`graphicsLayer`/`offset`/`alpha`, cero recomposición por frame) y deja la medición en dispositivo para después.
5. Proponer máximo 3–5 mejoras de motion (sin código aún), indicando archivo, API Compose sugerida, constante de `VendiMotion` a usar y riesgo.
6. No editar archivos ni compilar en Fase 0.

## Criterios de aceptación al implementar
- 0 `rememberInfiniteTransition` nuevas; `RadarCircular` sin cambios. 0 `blur`/`BlendMode.DstIn`/sombras pesadas.
- `ExitoVenta` y sus 1593 ms intactos.
- Animaciones estables existentes sin cambios no aprobados.
- Duraciones y curvas salen de `VendiMotion`; sin números mágicos nuevos.
- `./gradlew assembleDebug` y `DemoTest` en verde.
- Cero dependencias nuevas y cero cambios fuera de los archivos del lote.
- `delay` manuales dentro de animaciones revisados; la escala del sistema queda documentada, no duplicada.

## Cuándo detenerse y pedir OK
- Cualquier cambio en `ExitoVenta`, `DURACION_MS`, `ticket.mp3` o `SplashVendi`.
- Cualquier cambio en las constantes de `VendiMotion` o en componentes compartidos (`pressFeedback`, barra de pestañas, `SegmentedPillBar`).
- Cualquier cambio en `RadarCircular` o en su animación infinita.
- Reemplazo de animaciones estables existentes de apertura/cierre de ventas.
- Uso de `spring` o de un tipo de `HapticFeedbackType` distinto de `LongPress`.
- Introducción de librerías de animación externas o binarios.
- Cambios que afecten `Demo.prefs`, Room o exportación `.xlsx`.
