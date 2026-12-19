package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ExchangerStructure;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.HeatContent;
import net.createkombinat.thermal.ThermalEquipment;
import net.createkombinat.thermal.ThermalFluidTank;
import net.createkombinat.thermal.TwoPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class TwoPhaseGameTests {
    /** A two-phase high-pressure parcel of the given steam quality, the shape the reactor's outlet produces. */
    public static net.neoforged.neoforge.fluids.FluidStack wetStream(int amount,double quality){
        var base=net.createkombinat.thermal.FluidForm.HIGH_PRESSURE_STEAM.stack(1);
        double pressure=net.createkombinat.thermal.FluidState.pascal(base);
        var liquid=net.createkombinat.thermal.FluidState.with(base,net.createkombinat.thermal.FluidState.kelvinInPhase(base,net.createkombinat.thermal.FluidState.boilingKelvin(base,pressure)-.01,pressure,false),pressure).copyWithAmount(amount);
        return net.createkombinat.thermal.TwoPhase.mark(liquid,quality);
    }
    @GameTest(template="test_reactor")
    public static void aPartlyBoiledStreamLeavesAsGasAndLiquidAndSplits(GameTestHelper h) {
        var tank=new ThermalFluidTank(16000,stack->{ });
        tank.fillAt(water(1000),373.15,.5,EXECUTE);
        var out=tank.drain(400,EXECUTE);
        h.assertTrue(out.getAmount()==400 && TwoPhase.is(out) && TwoPhase.share(out)==.5,"A half-boiled content leaves with half its share as gas: "+out);
        var split=TwoPhase.split(out,400);
        h.assertTrue(split.liquid().getAmount()+split.gas().getAmount()/net.createkombinat.thermal.Steam.ratio()==400 && FluidState.gas(split.gas()) && !FluidState.gas(split.liquid())
            && split.gas().getAmount()==200*net.createkombinat.thermal.Steam.ratio(),"The separator gets 200 mB of liquid and the steam of the other 200 mB, none made or lost: "+split);
        h.succeed();
    }

    @GameTest(template="test_reactor")
    public static void toppingUpBoilingWaterPreservesLatentHeatAndThePipeView(GameTestHelper h) {
        var tank=new ThermalFluidTank(3000,stack->{ });
        var first=TwoPhase.mark(water(1000),.25);
        var second=TwoPhase.mark(water(1000),.75);
        h.assertTrue(tank.fill(first,EXECUTE)==1000 && tank.fill(second,SIMULATE)==1000
            && tank.getFluidAmount()==1000 && TwoPhase.share(tank.getFluidInTank(0))==.25,
            "Previewing the second parcel leaves the original amount and quality unchanged");
        h.assertTrue(tank.fill(second,EXECUTE)==1000 && tank.getFluidAmount()==2000
            && Math.abs(tank.heat().quality(tank.getFluid())-.5)<1e-7,"Equal boiling parcels retain the amount-weighted vapour share");
        var reading=tank.getFluidInTank(0).copyWithAmount(400);
        h.assertTrue(TwoPhase.share(reading)==.5 && tank.drain(first,EXECUTE).isEmpty()
            && FluidStack.matches(reading,tank.drain(reading,SIMULATE))
            && FluidStack.matches(reading,tank.drain(reading,EXECUTE)),"Create's typed and simulated drains use the advertised stream state");
        h.assertTrue(TwoPhase.is(TwoPhase.mark(water(100),.01)) && TwoPhase.is(TwoPhase.mark(water(100),.99)),
            "Partially changed phases at the edge of the encoded range stay marked");
        h.succeed();
    }

    @GameTest(template="test_reactor")
    public static void coolingABoilingStreamCondensesItBeforeTheTemperatureFalls(GameTestHelper h) {
        var sample=water(1000);
        double boil=FluidState.boilingKelvin(sample,FluidState.ATMOSPHERIC_PA);
        double latent=HeatContent.latent(sample);
        var wet=TwoPhase.mark(sample,.5);
        var cooled=HeatContent.shift(wet,boil,-latent/4);
        h.assertTrue(Math.abs(cooled.kelvin()-boil)<1e-6 && Math.abs(cooled.quality()-.25)<1e-6,
            "Cooling liquid-basis wet water spends the removed energy on condensation first: "+cooled);
        var warmed=ThermalEquipment.exchange(wet,boil,new FluidStack(Fluids.WATER,1000),300,false);
        h.assertTrue(warmed.first().quality()>0 && warmed.first().quality()<.5
            && Math.abs(warmed.first().kelvin()-warmed.second().kelvin())<1e-4,
            "Parallel flow moves one shared heat quantity even when the hot side condenses at its boiling point: "+warmed);
        h.succeed();
    }

    @GameTest(template="test_reactor")
    public static void parallelWaterStreamsStopExchangingAtTheirSharedBoilingPoint(GameTestHelper h) {
        double hot=435.65, cold=279.4, pascal=1e5;
        var steam=FluidState.with(water(1000),hot,pascal);
        var coldWater=FluidState.with(water(1000),cold,pascal);
        double boil=FluidState.boilingKelvin(steam,pascal);
        var exchange=ThermalEquipment.exchange(steam,hot,coldWater,cold,false);
        // The streams meet as equal volumes, and a litre of steam is under a gram of water: it condenses at once and both leave at one temperature below the boiling point.
        h.assertTrue(exchange.first().quality()==0 && !exchange.first().gas() && exchange.second().quality()==0
            && Math.abs(exchange.first().kelvin()-exchange.second().kelvin())<1e-4 && exchange.first().kelvin()>cold && exchange.first().kelvin()<boil
            && Math.abs(exchange.first().joules()+exchange.second().joules())<1e-6,
            "The steam condenses and both streams stop exchanging at one temperature, the heat one gives the other takes: "+exchange);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void theSeparatorReturnsBothPhasesThroughItsNativePorts(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(4,2,4));
        var separator=HaberBoschGameTests.separator(level,at);
        var inlet=level.getCapability(Capabilities.FluidHandler.BLOCK,at.above(),Direction.NORTH);
        var fluid=TwoPhase.mark(water(1200),.25);
        h.assertTrue(inlet!=null && inlet.fill(fluid,SIMULATE)==1200 && separator.water().isEmpty() && separator.steam().isEmpty(),
            "The formed inlet previews both outputs without mutating them");
        h.assertTrue(inlet.fill(fluid,EXECUTE)==1200,"The formed inlet accepts the complete parcel");
        var liquid=level.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.DOWN);
        var gas=level.getCapability(Capabilities.FluidHandler.BLOCK,at.above(),Direction.UP);
        h.assertTrue(liquid!=null && gas!=null,"The separator exposes a bottom and top outlet");
        var drainedLiquid=liquid.drain(2000,EXECUTE);
        var drainedGas=gas.drain(Integer.MAX_VALUE,EXECUTE);
        h.assertTrue(drainedLiquid.getAmount()==900 && FluidState.liquidWater(drainedLiquid)
            && drainedGas.getAmount()==300*net.createkombinat.thermal.Steam.ratio() && FluidState.gas(drainedGas)
            && !TwoPhase.is(drainedGas) && !TwoPhase.is(drainedLiquid),"Both single phases leave their own outlet");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void theOrdinarySeparatorSplitsAHighPressureWetStream(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(4,2,4));
        var separator=HaberBoschGameTests.separator(level,at);
        var inlet=level.getCapability(Capabilities.FluidHandler.BLOCK,at.above(),Direction.NORTH);
        var wet=wetStream(1000,.5);
        h.assertTrue(inlet!=null && TwoPhase.is(wet) && inlet.fill(wet,EXECUTE)==1000 && !separator.water().isEmpty() && !separator.steam().isEmpty(),
            "The gas-liquid separator takes a wet steam stream and splits it into water and steam");
        h.succeed();
    }


    private static FluidStack water(int amount) {
        return FluidState.with(new FluidStack(Fluids.WATER,amount),373.15,FluidState.ATMOSPHERIC_PA);
    }
}
