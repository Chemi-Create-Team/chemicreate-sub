# Gas tank container texture from the user's sheet (0.52.1)

- textures/block/gas_tank_container/shell.png and head.png replaced with the user's sheet, resampled to 32 × 32 (each texel the median of a 3 × 3 sample) so the half-pixel border bands of the sheet survive. The high-pressure separator shares these textures.
- `tools/generate_gas_tank_container.py` no longer draws textures (they are hand-supplied now).
- The head now has a pattern, so on an end face the slanted plates' faces sit 0.01 px behind the flat bars' faces; where the two overlap the bars show instead of flickering.
- Checked in game: 1×1 to 5×5 tanks lying and upright.
