# Review fixes and content cleanup (0.46.0)

Follow-up to full-review-2026-12-10.md, per the owner's decisions.

## Fixes
- `PressureNetwork.flows`: the flow sign was taken after `drop=Math.abs(drop)`, so gas always moved A→B, even from low to high pressure. It now follows the upstream node.
- `ContinuousReactions.step`: capped at `MAX_SUBSTEPS` (20) sub-steps per call; the rest of the period is dropped (ponytail note).
- `PipeConnections`: a cut joint is forgotten when the block beside it stops being a pipe (NeighborNotifyEvent), so a pipe laid there later connects. Encasing keeps the cut.
- `ReactorMachineBlockEntity`: a stirred batch records the solid ingredients it took (`paid`, optional in the codec); breaking the vessel mid-batch drops them.
- Pressure-reducing valve: takes any fluid; one its body is not rated for wears it through `ContainmentWear` and bursts it (pipes and pumps already behaved this way). Goggles show the wear warning.
- Clarifier at 0 RPM: left as is (intended).

## Removed
- Item `glassy_slag` and its crushing recipe.
- Fluids `trimethyl_phosphite`, `crude_methylphosphonate`, `dimethyl_methylphosphonate` (an unfinished chain with no source), their recipes, advancements and Ponder scene.
- Buckets (fluids kept) of internal streams: `contaminated_gas`, `lead_exhaust`, `cold_nitric_oxide_mixture`, `cold_synthesis_mixture`, `cooled_hydrocracker_effluent`, `cooled_hydrotreater_effluent`, `cooled_olefins`, `molten_steel`. `PlantFluid.NO_BUCKET` lists them.

## Kept after checking (the earlier survey was wrong)
- `helium_recovery_feed`: produced by atomics `recover_geological_helium`, used by the gas centrifuge.
- `fluorine`: used by atomics uranium hexafluoride.
- Cassiterite: the only source of tin.
- Molybdenite: molybdenum is in the reaction tower, the corrosion-resistant bucket and the hydrotreating, hydrocracking and FT catalysts.

Gametests: 678 required tests pass.
