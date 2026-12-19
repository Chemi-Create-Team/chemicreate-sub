package net.createkombinat.registry;

import com.simibubi.create.content.decoration.encasing.CasingBlock;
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

    public static final DeferredBlock<CasingBlock> DIORITE_CASING = BLOCKS.registerBlock(
        "diorite_casing",
        CasingBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.DIORITE).sound(SoundType.METAL)
    );


    public static final DeferredBlock<net.minecraft.world.level.block.TransparentBlock> INDUSTRIAL_GLASS =
        BLOCKS.registerBlock("industrial_glass", net.minecraft.world.level.block.TransparentBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(2.0F).noOcclusion());

    // Behaves like gravel, with the dust colour of its dark grey texture.
    public static final DeferredBlock<net.minecraft.world.level.block.ColoredFallingBlock> TRIIRON_TETROXIDE_PILE = BLOCKS.registerBlock(
        "triiron_tetroxide_pile",
        p -> new net.minecraft.world.level.block.ColoredFallingBlock(new net.minecraft.util.ColorRGBA(0x1D1B1B), p),
        BlockBehaviour.Properties.ofFullCopy(Blocks.GRAVEL)
    );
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
