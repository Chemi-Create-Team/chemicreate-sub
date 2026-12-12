# Gas tank container and high-pressure separator: end fill, head ports, length limit, shared texture (0.52.0)

## Change
- `GasTankContainerItem.fillLayer` works along any run axis: a block placed onto either end of a wider tank (top/bottom of an upright one, the ends of a lying one) fills the whole section. The section corner is found from the neighbouring tank cells, not from the controller position. No fill once the tank is at its length limit.
- Length limit: `getMaxLength` = 3 × width along the run (1×1: 3, 2×2: 6, 3×3: 9, 4×4: 12, 5×5: 15).
- No pipe connects to a dished head: `GasTankContainerBlockEntity.onHead(side)` (run-axis face of a block with BOTTOM/TOP set) returns no capability, for the gas tank and the separator.
  - Gas tank drain: underside of the bottom row when lying (as before); the sides of the bottom layer when upright.
  - Upright separator: steam out of the top layer's sides, water out of the bottom layer's sides, inlet on the sides of the layers between. Lying separator unchanged apart from the heads.
- The separator models use the gas tank's textures; textures/block/high_pressure_separator/ deleted. `generate_gas_tank_container.py` has a `TEXTURES` folder setting; `generate_high_pressure_separator.py` only writes models, block state, loot and its Ponder scene.
- Guide texts (gas tank step_1/step_2, separator step_1/step_2, en/ja/zh) edited by hand.

## Checks
- `runGameTestServer`: all 671 required tests pass, including new tests for the 1×1 length limit and head ports, the end-slice fill on a lying 2×2, and the upright separator's side ports and heads.
