# Gas tank container: shallower dished heads (0.52.14)

- `HEAD_PROFILE` is now `[(0, 1), (.5, .93), (1, .8)]` and the head depth `min(2 * width, ...)` (was a single 45° slant to 50 % at `4 * width`).
- `FLAT = True` in `tools/generate_gas_tank_container.py` gives a version without heads: the shell runs the full length and ends in
  flat octagonal faces textured `#head`. `octagon(..., end)` now takes a tuple of end faces.
- Head OBJs are written to `models/block/{BLOCK}/heads`. The high-pressure separator's existing OBJs were copied to
  `models/block/high_pressure_separator/heads` and its models repointed, so it keeps its old steep heads.
- Checked in game with both settings by placing `ponder/plant/gas_tank_container.nbt`.
