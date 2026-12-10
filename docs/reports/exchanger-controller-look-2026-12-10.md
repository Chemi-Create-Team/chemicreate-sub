# Heat exchanger controller looks like its casing (0.44.2)

Request: remove the odd look where the fluid heat exchanger's controller shows as an iron block.

- `blockstates/heat_exchanger_controller.json` pointed every facing at `minecraft:block/iron_block` (x 270). It now uses the
  `fluid_heat_exchanger` model with the casing's rotations (y 90 for east/west), as `ExchangerControllerBlock`'s doc says ("looks and drops as a casing").
- `tools/generate_heat_exchangers.py` `assets()` writes the same (edited, not run); the unused `TURNS` constant is removed.
- Checked in game: a 4-long exchanger shows four identical casings. All 680 required gametests pass.
