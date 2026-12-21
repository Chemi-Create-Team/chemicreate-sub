package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.fluid.SmartFluidTankBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEMetals;
import net.createkombinat.registry.CETransport;
import net.createkombinat.transport.ContainmentWear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class IronHandlingGameTests {
    @GameTest(template="test_fractionation")
    public static void acidAttacksOnlyCopper(GameTestHelper h) {
        Block[] blocks = {AllBlocks.SPOUT.get(), AllBlocks.ITEM_DRAIN.get(), CETransport.IRON_SPOUT.get(), CETransport.IRON_ITEM_DRAIN.get()};
        var start = new BlockPos(1, 2, 2);
        for (int i=0; i<blocks.length; i++) h.setBlock(start.east(i), blocks[i]);
        h.runAfterDelay(3, () -> {
            for (int i=0; i<blocks.length; i++) {
                var pos = start.east(i);
                var be = h.getBlockEntity(pos);
                h.assertTrue(be.getType().isValid(be.getBlockState()), "Valid block entity for "+blocks[i]);
                var handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.NORTH);
                h.assertTrue(handler != null, "Pipe connects to "+blocks[i]);
                var acid = new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 250);
                var tank = BlockEntityBehaviour.get(be, SmartFluidTankBehaviour.TYPE).getPrimaryHandler();
                if (i%2==0) h.assertTrue(handler.fill(acid, EXECUTE)==250, "Spout accepts electrolyte");
                else tank.setFluid(acid);
                var wear = BlockEntityBehaviour.get(be, ContainmentWear.TYPE);
                for (int t=0; t<50; t++) wear.tick();
                h.assertTrue(wear.wear()==(i<2 ? 50 : 0), "Material wear on "+blocks[i]+" = "+wear.wear());
                if (i%2==1) h.assertTrue(handler.drain(250, EXECUTE).getAmount()==250, "Drain delivers electrolyte");
            }
            h.succeed();
        });
    }
}
