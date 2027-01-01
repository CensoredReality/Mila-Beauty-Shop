# AGENTS.md — Vendí / Freebuff Bootstrap

## 1. Orden de carga al iniciar sesión
1. Carga primero `using-superpowers` y sigue su flujo de trabajo.
2. Aplica siempre `karpathy-guidelines` como regla transversal de comportamiento.
3. Si falta una capacidad concreta, puedes usar `find-skills` para buscar candidatas, pero NUNCA instales nada sin confirmación explícita del usuario.

Si `using-superpowers` no está en `.agents/skills/`, instálala con:

```
npx -y skills@latest add obra/superpowers --agent universal --skill using-superpowers --yes --copy
```

Otros skills de `obra/superpowers` (por ejemplo `brainstorming`, `systematic-debugging`, `test-driven-development`, `verification-before-completion`) se aplican cuando correspondan a la tarea.

## 2. Adaptación obligatoria a Freebuff
- Freebuff NO tiene subagentes ni worktrees automáticos.
- No uses `subagent-driven-development`, `dispatching-parallel-agents` ni `using-git-worktrees`.
- En su lugar usa `executing-plans` en línea, lote por lote.
- Para tareas medianas o de riesgo: `brainstorming` → `writing-plans` → `executing-plans` → `verification-before-completion`.

## 3. Karpathy Guidelines (reglas senior obligatorias)
- Piensa antes de codificar: declara supuestos y pregunta si hay ambigüedad.
- Simplicidad primero: no añadas abstracciones, capas ni dependencias especulativas.
- Cambios quirúrgicos: toca solo los archivos necesarios para la tarea; no reformatees ni borres código ajeno.
- Ejecución orientada a objetivo: define criterios verificables y compruébalos antes de declarar terminado.

## 4. Protocolo de ahorro de cupo
- Fase 0 siempre en solo lectura: búsqueda dirigida (`rg`/`find`), sin editar ni compilar.
- Antes de editar: entrega plan corto por lotes y espera OK.
- Un lote por sesión/bloque; compila (`./gradlew assembleDebug` o wrapper del repo) y revisa `git diff` antes de continuar.
- Si una tarea requiere refactor masivo, dependencia nueva o cambio de esquema, detente y pide confirmación.
