package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Start-up: warm dry air is taken in and its products leave at the column's temperature (no cold made from warm feed) until cold feed has cooled the column. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ColumnCooldownGameTests {
    private static FluidStack air(int amount,double kelvin) { return FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(),amount),kelvin,130000); }

    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void warmDryAirLeavesUnseparatedAsAir(GameTestHelper h) {
        var owner=DistillationGameTests.build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,net.createkombinat.chemistry.DistillationProfile.AIR_HEIGHT);owner.setColumnKelvin(293.15);
        h.assertTrue(DistillationGameTests.inlet(owner,2).fill(air(3000,300),EXECUTE)==3000,"Warm dry air is accepted");
        DistillationGameTests.run(owner,10);
        h.assertTrue(owner.status().equals("cooldown"),"Status: "+owner.status());
        DistillationGameTests.run(owner,2*DistillationProfile.CYCLE_TICKS);
        var top=DistillationGameTests.outlet(owner,14);
        var n2=top.drain(5000,EXECUTE);
        h.assertTrue(n2.is(CEFluids.AIR_GAS.get()) && n2.getAmount()==3000 && FluidState.kelvin(n2)>290,"Air leaves unseparated at the warm column's temperature: "+n2+" "+FluidState.kelvin(n2));
        h.assertTrue(DistillationGameTests.port(owner,0,14,0,net.minecraft.core.Direction.WEST).drain(100,EXECUTE).isEmpty(),"No liquid");h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void wetWarmAirStartsCooldown(GameTestHelper h) {
        var owner=DistillationGameTests.build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,net.createkombinat.chemistry.DistillationProfile.AIR_HEIGHT);owner.setColumnKelvin(293.15);
        var feed=DistillationGameTests.inlet(owner,2);
        h.assertTrue(feed.fill(AirImpurities.with(air(1000,300),AirImpurities.AMBIENT),EXECUTE)==1000,"Ambient air accepted for cooldown");
        h.assertTrue(DistillationGameTests.outlet(owner,14).getFluidInTank(0).is(CEFluids.AIR_GAS.get()),"Warm feed passes through as air before separation");
        DistillationGameTests.run(owner,5);
        h.assertTrue(owner.status().equals("cooldown"),"Warm feed starts cooldown: "+owner.status());h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void coldFeedCoolsTheColumnAndLiquidGivesNitrogen(GameTestHelper h) {
        var owner=DistillationGameTests.build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,net.createkombinat.chemistry.DistillationProfile.AIR_HEIGHT);owner.setColumnKelvin(293.15);
        var feed=DistillationGameTests.inlet(owner,2);
        h.assertTrue(feed.fill(air(1000,300),EXECUTE)==1000 && feed.fill(air(40000,100),EXECUTE)==40000,"Warm then plenty of cold air enter");
        DistillationGameTests.run(owner,11*DistillationProfile.CYCLE_TICKS+5);
        var cold=DistillationGameTests.outlet(owner,14).drain(100000,EXECUTE);
        h.assertTrue(owner.status().equals("no_reflux") && owner.columnKelvin()<=120 && cold.is(CEFluids.AIR_GAS.get()),"The cooled column still has no reflux and passes cold air: "+owner.status()+" "+cold);
        DistillationGameTests.reflux(owner);DistillationGameTests.inlet(owner,2).fill(air(1000,100),EXECUTE);DistillationGameTests.run(owner,DistillationProfile.CYCLE_TICKS+5);
        var nitrogen=DistillationGameTests.outlet(owner,14).drain(100000,EXECUTE);
        h.assertTrue(nitrogen.is(CEFluids.NITROGEN_GAS.get()) && Math.abs(FluidState.kelvin(nitrogen)-80)<1,"Liquid feed gives the cooled column reflux and 80 K nitrogen: "+owner.status()+" "+nitrogen+" "+FluidState.kelvin(nitrogen));h.succeed();
    }
}
