package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ForcedDraftCoolerBlock;
import net.createkombinat.block.ForcedDraftCoolerPartBlock;
import net.createkombinat.block.entity.ForcedDraftCoolerBlockEntity;
import net.createkombinat.block.entity.ForcedDraftCoolerPortBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEForcedDraftCooler {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<ForcedDraftCoolerBlock> COOLER = BLOCKS.registerBlock("forced_draft_cooler", ForcedDraftCoolerBlock::new, properties());
    public static final DeferredBlock<ForcedDraftCoolerPartBlock> PART = BLOCKS.registerBlock("forced_draft_cooler_part", ForcedDraftCoolerPartBlock::new, properties());
    public static final Supplier<BlockEntityType<ForcedDraftCoolerBlockEntity>> ENTITY = TYPES.register("forced_draft_cooler",
        () -> BlockEntityType.Builder.of(ForcedDraftCoolerBlockEntity::new, COOLER.get()).build(null));
    public static final Supplier<BlockEntityType<ForcedDraftCoolerPortBlockEntity>> PORT_ENTITY = TYPES.register("forced_draft_cooler_port",
        () -> BlockEntityType.Builder.of(ForcedDraftCoolerPortBlockEntity::new, PART.get()).build(null));

    private CEForcedDraftCooler() { }
    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().dynamicShape().forceSolidOn().noLootTable().pushReaction(PushReaction.BLOCK);
    }
    public static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(COOLER);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) ->
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PORT_ENTITY.get(), ForcedDraftCoolerPortBlockEntity::port));
    }
}
