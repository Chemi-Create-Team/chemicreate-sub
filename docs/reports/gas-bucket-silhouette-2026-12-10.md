# Gas buckets in the vanilla silhouette (0.46.2)

The eleven gas buckets drawn as sealed domes (air, ammonia, chlorine, ethylene, fluorine, hydrogen, nitric oxide, nitrogen dioxide, nitrogen, oxygen, propylene) now use the vanilla bucket like the other gas buckets. Chlorine, fluorine and nitrogen dioxide keep their real colours; the rest take the pale tint of their fluid colour.
`tools/generate_process_gas_buckets.py` draws them (`coloured_gas_buckets`, `listed_gas_buckets`), so regenerating keeps the silhouette. Only textures changed; models and items are unchanged.
