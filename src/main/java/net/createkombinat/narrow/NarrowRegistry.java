package net.createkombinat.narrow;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class NarrowRegistry {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);

    public static final DeferredBlock<NarrowBlock> BLOCK = BLOCKS.registerBlock("narrow_pipe", NarrowBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion().dynamicShape().noLootTable().pushReaction(PushReaction.BLOCK));
    public static final Supplier<Item> PIPE = ITEMS.register("narrow_pipe", () -> new NarrowItem(false));
    public static final Supplier<Item> TITANIUM_PIPE = ITEMS.register("titanium_narrow_pipe", () -> new NarrowItem(false, NarrowMaterial.TITANIUM));
    public static final Supplier<Item> GLASS_PIPE = ITEMS.register("glass_narrow_pipe", () -> new NarrowItem(false, NarrowMaterial.GLASS));
    public static final Supplier<Item> PUMP = ITEMS.register("narrow_pump", () -> new NarrowItem(true));
    public static final Supplier<BlockEntityType<NarrowBE>> ENTITY = TYPES.register("narrow_pipe",
        () -> BlockEntityType.Builder.of(NarrowBE::new, BLOCK.get()).build(null));

    private NarrowRegistry() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener(NarrowFlow::register);
    }
}
