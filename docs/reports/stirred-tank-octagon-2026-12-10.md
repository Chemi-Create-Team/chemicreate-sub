# Stirred tank: octagonal shell and bore (0.42.0)

Request: the formed 3x3 stirred tank was square outside with a round bore; make both the outside and the inside octagonal.

## Design
- Regular octagons, flat faces on the tank's sides: shell apothem 24 px (the 3x3's edge), bore apothem 20 px (was the 20 px radius), so the
  wall is 4 px all round. The dished bottom keeps its radii, now as octagon apothems.
- Each flat face covers its middle cell and 1.94 px of each corner cell; each corner cell carries one diagonal face (19.9 px).
- Each of the eight faces is its own framed panel: `LiddedVesselCTBehaviour(..., facets=true)` joins the stirred tank's sides only up
  and down in a formed 3x3 (drive=true). Diagonal faces stretch the panel by 1.24.
- The ladder (on the corner cell along the hinge) moves to that corner's diagonal (`ladder_diagonal`).

## Changes
- `LiddedVesselBlock`: `SHELL_APOTHEM`, `octagonal(x, z)`; the bored cells' collision follows both octagons (corner cells open outside the
  diagonal); items and bodies are caught by the octagonal bore.
- `StirredTankBlock`: shade brightness 1 for drive=true cells (their cached shape is a full block; see the absorption tower's 0.41.3).
- `LiddedVesselInterior`: bore rings are octagons (eight points per quadrant: face middle, notch half and edge, 22.5 degree corner,
  diagonal middle; the notch shrinks on the small dish rings), texture seams follow the polygon; the roof (`boreRoof`, was `roundRoof`)
  runs from the bore to the shell octagon, so `LiddedVesselRenderer` no longer draws the square plate for a bored tank.
- `tools/generate_lidded_vessel.py`: `octagon_corners` (corner and diagonal-ladder models, blockstate parts for drive=true) and the
  octagonal `stirred_cap` texture. Run only `stirred_tank()` and `stirred_cap()` (`python3 -c "import generate_lidded_vessel as g; ..."` in tools/).
- Ponder/lang texts: "round bore"/丸い開口/圆形开口 -> octagonal in en/ja/zh and tools/data/ponder_lessons.json (edited by hand).
- Gametest `everyModuleKeepsSquareCornersWithoutHorizontalShafts` became `everyModuleHasOctagonalCornersWithoutHorizontalShafts`:
  the outer square corner is open and the diagonal wall crosses the corner cell.

## Checks
- Gametests 676/676.
- In game (temporary screenshot code in the sulfur cycle playtest, reverted): outside, ladder on the diagonal, octagonal water surface,
  lining and dish inside.
- The fertilizer playtest did not finish within 15 min (its SO2 tower stayed at "materials"); it was not run before this change either, so
  it is not known whether this is new.
