package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlock;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlockEntity;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.content.redstone.nixieTube.NixieTubeBlockEntity;
import com.simibubi.create.content.trains.display.FlapDisplayBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.compat.display.MachineReadings;
import net.createplant.registry.CEBlocks;
import net.createplant.registry.CEDisplays;
import net.createplant.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class DisplayIntegrationGameTests {

    @GameTest(template="test_fractionation")
    public static void gogglesKeepEveryUsefulLineWithoutPadding(GameTestHelper h) {
        var lines=new java.util.ArrayList<net.minecraft.network.chat.Component>();
        for(int i=0;i<5;i++) lines.add(net.minecraft.network.chat.Component.literal("value "+i));
        lines.add(net.minecraft.network.chat.Component.literal(" "));
        MachineReadings.compact(lines);h.assertTrue(lines.size()==5,"Every useful row survives compaction and blank rows are dropped");
        lines.subList(2,5).clear();MachineReadings.compact(lines);
        h.assertTrue(lines.size()==2,"Short summaries are never padded");h.succeed();
    }

}
