package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidState;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.PressureValveBlock;
import net.createkombinat.block.entity.PipeGasFlow;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class GasPipeGameTests {
    private static final BlockPos SOURCE=new BlockPos(1,2,3),DEST=new BlockPos(7,2,3);
    private static FluidTankBlockEntity tank(GameTestHelper h,BlockPos at){h.setBlock(at,CETransport.IRON_TANK.get().defaultBlockState());return (FluidTankBlockEntity)h.getBlockEntity(at);}
    private static BlockState pipe(){
        var state=CETransport.STAINLESS_PIPE.get().defaultBlockState();
        for (var d:Direction.values()) state=state.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d),d.getAxis()==Direction.Axis.X);
        return state;
    }
    /** A tank holds gas at the pressure of what is in it: shrink the tank so that this much gas sits at the stack's own pressure (floored, so never below it). */
    private static FluidStack compressed(FluidTankBlockEntity tank,FluidStack gas){
        double cubicMetres=net.createkombinat.thermal.TankPressure.moles(gas)*net.createkombinat.api.fluid.ThermodynamicConstants.GAS_CONSTANT*net.createkombinat.thermal.FluidState.kelvin(gas)/net.createkombinat.thermal.FluidState.pascal(gas);
        ((net.createkombinat.thermal.GradeFluidTank)tank.getTankInventory()).setCapacity((int)Math.floor(cubicMetres/net.createkombinat.api.fluid.ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET));
        return gas;
    }
    /** Hydrogen at 20 bar, the corrosion-resistant tank's rating and the pipes' high-pressure threshold. */
    private static FluidStack highPressure(int mb){return highPressure(mb,20e5);}
    private static FluidStack highPressure(int mb,double pascal){return FluidState.with(new FluidStack(CEFluids.HYDROGEN_GAS.get(),mb),293.15,pascal);}
    private static CreativeMotorBlockEntity pump(GameTestHelper h,BlockPos at){
        h.setBlock(at,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.setBlock(at.south(),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        h.setBlock(at.south().west(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        var motor=(CreativeMotorBlockEntity)h.getBlockEntity(at.south().west());motor.generatedSpeed.setValue(0);return motor;
    }
    private static PipeGasFlow flow(GameTestHelper h, int offset){
        return BlockEntityBehaviour.get(h.getBlockEntity(SOURCE.east(offset)), PipeGasFlow.TYPE);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=180)
    public static void gasOnlyMovesWithANativePumpAndConservesTheWholeCharge(GameTestHelper h){
        var source=tank(h,SOURCE);var dest=tank(h,DEST);for(int i=1;i<6;i++)h.setBlock(SOURCE.east(i),pipe());
        source.getTankInventory().fill(new FluidStack(CEFluids.HYDROGEN_GAS.get(),10000),EXECUTE);
        h.runAfterDelay(30,()-> {h.assertTrue(dest.getTankInventory().isEmpty() && source.getTankInventory().getFluidAmount()==10000,"No passive pressure-difference flow remains");pump(h,SOURCE.east()).generatedSpeed.setValue(64);});
        h.runAfterDelay(120,()-> {h.assertTrue(!dest.getTankInventory().isEmpty(),"The native pump moves gas along gas pipes");h.assertTrue(source.getTankInventory().getFluidAmount()+dest.getTankInventory().getFluidAmount()==10000,"Pipes hold no second inventory and gas is conserved "+source.getTankInventory().getFluidAmount()+" + "+dest.getTankInventory().getFluidAmount()+" "+h.getBlockState(SOURCE.east(2))+" "+h.getBlockState(SOURCE.east(3)));h.assertTrue(!flow(h,3).highPressure(),"Ordinary gas uses the low pressure sound");h.succeed();});
    }
    @GameTest(template="test_petrochemical",timeoutTicks=150)
    public static void highPressureGasKeepsItsGradeAcrossMixedOrdinaryPipes(GameTestHelper h){
        var source=tank(h,SOURCE);var dest=tank(h,DEST);
        h.setBlock(SOURCE.east(2),AllBlocks.FLUID_PIPE.getDefaultState().setValue(FluidPipeBlock.EAST,true).setValue(FluidPipeBlock.WEST,true));
        h.setBlock(SOURCE.east(3),AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        h.setBlock(SOURCE.east(4),CETransport.STAINLESS_PIPE.get().defaultBlockState().setValue(FluidPipeBlock.EAST,true).setValue(FluidPipeBlock.WEST,true));
        h.setBlock(SOURCE.east(5),CETransport.STAINLESS_PIPE.get().defaultBlockState().setValue(FluidPipeBlock.EAST,true).setValue(FluidPipeBlock.WEST,true));
        var gas=compressed(source,highPressure(2000));
        source.getTankInventory().setFluid(gas);int taken=source.getTankInventory().getFluidAmount();
        h.assertTrue(taken==2000 && FluidState.pascal(source.getTankInventory().getFluid())>=19e5,"The tank holds the charge at high pressure: "+taken+" at "+FluidState.pascal(source.getTankInventory().getFluid())+" capacity "+source.getTankInventory().getCapacity());
        double stored=FluidState.pascal(source.getTankInventory().getFluid());
        pump(h,SOURCE.east()).generatedSpeed.setValue(64);
        h.succeedWhen(()->{
            var received=dest.getTankInventory().getFluid();
            // The gas leaves at the pressure of the source, which falls as it empties: the receiver ends with the same gas, at a pressure that never exceeds the start.
            h.assertTrue(received.getAmount()==2000 && received.is(gas.getFluid()) && FluidState.pascal(received)<=stored && source.getTankInventory().isEmpty(),
                "Copper, glass and stainless pipes carry the whole high-pressure charge unchanged");
        });
    }
    @GameTest(template="test_petrochemical",timeoutTicks=180)
    public static void twoNativePumpsMoveGasThroughTheDirectionalReducer(GameTestHelper h){
        var source=tank(h,SOURCE);var dest=tank(h,DEST);
        h.setBlock(SOURCE.east(2),pipe());h.setBlock(SOURCE.east(4),pipe());
        h.setBlock(SOURCE.east(3),CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING,Direction.EAST).setValue(PressureValveBlock.AXIS,Direction.Axis.X));
        ((net.createkombinat.block.entity.PressureValveBlockEntity)h.getBlockEntity(SOURCE.east(3))).setTargetKPa(250);
        pump(h,SOURCE.east()).generatedSpeed.setValue(64);pump(h,SOURCE.east(5)).generatedSpeed.setValue(64);
        source.getTankInventory().setFluid(compressed(source,highPressure(2000)));
        double stored=FluidState.pascal(source.getTankInventory().getFluid());
        h.runAfterDelay(130,()-> {var out=dest.getTankInventory().getFluid();h.assertTrue(out.is(CEFluids.HYDROGEN_GAS.get()) && out.getAmount()==2000 && source.getTankInventory().isEmpty() && FluidState.pascal(out)<=stored/8*(1+1e-3),"Native pump -> reducer -> native pump preserves 2000 mB and lowers one grade: "+out.getAmount()+" at "+FluidState.pascal(out));h.succeed();});
    }

    @GameTest(template="test_petrochemical",timeoutTicks=600)
    public static void gasFlowSoundFollowsTwoPressuresAndStopsWhenTheSupplyRunsOut(GameTestHelper h){
        var source=tank(h,SOURCE);var dest=tank(h,DEST);
        h.setBlock(SOURCE.east(2),AllBlocks.FLUID_PIPE.getDefaultState().setValue(FluidPipeBlock.EAST,true).setValue(FluidPipeBlock.WEST,true));
        h.setBlock(SOURCE.east(4),CETransport.STAINLESS_PIPE.get().defaultBlockState().setValue(FluidPipeBlock.EAST,true).setValue(FluidPipeBlock.WEST,true));
        h.setBlock(SOURCE.east(3),CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING,Direction.EAST).setValue(PressureValveBlock.AXIS,Direction.Axis.X));
        ((net.createkombinat.block.entity.PressureValveBlockEntity)h.getBlockEntity(SOURCE.east(3))).setTargetKPa(300);
        var inlet=pump(h,SOURCE.east());var outlet=pump(h,SOURCE.east(5));
        // Keep the source above 20 bar through both eight-tick sound sampling windows.
        int charge=16384;
        ((net.createkombinat.thermal.GradeFluidTank)dest.getTankInventory()).setCapacity(4096000);
        source.getTankInventory().setFluid(compressed(source,highPressure(charge,25e5)));
        h.startSequence().thenIdle(24).thenExecute(()->{
            h.assertTrue(flow(h,2).flowBand()==0 && flow(h,4).flowBand()==0,"Stored pressure alone is silent");
            // The inlet pump turns slowly so the high-pressure side keeps flowing while the reducer's low-pressure side runs.
            inlet.generatedSpeed.setValue(8);outlet.generatedSpeed.setValue(64);
        }).thenWaitUntil(()->{
            h.assertTrue(flow(h,2).highPressure() && !flow(h,4).highPressure(),
                "Gas in motion is heard at its actual pressure on either side of the reducer");
            h.assertTrue(flow(h,2).flowBand()>0 && flow(h,4).flowBand()>0,"Both flowing pipes publish an audible band");
            var pipe=h.getBlockEntity(SOURCE.east(2));
            h.assertTrue(pipe.getUpdateTag(h.getLevel().registryAccess()).contains("GasFlow") && !pipe.saveWithoutMetadata(h.getLevel().registryAccess()).contains("GasFlow"),
                "Throughput sync reaches tracking clients and is absent from persisted data");
        }).thenWaitUntil(()->h.assertTrue(dest.getTankInventory().getFluidAmount()==charge && flow(h,2).flowBand()==0 && flow(h,4).flowBand()==0
            && inlet.getSpeed()!=0 && outlet.getSpeed()!=0,"The pipes go silent when no gas moves, with both pumps still spinning. Remaining "+source.getTankInventory().getFluidAmount()+" delivered "+dest.getTankInventory().getFluidAmount()+" pressure "+FluidState.pascal(dest.getTankInventory().getFluid()))).thenSucceed();
    }
}
