# Gas tank container: gas-liquid separator textures (0.52.17)

- `tools/generate_gas_tank_container.py`: the gas tank's shell and particle now use `ammonia_separator/shell` and its dished
  heads `ammonia_separator/cap` (were the stainless tank's side and top). Only the gas tank models were regenerated (`assets()`);
  geometry is unchanged and the high-pressure separator keeps its own textures.
- Checked in game by placing `ponder/plant/gas_tank_container.nbt`.

## 0.52.18: stripes along the tank

- The models run along Z; the flat east/west shell faces mapped the sheet's vertical across the tank while the up/down and
  slanted faces mapped it along. `box()` now turns the east/west shell faces a quarter (`rotation: 90`, UV over y/z), so every
  face's stripes run along the tank: lengthwise on horizontal tanks, vertical on upright ones. Checked in game.
