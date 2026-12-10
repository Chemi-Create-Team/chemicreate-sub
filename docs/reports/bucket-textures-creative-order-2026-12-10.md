# Bucket textures and creative tab order (0.46.1)

## Bucket textures
Thirteen buckets were drawn with a separate, smaller tilted sprite instead of the vanilla bucket: ammonium_chloride_liquor, btx, ft_offgas, leaded_gasoline, methanol, molten_paraffin, molten_salt, molten_sodium, purified_syngas, synthetic_crude_oil, synthetic_gasoline, synthetic_naphtha, tetraethyl_lead. They are redrawn with `generate_world_liquids.bucket_image` (the vanilla bucket, water shading in the fluid colour). `generate_fertilizer_assets.bucket`, which `generate_synthesis_assets` also uses, now calls `bucket_image`, so regenerating keeps them vanilla.
Left as designed: sealed gas buckets, the dark alloy bucket for melts, and the stainless bucket for acids.

## Creative tab
- Equipment groups by role: pipework, control and safety, storage, vessels and reactors, separation (with the clarifier parts), heat transfer, machinery, electrochemistry and power, agriculture.
- Items that were not listed and fell to the end are now in their groups: cassiterite ores, cassiterite, crushed raw tin, tin ingot, flocculant, tailings mud, iodine, enamelled copper wire, high-voltage conductor and cable, steam gasifier, transmission tower, and the clarifier parts.
- Materials put solids first and buckets last. Liquid buckets are sorted by family (acids, aqueous streams, organics, melts), then gas buckets by id.
- `SectionedCreativeTab` starts a new row at each group change.
- Atomics anchor `cooling_fan_shroud` (no item) changed to `shrouded_cooling_fan`.

Checked in the client (creative tab top, middle and bottom); 678 gametests pass.
