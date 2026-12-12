# Gas-liquid separator (ammonia_separator) drum 24 px across (0.52.4)

- `tools/generate_ammonia_separator.py`: shell octagon radius 7 → 12 (`SHELL`), so the drum is 24 px across and reaches 4 px past its block on each side. Frame bands follow at radius 13, head steps scale with the shell (≈9.4 and ≈6.9), the top nozzles and the front sight glass sit just outside the new flat sides.
- `AmmoniaSeparatorRenderer`: the liquid in the sight glass moved out with the glass (z −4.875..−4.125 px).
- Models regenerated with the texture step skipped (its textures are unchanged); the tank textures the generator deletes were restored.
- Checked in game: single drum and stacks of 2 and 3.
