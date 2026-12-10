# Stirred tank impeller: pitched-paddle blades (0.42.3)

Request: make the impeller look like the user's photo of a stirred tank's inside (two four-blade pitched-paddle impellers on one shaft,
each blade a flat plate bolted to an arm out of a clamp collar).

- `tools/generate_lidded_vessel.py`: `pitched_impeller(y, shaft)` replaces the disk turbine (`impeller_parts`, removed). Four blades
  8 x 4 x 1 px reaching 11 px from the axis (22 px across, about half the 40 px bore), each tilted 45 degrees about its arm with the
  signs chosen so the four are 90-degree copies of one another; a 4 px collar with a clamp ring and four 2 px arms.
  Writes `reactor_impeller` (item, shaft 2..14), `reactor_impeller_wide` (lower impeller at 14 px with the shaft up to the next block)
  and the new `reactor_impeller_blades` (no shaft). Run `python3 -c "import generate_lidded_vessel as g; g.internals()"` in tools/.
- `LiddedVesselRenderer`: a second set of blades on the turning shaft at min(height*16 - 8, 29) px (24 px in a 2-high tank, 29 px in 3).
- Checked in game in a 3-high tank with a stirrer (spectator camera inside the bore; temporary code, reverted). Gametests rerun.
