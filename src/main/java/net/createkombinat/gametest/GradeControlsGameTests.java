package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.PressureValveBlock;
import net.createkombinat.block.entity.*;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class GradeControlsGameTests {
    @GameTest(template = "test_petrochemical")
    public static void reducerRemembersTargetAndNeverBoostsPressure(GameTestHelper h) {
        var at = new BlockPos(3, 2, 3);
        h.setBlock(at, CEPressure.REDUCER.get());
        var valve = (PressureValveBlockEntity) h.getBlockEntity(at);
        var unchanged = FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 500), 307, 832000);
        h.assertTrue(valve.targetKPa() == 0, "Default bypass");
        valve.port(Direction.SOUTH).fill(unchanged, EXECUTE);
        valve.tick();
        h.assertTrue(FluidStack.matches(unchanged, valve.port(Direction.NORTH).drain(500, EXECUTE)), "No default pressure or temperature change");
        valve.setTargetKPa(237);
        var lookup = h.getLevel().registryAccess();
        var tag = valve.saveWithoutMetadata(lookup);
        valve.setTargetKPa(30);
        valve.loadWithComponents(tag, lookup);
        h.assertTrue(valve.targetKPa() == 237, "Exact kPa setpoint survives reload");
        for (int supply : new int[]{800000, 120000, 900000}) {
            var gas = FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 500), 300, supply);
            valve.port(Direction.SOUTH).fill(gas, EXECUTE);
            valve.tick();
            var out = valve.port(Direction.NORTH).drain(500, EXECUTE);
            h.assertTrue(out.getAmount() == 500 && Math.abs(FluidState.pascal(out) - Math.min(237000, supply)) < 1,
                "Regulated gas quantity and pressure at " + supply + " Pa: " + FluidState.pascal(out));
        }
        valve.port(Direction.SOUTH).fill(FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 500), 300, 800000), EXECUTE);
        valve.tick();
        valve.setTargetKPa(175);
        var buffered = valve.port(Direction.NORTH).drain(500, EXECUTE);
        h.assertTrue(buffered.getAmount() == 500 && Math.abs(FluidState.pascal(buffered)-175000)<1,"Retarget buffered gas");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void reducerStopsAndResumesThroughAnActualPipe(GameTestHelper h) {
        var at = new BlockPos(2, 2, 3);
        h.setBlock(at.east(2), AllBlocks.FLUID_TANK.get());
        h.setBlock(at, CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING, Direction.EAST)
            .setValue(PressureValveBlock.AXIS, Direction.Axis.X));
        var pipe = AllBlocks.FLUID_PIPE.get().defaultBlockState();
        for (var side : Direction.values())
            pipe = pipe.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side), side.getAxis() == Direction.Axis.X);
        h.setBlock(at.east(), pipe);
        var tank = ((com.simibubi.create.content.fluids.tank.FluidTankBlockEntity)h.getBlockEntity(at.east(2))).getTankInventory();
        var valve = (PressureValveBlockEntity) h.getBlockEntity(at);
        valve.setTargetKPa(100);
        var gas = FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 4000), 300, 800000);
        valve.port(Direction.WEST).fill(gas, EXECUTE);
        var out = valve.port(Direction.EAST);
        valve.tick();
        tank.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(), 12000), EXECUTE);
        valve.tick();
        h.assertTrue(valve.holding() && out.drain(4000, EXECUTE).isEmpty(), "Shut against downstream pressure: " + valve.measuredPa());
        tank.drain(5000, EXECUTE);
        valve.tick();
        int limit = out.drain(4000, SIMULATE).getAmount();
        h.assertTrue(!valve.holding() && limit > 0 && limit < 4000, "Reopen with limited remaining room: " + limit);
        var batch = out.drain(4000, EXECUTE);
        h.assertTrue(tank.fill(batch, EXECUTE) == limit, "Planned delivery fits");
        valve.tick();
        h.assertTrue(Math.abs(valve.measuredPa() - 100000) < 100 && out.getFluidInTank(0).getAmount() == 4000 - limit,
            "Setpoint reached without losing stock: " + valve.measuredPa());
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void expandedAirFillsItsAvailableVolumeAndRetainsTheRest(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        h.setBlock(at, CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING, Direction.EAST)
            .setValue(PressureValveBlock.AXIS, Direction.Axis.X));
        var valve = (PressureValveBlockEntity) h.getBlockEntity(at);
        valve.setTargetKPa(100);
        var in = valve.port(Direction.WEST);
        var out = valve.port(Direction.EAST);
        var compressed = FluidForm.COMPRESSED_AIR.stack(3200);
        FluidState.setKelvin(compressed, 573.15);
        h.assertTrue(in.fill(compressed, EXECUTE) == 3200 && Compression.airVolume(compressed) == 400, "Compressed stock occupies 400 mB");
        valve.tick();
        h.assertTrue(in.fill(compressed, EXECUTE) == 3200, "Replace the first input batch");
        valve.tick();
        h.assertTrue(out.getFluidInTank(0).getAmount() == 4000 && in.getFluidInTank(0).getAmount() == 2400,
            "Only the amount that fits expanded moves");
        var expanded = out.drain(4000, EXECUTE);
        h.assertTrue(expanded.is(CEFluids.AIR_GAS.get()) && Compression.airVolume(expanded) == 4000
            && Math.abs(FluidState.kelvin(expanded) - 573.15) < 0.5, "Expansion retains the air and its existing temperature");
        valve.tick();
        h.assertTrue(in.getFluidInTank(0).isEmpty() && out.drain(4000, EXECUTE).getAmount() == 2400, "Draining the outlet recovers every remaining unit");
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void compressionAndExpansionChangeExactlyOneStageAndKeepQuantity(GameTestHelper h) {
        var stack=new FluidStack(CEFluids.HYDROGEN_GAS.get(),173);
        for(int i=0;i<2;i++) {stack=Compression.convert(stack,true);h.assertTrue(Math.abs(FluidState.pascal(stack)/(FluidState.nominalPascal(CEFluids.HYDROGEN_GAS.get())*Math.pow(8,i+1))-1)<1e-3 && stack.getAmount()==173,"One compression stage multiplies the pressure by eight; no mass creation");}
        for(int i=1;i>=0;i--) {stack=Compression.convert(stack,false);h.assertTrue(Math.abs(FluidState.pascal(stack)/(FluidState.nominalPascal(CEFluids.HYDROGEN_GAS.get())*Math.pow(8,i))-1)<1e-3 && stack.getAmount()==173,"One reducing stage");}
        var unknown=new FluidStack(Fluids.WATER,173);h.assertTrue(FluidStack.matches(unknown,Compression.convert(unknown,false)),"Unlisted fluid passes unchanged");h.succeed();
    }
    @GameTest(template="test_petrochemical")
    public static void reducingValveHasSeparateDirectionalPortsAndRetainsSavedContents(GameTestHelper h) {
        var at=new BlockPos(2,2,2);h.setBlock(at,CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING,Direction.EAST).setValue(PressureValveBlock.AXIS,Direction.Axis.X));
        var valve=(PressureValveBlockEntity)h.getBlockEntity(at);var feed=FluidForm.COMPRESSED_HYDROGEN.stack(1300);
        valve.setTargetKPa(800);
        var before=valve.saveWithoutMetadata(h.getLevel().registryAccess());
        h.assertTrue(valve.port(Direction.WEST).fill(feed,SIMULATE)==1300 && before.equals(valve.saveWithoutMetadata(h.getLevel().registryAccess())),"Simulation never changes stock");
        h.assertTrue(valve.port(Direction.EAST).fill(feed,EXECUTE)==0 && valve.port(Direction.UP)==null,"No reverse filling or side port");
        h.assertTrue(valve.port(Direction.WEST).fill(feed,EXECUTE)==1300,"Receive high pressure gas");valve.tick();
        var tag=valve.saveWithoutMetadata(h.getLevel().registryAccess());valve.loadWithComponents(tag,h.getLevel().registryAccess());
        var out=valve.port(Direction.EAST).drain(4000,EXECUTE);
        h.assertTrue(FluidForm.PRESSURISED_HYDROGEN.matches(out) && out.getAmount()==1300 && valve.port(Direction.WEST).drain(1,EXECUTE).isEmpty(),"Reload and conversion preserve amount and direction");h.succeed();
    }
    @GameTest(template="test_petrochemical")
    public static void reducingValveWaitsWhileItsOutletIsFullAndResumesWhenDrained(GameTestHelper h) {
        var at=new BlockPos(2,2,2);h.setBlock(at,CEPressure.REDUCER.get().defaultBlockState().setValue(PressureValveBlock.FACING,Direction.EAST).setValue(PressureValveBlock.AXIS,Direction.Axis.X));
        var valve=(PressureValveBlockEntity)h.getBlockEntity(at);var inlet=valve.port(Direction.WEST);var outlet=valve.port(Direction.EAST);
        inlet.fill(FluidForm.COMPRESSED_HYDROGEN.stack(4000),EXECUTE);valve.tick();
        inlet.fill(FluidForm.COMPRESSED_HYDROGEN.stack(1000),EXECUTE);valve.tick();valve.tick();
        h.assertTrue(valve.waiting() && outlet.getFluidInTank(0).getAmount()==4000 && inlet.getFluidInTank(0).getAmount()==1000,"A full outlet parks the valve");
        h.assertTrue(outlet.drain(600,EXECUTE).getAmount()==600 && !valve.waiting(),"Draining the outlet wakes it");valve.tick();
        h.assertTrue(outlet.getFluidInTank(0).getAmount()==4000 && inlet.getFluidInTank(0).getAmount()==400,"It converts again without losing gas");h.succeed();
    }
}
