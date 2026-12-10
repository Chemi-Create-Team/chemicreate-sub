# Jacketed pipe removal (0.45.0)

The jacketed pipe duplicated the fluid heat exchanger, so it is removed.

- Removed blocks `jacketed_pipe` / `jacketed_pipe_controller`, `JacketedPipeItem`, `ExchangerStructure.Kind.JACKET`, its sound, advancement, Ponder scene, recipe, loot, tags, lang keys and lesson pages.
- `ThermalEquipment`: every exchanger is now tube-and-shell, so the jacket-only flow/area/condensate branches are gone; SHELL and REACTOR behave as before.
- `cryogenic_cold_box_drive` and `cryogenic_regenerator` now take a fluid heat exchanger instead.
- Generator sources edited to match (not run).
- Jacketed pipes placed in existing worlds disappear on load.
- Gametests: 679 required tests pass (the jacket-only assembly test was deleted).
