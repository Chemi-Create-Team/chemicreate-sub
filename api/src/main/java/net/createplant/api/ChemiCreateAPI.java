package net.createplant.api;

import net.minecraft.resources.ResourceLocation;

/** Entry point of the public API. Every quantity crossing it is SI: K, Pa, mol, J, W, m³, m³/s, kg/s. */
public final class ChemiCreateAPI {
    public static final String MOD_ID="create_refinery_n_reactors";

    private ChemiCreateAPI() { }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID,path); }
}
