package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.FlowSource;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createmod.catnip.math.BlockFace;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** A pipe whose block is swapped keeps its connections, whose handler caches were built for the block entity that is gone. */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PipeSwapCapabilityGameTests {
    @GameTest(template = "test_reactor")
    public static void handlerCacheOfSwappedPipeIsRebuiltInsteadOfClosed(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos tank = h.absolutePos(new BlockPos(3, 3, 4)), pipe = tank.east();
        level.setBlock(tank, AllBlocks.FLUID_TANK.getDefaultState(), 3);
        ((FluidTankBlockEntity) level.getBlockEntity(tank)).getTankInventory().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        level.setBlock(pipe, AllBlocks.FLUID_PIPE.getDefaultState(), 3);
        var removed = level.getBlockEntity(pipe);
        var source = new FlowSource.FluidHandler(new BlockFace(pipe, Direction.WEST));
        source.manageSource(level, removed);
        var stale = source.provideHandler();
        h.assertTrue(stale.getCapability() != null, "The first pipe reaches the tank");

        level.setBlock(pipe, AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
        var swapped = level.getBlockEntity(pipe);
        h.assertTrue(removed != swapped && removed.isRemoved(), "Swapping the block replaces the pipe's block entity");
        level.invalidateCapabilities(tank);
        h.assertTrue(stale.getCapability() == null, "A closed cache answers nothing instead of throwing");

        source.manageSource(level, swapped);
        var rebuilt = source.provideHandler();
        h.assertTrue(rebuilt != stale && rebuilt.getCapability() != null && rebuilt.getCapability().getFluidInTank(0).getAmount() == 1000,
            "The swapped pipe builds its own cache and still reaches the tank");
        h.succeed();
    }
}
