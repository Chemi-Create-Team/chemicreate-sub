package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ReciprocatingCompressorBlock;
import net.createkombinat.block.ReciprocatingCylinderBlock;
import net.createkombinat.block.ReciprocatingShaftBlock;
import net.createkombinat.block.entity.ReciprocatingCompressorBlockEntity;
import net.createkombinat.block.entity.ReciprocatingCylinderBlockEntity;
import net.createkombinat.block.entity.ReciprocatingShaftBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The reciprocating compressor: a central drive with built-in opposed cylinders and a shaft connection. */
public final class CEReciprocating {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<ReciprocatingCylinderBlock> CYLINDER = BLOCKS.registerBlock("reciprocating_cylinder", ReciprocatingCylinderBlock::new, properties());
    public static final DeferredBlock<ReciprocatingCompressorBlock> COMPRESSOR = BLOCKS.registerBlock("reciprocating_compressor", ReciprocatingCompressorBlock::new, properties());
    public static final DeferredBlock<ReciprocatingShaftBlock> SHAFT = BLOCKS.registerBlock("reciprocating_drive_shaft", ReciprocatingShaftBlock::new, properties());
    public static final Supplier<BlockEntityType<ReciprocatingCylinderBlockEntity>> CYLINDER_ENTITY = TYPES.register("reciprocating_cylinder",
        () -> BlockEntityType.Builder.of(ReciprocatingCylinderBlockEntity::new, CYLINDER.get()).build(null));
    public static final Supplier<BlockEntityType<ReciprocatingCompressorBlockEntity>> COMPRESSOR_ENTITY = TYPES.register("reciprocating_compressor",
        () -> BlockEntityType.Builder.of(ReciprocatingCompressorBlockEntity::new, COMPRESSOR.get()).build(null));
    public static final Supplier<BlockEntityType<ReciprocatingShaftBlockEntity>> SHAFT_ENTITY = TYPES.register("reciprocating_drive_shaft",
        () -> BlockEntityType.Builder.of(ReciprocatingShaftBlockEntity::new, SHAFT.get()).build(null));

    private CEReciprocating() { }

    private static BlockBehaviour.Properties properties() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK); }

    public static void register(IEventBus bus) {
        ITEMS.addAlias(CreateKombinat.location("reciprocating_cylinder"), COMPRESSOR.getId());
        ITEMS.registerSimpleBlockItem(COMPRESSOR);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener(ReciprocatingCylinderBlockEntity::registerCapabilities);
    }
}
