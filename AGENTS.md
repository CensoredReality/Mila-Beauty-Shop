# Instrucciones para el agente

## Inicio de cada sesión

- Antes de responder o hacer cualquier otra cosa, lee la skill `using-superpowers`
  (`.agents/skills/using-superpowers/SKILL.md`) y sigue su flujo.
- Si la skill no está instalada en la carpeta del proyecto, instálala con:

  ```
  npx -y skills@latest add obra/superpowers --agent universal --skill using-superpowers --yes --copy
  ```

- Aplica las demás skills de `obra/superpowers` (por ejemplo `brainstorming`,
  `systematic-debugging`, `test-driven-development`, `verification-before-completion`)
  cuando correspondan a la tarea.
