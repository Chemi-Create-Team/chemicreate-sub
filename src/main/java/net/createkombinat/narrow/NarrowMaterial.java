package net.createkombinat.narrow;

import java.util.function.Supplier;
import net.createkombinat.transport.PipeMaterial;
import net.minecraft.world.item.Item;

enum NarrowMaterial {
    STEEL(PipeMaterial.STAINLESS, () -> NarrowRegistry.PIPE.get()),
    NICKEL(PipeMaterial.NICKEL_ALLOY, () -> NarrowRegistry.NICKEL_PIPE.get()),
    LINED(PipeMaterial.GLASS_LINED, () -> NarrowRegistry.LINED_PIPE.get());

    final PipeMaterial pipe;
    final Supplier<Item> item;

    NarrowMaterial(PipeMaterial pipe, Supplier<Item> item) {
        this.pipe = pipe;
        this.item = item;
    }
}
