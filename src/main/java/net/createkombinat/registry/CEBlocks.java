package net.createkombinat.registry;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.LargeFlywheelBlock;
import net.createkombinat.block.TankCasingBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public class CEBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);

    public static final DeferredBlock<TankCasingBlock> TANK_CASING = BLOCKS.registerBlock(
        "tank_casing",
        TankCasingBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).sound(SoundType.NETHERITE_BLOCK)
    );

    public static final DeferredBlock<LargeFlywheelBlock> LARGE_FLYWHEEL = registerLargeFlywheel("large_flywheel");

    private static DeferredBlock<LargeFlywheelBlock> registerLargeFlywheel(String name) {
        return BLOCKS.registerBlock(
            name,
            LargeFlywheelBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()
        );
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
