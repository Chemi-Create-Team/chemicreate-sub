# Gas tank container: stainless tank textures (0.52.13)

- `tools/generate_gas_tank_container.py`: when BLOCK is `gas_tank_container`, the models take the stainless tank's
  `tank/ammonia_separator` (shell, particle) and `tank/ammonia_separator_top` (dished heads) instead of `gas_tank_container/shell|head`.
- Regenerated only the gas tank models with `tank.assets()`; geometry and UVs are unchanged.
- The high-pressure separator still wears `textures/block/gas_tank_container/`.
- Checked in game by placing `ponder/plant/gas_tank_container.nbt`.
