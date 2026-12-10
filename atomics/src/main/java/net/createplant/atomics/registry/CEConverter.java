package net.createplant.atomics.registry;

import net.createplant.CreatePlant;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Refractory bricks and the compacted steel slabs that feed the rolling mill. */
public final class CEConverter {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreatePlant.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreatePlant.MOD_ID);

    public static final DeferredBlock<net.minecraft.world.level.block.Block> REFRACTORY_BRICKS = BLOCKS.registerSimpleBlock(
        "zirconia_refractory_bricks", BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_BRICKS)
            .strength(4, 12).sound(SoundType.DEEPSLATE_BRICKS));
    public static final DeferredItem<BlockItem> REFRACTORY_BRICKS_ITEM = ITEMS.registerSimpleBlockItem(REFRACTORY_BRICKS);
    public static final DeferredBlock<net.minecraft.world.level.block.Block> SILICA_BRICKS = BLOCKS.registerSimpleBlock(
        "silica_refractory_bricks", BlockBehaviour.Properties.ofFullCopy(Blocks.BRICKS).strength(4, 12));
    public static final DeferredItem<BlockItem> SILICA_BRICKS_ITEM = ITEMS.registerSimpleBlockItem(SILICA_BRICKS);
    public static final DeferredItem<Item> CAST_STEEL_SLAB = ITEMS.registerSimpleItem("cast_steel_slab");
    public static final DeferredItem<Item> CAST_STAINLESS_STEEL_SLAB = ITEMS.registerSimpleItem("cast_stainless_steel_slab");

    private CEConverter() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}
