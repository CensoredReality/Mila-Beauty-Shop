# AGENTS.md — Freebuff Bootstrap + Router de Skills (Genérico)

## 1. Orden de carga al iniciar sesión
1. Carga primero `using-superpowers` y sigue su flujo de trabajo.
2. Aplica siempre `karpathy-guidelines` (o equivalente Karpathy instalado) como regla transversal.
3. No cargues todas las skills a la vez: usa el Router de la sección 5 y activa solo la relevante a la tarea.
4. Antes de invocar una skill, comprueba que existe con `/skills list`. Si no existe o el nombre difiere, indícalo y continúa sin inventarla.
5. Puedes usar `find-skills` para buscar skills que falten, pero NUNCA instales nada sin mi confirmación explícita.

## 2. Adaptación obligatoria a Freebuff
- Freebuff NO tiene subagentes ni worktrees automáticos.
- Prohibido usar: `subagent-driven-development`, `dispatching-parallel-agents`, `using-git-worktrees`.
- En su lugar usa `executing-plans` en línea, lote por lote.
- Flujo base para tareas medianas o de riesgo:
  `brainstorming` → `writing-plans` → `executing-plans` → `verification-before-completion`.
- Para Quick Wins de bajo riesgo, permite ejecución directa acotada tras plan de 1 línea.

## 3. Karpathy Guidelines (reglas senior obligatorias)
- Piensa antes de codificar: declara supuestos y pregunta si hay ambigüedad.
- Simplicidad primero: nada de abstracciones, capas ni dependencias especulativas.
- Cambios quirúrgicos: toca solo archivos necesarios; no reformatees ni borres código ajeno.
- Ejecución orientada a objetivo: define criterios verificables y compruébalos antes de declarar terminado.

## 4. Protocolo de ahorro de cupo
- Fase 0 siempre en solo lectura: búsqueda dirigida (`rg`/`find`), sin editar ni compilar.
- Antes de editar: plan corto por lotes (rutas exactas, 1 línea por archivo) y esperar mi OK.
- Un lote por bloque; compilar (`./gradlew assembleDebug` o wrapper del repo) y revisar `git diff` antes de continuar.
- Si falla compilación tras 1 corrección dirigida: revertir solo los archivos del lote y reportar error exacto.
- Si una tarea requiere refactor masivo, dependencia nueva, migración de esquema o recurso binario externo: detente y pide confirmación.

## 5. Router de Skills (genérico por tipo de tarea)

| Tipo de tarea | Skills a invocar (en orden) | Modo |
| :--- | :--- | :--- |
| Auditoría visual/UX de una pantalla | `nielsen-heuristics-audit` → `don-norman-principles-audit` → `ux-laws-reviewer` → `better-interface` | Solo lectura; consolidar informe priorizado |
| Reorganizar layout / jerarquía | `better-layout` → `better-interface` | Plan corto + OK antes de editar |
| Tipografía y consistencia de texto/números | `better-typography` | Edición acotada |
| Color y contraste claro/oscuro | `better-colors` | Edición acotada |
| Accesibilidad (foco, lectores de pantalla, táctil, WCAG) | `better-accessibility` → `wcag-accessibility-audit` | Solo lectura primero, luego lote |
| Responsive / adaptabilidad de viewport | `viewport-audit` | Solo lectura + propuesta de breakpoints; prohibido fijar anchos como layout |
| Rendimiento de UI / recomposiciones | `compose-performance-skills` | Plan corto; medir antes/después si es posible |
| Datos / persistencia / consultas / estado | `android-room` + `test-driven-development` (si aplica lógica) | Plan + OK; cero migración destructiva |
| Seguridad, permisos y privacidad | `security-audit android` (o skill móvil ligera instalada) | Solo lectura + advertencias |
| Localización / recursos de texto (opcional) | `translate-strings` | Solo cuando se pida explícitamente |
| Cierre de lote / verificación | `verification-before-completion` → `self-critique` | Obligatorio antes de declarar terminado |
| Depuración de fallo o test rojo | `systematic-debugging` | Solo lectura → hipótesis → fix dirigido |
| Función nueva o refactor mediano | `brainstorming` → `writing-plans` → `executing-plans` | Plan + OK por lote |
| Descubrir skill inexistente | `find-skills` | Propone máx. 3 candidatas; no instalar sin OK |

## 6. Reglas del Router
- No ejecutes más de 1–2 skills por turno salvo que formen una secuencia del mismo lote.
- Si una skill listada no está instalada: dilo, propón alternativa con las instaladas y espera instrucciones.
- No uses skills de diseño para tocar lógica de negocio ni skills de datos para rediseñar UI.
- Cualquier hallazgo estético subjetivo se presenta como decisión humana, no se impone.
