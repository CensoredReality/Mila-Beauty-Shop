# AGENTS.md — Bootstrap y Router Dinámico de Skills

## 1. Activación al inicio de cada sesión
- Al empezar una sesión o recibir la primera tarea, NO esperes a que el usuario invoque `/skill:...`.
- Descubre las skills instaladas listando `.agents/skills/` y `~/.agents/skills/` (o usando `/skills list` si está disponible) y leyendo `name` y `description` de cada `SKILL.md`.
- Al inicio de cada sesión, lista/verifica las skills disponibles en `.agents/skills/` y usa la que corresponda según el Router; si una no existe, dilo y usa la disponible más cercana.
- Usa siempre `using-superpowers` como flujo base y `karpathy-guidelines` como regla transversal si están instaladas.
- No cargues todas las skills a la vez: activa solo la relevante a la tarea.
- Si una skill del Router no está instalada, dilo y propón alternativa con las instaladas; no inventes rutas ni nombres.
- Puedes usar `find-skills` para buscar skills que falten, pero NUNCA instales nada sin confirmación explícita del usuario.

## 2. Descubrimiento dinámico (obligatorio)
- Antes de resolver una tarea, cruza las palabras clave de la petición con los `name` y `description` de las skills instaladas.
- Cualquier skill nueva añadida a `.agents/skills/` debe incorporarse automáticamente al enrutamiento por su `description`, sin necesidad de editar este archivo.
- Si ninguna skill encaja, usa `find-skills` solo para proponer hasta 3 candidatas; NUNCA instales nada sin confirmación explícita del usuario.

## 3. Adaptación a Freebuff
- Freebuff NO tiene subagentes ni worktrees automáticos.
- Prohibido usar `subagent-driven-development`, `dispatching-parallel-agents` y `using-git-worktrees`.
- Usa `executing-plans` en línea, lote por lote.
- Flujo para tareas medianas o de riesgo: `brainstorming` → `writing-plans` → `executing-plans` → `verification-before-completion`.
- Para Quick Wins de bajo riesgo, permite ejecución directa acotada tras plan de 1 línea.

## 4. Karpathy Guidelines (reglas senior obligatorias)
- Piensa antes de codificar: declara supuestos y pregunta si hay ambigüedad.
- Simplicidad primero: cero abstracciones, capas o dependencias especulativas.
- Cambios quirúrgicos: toca solo archivos necesarios; no reformatees ni borres código ajeno.
- Ejecución orientada a objetivo: define criterios verificables y compruébalos antes de declarar terminado.

## 5. Protocolo de ahorro de cupo
- Fase 0 siempre en solo lectura: búsqueda dirigida (`rg`/`find`), sin editar ni compilar.
- Antes de editar: plan corto por lotes (rutas exactas, 1 línea por archivo) y esperar OK.
- Un lote por bloque; compilar (`./gradlew assembleDebug` o wrapper del repo) y revisar `git diff` antes de continuar.
- Si falla compilación tras 1 corrección dirigida: revertir solo los archivos del lote y reportar error exacto.
- Si una tarea requiere refactor masivo, dependencia nueva, migración de esquema o recurso binario externo: detente y pide confirmación.

## 6. Router rápido de referencia (extensible, NO cerrado)
Usa esta tabla como atajo cuando coincidan las palabras clave, pero complementa siempre con el descubrimiento dinámico de la sección 2:
- Heurísticas UX / Nielsen / Norman / leyes UX → `nielsen-heuristics-audit`, `don-norman-principles-audit`, `ux-laws-reviewer` (solo lectura) — no instaladas en este repo (opcionales); si faltan, usar las disponibles más cercanas (`better-interface`, `better-accessibility`).
- Diseño visual / estética / consolidación → `better-interface`; layout → `better-layout`; tipografía → `better-typography`; color → `better-colors`; accesibilidad/WCAG → `better-accessibility`, `wcag-accessibility-audit` (no instalada — opcional).
- Viewport / responsive → `viewport-audit` (solo lectura + breakpoints; prohibido fijar anchos como layout).
- Rendimiento Compose → `compose-performance-skills` (no instalada — opcional); disponibles en el repo: `auditing-compose-performance`, `debugging-recompositions`, etc.
- Datos/persistencia → `android-room` (no instalada — opcional) + `test-driven-development` si aplica lógica.
- Sonido/háptico/feedback sensorial → `vendi-sound-haptic-audit`.
- Seguridad/permisos/privacidad → `security-audit android` (no instalada — opcional) o skill móvil ligera instalada.
- Cierre/verificación → `verification-before-completion` + revisión propia.
- Depuración → `systematic-debugging`.
- Función nueva o refactor mediano → `brainstorming` → `writing-plans` → `executing-plans`.

## 7. Reglas del Router
- No ejecutes más de 1–2 skills por turno salvo secuencia del mismo lote.
- Si una skill nueva aparece en `.agents/skills/`, inclúyela automáticamente por su descripción.
- No uses skills de diseño para tocar lógica de negocio ni skills de datos para rediseñar UI.
- Cualquier hallazgo estético subjetivo se presenta como decisión humana, no se impone.
