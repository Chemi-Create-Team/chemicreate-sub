package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** The column only separates: it takes dry, cold or liquid air, and liquid products never exceed the liquid fed. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class AirColumnGameTests {
    private static FluidStack air(int amount,double kelvin,double pascal) { return FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(),amount),kelvin,pascal); }

    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void wetAirIsRejectedAndWarmDryAirIsAccepted(GameTestHelper h) {
        var owner=DistillationGameTests.build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,net.createkombinat.chemistry.DistillationProfile.AIR_HEIGHT);
        var feed=DistillationGameTests.inlet(owner,2);
        h.assertTrue(feed.fill(air(1000,300,8e5),EXECUTE)==1000,"Warm dry air is accepted as cooldown air");
        h.assertTrue(feed.fill(AirImpurities.with(air(1000,300,8e5),AirImpurities.AMBIENT),EXECUTE)==0,"Wet warm air is rejected");
        h.assertTrue(feed.fill(AirImpurities.with(air(1000,100,130000),AirImpurities.AMBIENT),EXECUTE)==0,"Wet cold air is rejected");
        h.assertTrue(owner.stock(DistillationProfile.AIR)==1000,"Only the warm dry air is held");h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=300)
    public static void coldGasWithoutRefluxLeavesAsColdAir(GameTestHelper h) {
        var owner=DistillationGameTests.build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,net.createkombinat.chemistry.DistillationProfile.AIR_HEIGHT);
        h.assertTrue(DistillationGameTests.inlet(owner,2).fill(air(4000,100,130000),EXECUTE)==4000,"Dry air at 100 K enters");
        DistillationGameTests.run(owner,4*DistillationProfile.CYCLE_TICKS+5);
        var top=DistillationGameTests.outlet(owner,14);var bottom=DistillationGameTests.outlet(owner,0);
        h.assertTrue(owner.status().equals("no_reflux") && top.getFluidInTank(1).isEmpty() && top.drain(FluidForm.LIQUID_NITROGEN.stack(1000),EXECUTE).isEmpty(),"No liquid nitrogen without liquid feed");
        h.assertTrue(bottom.getFluidInTank(1).isEmpty() && bottom.getFluidInTank(0).isEmpty(),"Nothing separates without reflux");
        var passed=top.drain(10000,EXECUTE);
        h.assertTrue(passed.is(CEFluids.AIR_GAS.get()) && passed.getAmount()==4000 && FluidState.kelvin(passed)<=120,"The top gives the cold air unseparated: "+passed+" "+FluidState.kelvin(passed));
        DistillationGameTests.reflux(owner);DistillationGameTests.inlet(owner,2).fill(air(4000,100,130000),EXECUTE);
        DistillationGameTests.run(owner,4*DistillationProfile.CYCLE_TICKS+5);
        var nitrogen=top.drain(10000,EXECUTE);var oxygen=bottom.drain(10000,EXECUTE);
        h.assertTrue(nitrogen.is(CEFluids.NITROGEN_GAS.get()) && nitrogen.getAmount()==3120 && Math.abs(FluidState.kelvin(nitrogen)-80)<1,"With reflux the top gives cold gaseous nitrogen: "+nitrogen+" "+FluidState.kelvin(nitrogen));
        h.assertTrue(oxygen.getAmount()==840 && FluidState.kelvin(oxygen)<100,"The bottom gives cold oxygen vapour: "+oxygen);h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=400)
    public static void liquidAirGivesLiquidProductsUpToTheLiquidFed(GameTestHelper h) {
        var owner=DistillationGameTests.build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,net.createkombinat.chemistry.DistillationProfile.AIR_HEIGHT);
        int ratio=PhaseChange.ofLiquid(FluidForm.LIQUID_AIR.stack(1)).ratio(),fed=14;
        h.assertTrue(DistillationGameTests.inlet(owner,2).fill(FluidForm.LIQUID_AIR.stack(fed),EXECUTE)==fed,"Dry liquid air enters");
        DistillationGameTests.run(owner,(fed*ratio/1000+1)*DistillationProfile.CYCLE_TICKS+5);
        var lox=DistillationGameTests.outlet(owner,0).drain(FluidForm.LIQUID_OXYGEN.stack(100000),EXECUTE);
        // A plain pipe on the west nozzle of the top outlet draws only the liquid nitrogen.
        var ln2=DistillationGameTests.port(owner,0,14,0,net.minecraft.core.Direction.WEST).drain(100000,EXECUTE);
        h.assertTrue(FluidForm.LIQUID_NITROGEN.matches(ln2),"The west nozzle gives liquid nitrogen: "+ln2);
        h.assertTrue(lox.getAmount()>0 && ln2.getAmount()>0,"Both liquids are produced: "+lox+" "+ln2);
        long out=(long)lox.getAmount()*DistillationProfile.gasPerLiquid(DistillationProfile.OXYGEN)+(long)ln2.getAmount()*PhaseChange.ofLiquid(FluidForm.LIQUID_NITROGEN.stack(1)).ratio();
        h.assertTrue(out<=(long)fed*ratio,"Liquid out "+out+" gas-eq exceeds liquid fed "+fed*ratio);h.succeed();
    }
}
