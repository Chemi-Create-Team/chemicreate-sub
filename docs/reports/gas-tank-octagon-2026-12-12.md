# Gas tank container: frameless octagonal tank (0.51.0)

## Change
- The andesite-alloy container frame is gone; the block is now only the steel shell, a regular octagon (all eight sides equal, corner cut = side / sqrt 2) with a stepped dished head at each end, like the absorption tower's heads.
- Any square section 1×1 to 5×5 forms a tank at any length (Create's tank height limit). The fixed container sizes (1×1×2, 2×2×5, 3×3×7) and the "incomplete" state are gone for the gas tank.
- Tanks can lie along X or Z or stand upright (axis y). Placement follows the look direction (looking down = upright); placing against another gas tank continues its axis unless sneaking.
- On an upright tank, a block placed on top fills the whole layer of the same section (`GasTankContainerItem.fillLayer`), using one item per block outside creative, only when every cell of the layer is free.
- The high-pressure separator keeps its old behaviour, models and sizes: it now extends `HorizontalFluidTankBlock` directly with its own `size`/`cell` properties and fixed lengths.

## Files
- Java: `GasTankContainerBlock` (axis x/y/z, size 0..5, cell 0..24), `GasTankContainerBlockEntity`, `HorizontalFluidTankBlock` (`axisProperty()`, `axisOf()`), `HorizontalTankBlockEntity`, `HighPressureSeparatorBlock(Entity)`, new `item/GasTankContainerItem`, `CETransport`, `PlantPonderScenes`, `PlaytestPlant`, gametests.
- Assets from `tools/generate_gas_tank_container.py` (rewritten; no longer writes language files): 220 models (5 widths × cells × single/first/middle/last), block state, item model, `shell.png`/`head.png` (frame.png and casting.png deleted), Ponder scene (1×1 and 2×2 lying, 3×3 upright) and its catalog entry.
- Language: guide step_0/step_1 texts (en/ja/zh) edited by hand.

## Checks
- `runGameTestServer`: all required tests pass, including new tests for any-length forming, 25 distinct cells on an upright 5×5 and the layer fill on a 3×3.
- In-game views of 1×1×3, 2×2×4, 4×4×2 lying, 3×3×3, 5×5×2 upright and 1×1×1: octagon regular, no cracks between the flat and slanted sides or at the head.
