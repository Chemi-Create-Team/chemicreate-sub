package net.createplant.registry;

import java.util.function.Supplier;
import net.createplant.CreatePlant;
import net.createplant.block.CentrifugalTurbomachinePartBlock;
import net.createplant.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createplant.block.entity.CentrifugalTurbomachineEyeBlockEntity;
import net.createplant.block.entity.CentrifugalTurbomachineOutletBlockEntity;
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

/** The invisible cells and block entities of the centrifugal turbomachine; its centre block is {@link CEProcessBlocks#CENTRIFUGAL_TURBOMACHINE}. */
public final class CETurbomachine {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreatePlant.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreatePlant.MOD_ID);
    public static final DeferredBlock<CentrifugalTurbomachinePartBlock> PART = BLOCKS.registerBlock("centrifugal_turbomachine_part", CentrifugalTurbomachinePartBlock::new, properties());
    public static final Supplier<BlockEntityType<CentrifugalTurbomachineBlockEntity>> CONTROLLER_ENTITY = TYPES.register("centrifugal_turbomachine",
        () -> BlockEntityType.Builder.of(CentrifugalTurbomachineBlockEntity::new, CEProcessBlocks.CENTRIFUGAL_TURBOMACHINE.get()).build(null));
    public static final Supplier<BlockEntityType<CentrifugalTurbomachineEyeBlockEntity>> EYE_ENTITY = TYPES.register("centrifugal_turbomachine_eye",
        () -> BlockEntityType.Builder.of(CentrifugalTurbomachineEyeBlockEntity::new, PART.get()).build(null));
    public static final Supplier<BlockEntityType<CentrifugalTurbomachineOutletBlockEntity>> OUTLET_ENTITY = TYPES.register("centrifugal_turbomachine_outlet",
        () -> BlockEntityType.Builder.of(CentrifugalTurbomachineOutletBlockEntity::new, PART.get()).build(null));

    private CETurbomachine() { }

    public static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK);
    }

    public static ItemStack item() { return CEProcessBlocks.CENTRIFUGAL_TURBOMACHINE.toStack(); }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, EYE_ENTITY.get(), CentrifugalTurbomachineEyeBlockEntity::port);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, OUTLET_ENTITY.get(), CentrifugalTurbomachineOutletBlockEntity::port);
        });
    }
}
