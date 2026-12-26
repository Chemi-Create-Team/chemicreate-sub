package net.createkombinat.registry;

import com.george_vi.electroenergetics.CEEBlocks;
import com.simibubi.create.AllBlocks;
import net.createkombinat.CreateKombinat;
import net.createkombinat.mixin.BlockSoundAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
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
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(CEBlocks::applySounds));
        BLOCKS.register(modEventBus);
    }

    private static void applySounds() {
        BuiltInRegistries.BLOCK.forEach(block -> {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(CreateKombinat.MOD_ID) || block instanceof LiquidBlock) return;
            BlockState reference = switch (id.getPath()) {
                case "corrosion_resistant_tank" -> AllBlocks.FLUID_TANK.getDefaultState();
                case "lead_acid_battery" -> CEEBlocks.ACCUMULATOR.getDefaultState();
                case "instrument_link" -> AllBlocks.STOCK_LINK.getDefaultState();
                default -> id.getPath().endsWith("_pipe") ? AllBlocks.FLUID_PIPE.getDefaultState()
                    : AllBlocks.RAILWAY_CASING.getDefaultState();
            };
            ((BlockSoundAccess) block).createKombinat$setSoundType(reference.getSoundType());
        });
    }
}
