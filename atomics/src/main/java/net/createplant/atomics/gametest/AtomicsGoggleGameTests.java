package net.createplant.atomics.gametest;

import java.util.ArrayList;
import java.util.List;
import net.createplant.CreatePlant;
import net.createplant.atomics.block.entity.GasCentrifugeBlockEntity;
import net.createplant.atomics.registry.CEHighStressMachines;
import net.createplant.client.GoggleSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AtomicsGoggleGameTests {
    private AtomicsGoggleGameTests() { }

    /** The labels of a readout's lines under the status line: what comes before the first colon. */
    private static List<String> shape(GoggleSpec.Source machine, boolean shift) {
        var lines = new ArrayList<Component>();
        GoggleSpec.render(lines, machine.readout(), shift);
        return lines.stream().skip(1).map(line -> line.getString().split(":", 2)[0].strip()).toList();
    }

    /** A centrifuge shows the same lines empty and fed, and a fed one shows its feed tank filled. */
    @GameTest(template = "test_rbmk")
    public static void centrifugeReadoutKeepsItsLinesWhetherEmptyOrFed(GameTestHelper h) {
        BlockPos at = new BlockPos(5, 3, 5);
        h.setBlock(at, CEHighStressMachines.CENTRIFUGE.get());
        var machine = (GasCentrifugeBlockEntity) h.getBlockEntity(at);
        var empty = shape(machine, false);
        machine.feed.fill(new FluidStack(Fluids.WATER, 1000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(empty.equals(shape(machine, false)), "An empty and a fed centrifuge show the same lines: " + empty + " / " + shape(machine, false));
        h.assertTrue(machine.readout().tanks().getFirst().parts().stream().mapToInt(FluidStack::getAmount).sum() == 1000, "The feed slot shows the fluid in the feed tank");
        h.assertTrue(shape(machine, true).size() == empty.size() + 1, "Shift lists the one fluid the feed holds under its tank and adds nothing else");
        h.succeed();
    }
}
