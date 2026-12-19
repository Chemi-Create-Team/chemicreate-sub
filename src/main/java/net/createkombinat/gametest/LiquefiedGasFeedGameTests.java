package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class LiquefiedGasFeedGameTests {
    private static final BlockPos BASE=new BlockPos(4,2,4);
    private static String dump(ReactorMachineBlockEntity be){var s=new StringBuilder();for(int i=0;i<4;i++)s.append(i).append('=').append(be.processGasContent(i)).append('/').append(be.processLiquidContent(i)).append(' ');return s.toString();}
    @GameTest(template="test_reactor",timeoutTicks=600)
    public static void liquidNitrogenFeedsAReactionAndComesOutAsGas(GameTestHelper h){
        var be=ReactorGameTests.assemble(h.getLevel(),h.absolutePos(BASE),ReactorModule.STIRRED,1);var feed=be.port(Direction.NORTH);
        feed.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000),EXECUTE);
        feed.fill(FluidThermal.at(FluidForm.LIQUID_NITROGEN.stack(50),77.36),EXECUTE);
        ReactorGameTests.speed(be,128);for(int i=0;i<420;i++)be.tickProcess();
        int made=0;for(int i=0;i<4;i++){var f=be.processGasContent(i);if(f.is(CEFluids.NITROGEN_GAS.get()))made+=f.getAmount();}
        h.assertTrue(made==32300,"The 50 mB of liquid nitrogen freeze the water and leave as 32300 mB of nitrogen gas: "+made+" : "+dump(be));h.succeed();
    }
    @GameTest(template="test_reactor",timeoutTicks=600)
    public static void aHeatedVesselBoilsLiquidNitrogenAndReleasesItFromTheRoof(GameTestHelper h){
        var be=ReactorGameTests.assemble(h.getLevel(),h.absolutePos(BASE),ReactorModule.STIRRED,1);ReactorGameTests.heat(be,HeatCondition.HEATED);var burnerPos=be.getBlockPos().below();
        com.simibubi.create.content.processing.burner.BlazeBurnerBlock.tryInsert(h.getLevel().getBlockState(burnerPos),h.getLevel(),burnerPos,com.simibubi.create.AllItems.BLAZE_CAKE.asStack(),false,false,false);
        be.port(Direction.NORTH).fill(FluidThermal.at(FluidForm.LIQUID_NITROGEN.stack(1),77.36),EXECUTE);
        h.succeedWhen(()->{
        var top=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(BASE.offset(1,1,1)),Direction.UP);
        var gas=top==null?FluidStack.EMPTY:top.drain(1000,SIMULATE);
        double k=0;for(int i=0;i<4;i++)k=Math.max(k,FluidState.kelvin(be.processGasContent(i)));
        h.assertTrue(gas.is(CEFluids.NITROGEN_GAS.get()) && gas.getAmount()==693 && k<=1074,"Roof gas "+gas+" K="+k+" : "+dump(be)+" burner "+h.getLevel().getBlockState(be.getBlockPos().below()));});
    }
}
