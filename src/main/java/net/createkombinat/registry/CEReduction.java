package net.createkombinat.registry;

import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ReductionArmPointType;
import net.createkombinat.block.ReductionFurnaceBlock;
import net.createkombinat.block.entity.ReductionFurnaceBlockEntity;
import net.createkombinat.block.entity.ReductionPortBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEReduction {
    private static final DeferredRegister<ArmInteractionPointType> ARM_POINTS = DeferredRegister.create(CreateRegistries.ARM_INTERACTION_POINT_TYPE, CreateKombinat.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<ReductionFurnaceBlock> FURNACE = BLOCKS.registerBlock("reduction_furnace", ReductionFurnaceBlock::new, properties());
    public static final DeferredBlock<ReductionFurnaceBlock.Part> BARREL = BLOCKS.registerBlock("reduction_furnace_barrel",
        props -> new ReductionFurnaceBlock.Part(props, 1), properties().noLootTable());
    public static final DeferredBlock<ReductionFurnaceBlock.Part> REAR = BLOCKS.registerBlock("reduction_furnace_rear",
        props -> new ReductionFurnaceBlock.Part(props, 2), properties().noLootTable());
    public static final Supplier<BlockEntityType<ReductionFurnaceBlockEntity>> ENTITY = TYPES.register("reduction_furnace",
        () -> BlockEntityType.Builder.of(ReductionFurnaceBlockEntity::new, FURNACE.get()).build(null));

    public static final Supplier<BlockEntityType<ReductionPortBlockEntity>> PORT_ENTITY = TYPES.register("reduction_furnace_port",
        () -> BlockEntityType.Builder.of(ReductionPortBlockEntity::new, BARREL.get(), REAR.get()).build(null));

    private CEReduction() { }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().pushReaction(PushReaction.BLOCK);
    }

    public static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(FURNACE);
        ARM_POINTS.register("reduction_furnace", ReductionArmPointType::new);
        ARM_POINTS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), ReductionFurnaceBlockEntity::output);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PORT_ENTITY.get(), ReductionPortBlockEntity::port);
        });
    }
}
