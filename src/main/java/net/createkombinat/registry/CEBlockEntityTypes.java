package net.createkombinat.registry;

import java.util.function.Supplier;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.TankCasingBlockEntity;
import net.createkombinat.block.entity.LargeFlywheelBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public class CEBlockEntityTypes {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);


    public static final Supplier<BlockEntityType<TankCasingBlockEntity>> TANK_CASING =
        BLOCK_ENTITIES.register("tank_casing", () -> BlockEntityType.Builder.of(
            TankCasingBlockEntity::new,
            CEBlocks.TANK_CASING.get()
        ).build(null));

    public static final Supplier<BlockEntityType<LargeFlywheelBlockEntity>> LARGE_FLYWHEEL =
        BLOCK_ENTITIES.register("large_flywheel", () -> BlockEntityType.Builder.of(
            LargeFlywheelBlockEntity::new,
            CEBlocks.largeFlywheelBlocks()
        ).build(null));

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}
