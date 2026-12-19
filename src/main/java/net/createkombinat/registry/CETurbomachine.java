package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CentrifugalTurbomachinePartBlock;
import net.createkombinat.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createkombinat.block.entity.CentrifugalTurbomachinePortBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The invisible cells and block entities of the centrifugal compressor and the expansion turbine; their centre blocks are {@link CEProcessBlocks#CENTRIFUGAL_COMPRESSOR} and {@link CEProcessBlocks#EXPANSION_TURBINE}. */
public final class CETurbomachine {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<CentrifugalTurbomachinePartBlock> COMPRESSOR_PART = BLOCKS.registerBlock("centrifugal_compressor_part", properties -> new CentrifugalTurbomachinePartBlock(properties, false), properties());
    public static final DeferredBlock<CentrifugalTurbomachinePartBlock> TURBINE_PART = BLOCKS.registerBlock("expansion_turbine_part", properties -> new CentrifugalTurbomachinePartBlock(properties, true), properties());
    public static final Supplier<BlockEntityType<CentrifugalTurbomachineBlockEntity>> CONTROLLER_ENTITY = TYPES.register("centrifugal_turbomachine",
        () -> BlockEntityType.Builder.of(CentrifugalTurbomachineBlockEntity::new, CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get(), CEProcessBlocks.EXPANSION_TURBINE.get()).build(null));
    public static final Supplier<BlockEntityType<CentrifugalTurbomachinePortBlockEntity>> PORT_ENTITY = TYPES.register("centrifugal_turbomachine_port",
        () -> BlockEntityType.Builder.of(CentrifugalTurbomachinePortBlockEntity::new, COMPRESSOR_PART.get(), TURBINE_PART.get()).build(null));

    static {
        // Old worlds: the part cells of the old centrifugal turbomachine become the compressor's. The cells of the old 3x3x3 machine in front of and behind its centre layer are removed when it loads; the old shaft cell's block entity type is gone and is skipped.
        BLOCKS.addAlias(CreateKombinat.location("centrifugal_turbomachine_part"), CreateKombinat.location("centrifugal_compressor_part"));
    }

    private CETurbomachine() { }

    public static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK);
    }

    public static ItemStack item(boolean expands) { return (expands ? CEProcessBlocks.EXPANSION_TURBINE : CEProcessBlocks.CENTRIFUGAL_COMPRESSOR).toStack(); }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PORT_ENTITY.get(), CentrifugalTurbomachinePortBlockEntity::port);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CONTROLLER_ENTITY.get(), CentrifugalTurbomachineBlockEntity::eye);
        });
    }
}
