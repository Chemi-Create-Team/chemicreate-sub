package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlock;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlockEntity;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.content.redstone.nixieTube.NixieTubeBlockEntity;
import com.simibubi.create.content.trains.display.FlapDisplayBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.registry.CEBlocks;
import net.createkombinat.registry.CEDisplays;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID)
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

    @GameTest(template="test_empty")
    public static void savedMetricIndicesStillSelectTheSameReading(GameTestHelper h) {
        var keys=MachineReadings.KEYS;
        h.assertTrue(MachineReadings.migrateIndex(34)==34 && keys.get(34).equals("rotor_feed"),"Readings before the retired block keep their index");
        h.assertTrue(MachineReadings.migrateIndex(35)==-1 && MachineReadings.migrateIndex(139)==-1,"Retired readings select nothing");
        h.assertTrue(keys.get(MachineReadings.migrateIndex(75)).equals("converter_angle") && keys.get(MachineReadings.migrateIndex(83)).equals("vessel_fouling"),"Readings after a retired block map to the same measurement");
        h.assertTrue(keys.get(MachineReadings.migrateIndex(142)).equals("control_opening"),"The last reading keeps its meaning");h.succeed();
    }

}
