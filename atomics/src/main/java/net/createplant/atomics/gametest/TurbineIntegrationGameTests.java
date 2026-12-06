package net.createplant.atomics.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.atomics.block.*;
import net.createplant.atomics.block.entity.*;
import net.createplant.atomics.registry.CETurbine;
import net.createplant.block.*;
import net.createplant.block.entity.*;
import net.createplant.compat.display.MachineReadings;
import net.createplant.registry.*;
import net.createplant.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.createplant.gametest.HorizontalTankBoilerSizeGameTests.*;
import static net.createplant.gametest.PowerPlantGameTests.water;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Turbine and condenser checks that used to sit in the core test classes; they need the turbine set from the atomics addon. */
@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TurbineIntegrationGameTests {
    private TurbineIntegrationGameTests() { }

    @GameTest(template = "test_fractionation")
    public static void condenserConvertsFiniteCoolingWaterOnlyWhenItsWarmOutletHasSpace(GameTestHelper h) {
        var low=TurbineThermalGameTests.build(h.getLevel(),h.absolutePos(BlockPos.ZERO))[1];var box=low.getBlockPos().south(3);
        for(var cell:CondenserWaterboxBlockEntity.cells(box,Direction.NORTH))h.getLevel().setBlock(cell.pos(),cell.state(),2);
        var condenser=(CondenserWaterboxBlockEntity)h.getLevel().getBlockEntity(box);condenser.tick();h.assertTrue(condenser.formed() && condenser.rotor()==low,"The waterbox joins the radial LP casing");
        var state=new net.minecraft.nbt.CompoundTag();low.thermodynamics().write(state,h.getLevel().registryAccess());state.putDouble("RotorPendingCondenserJoules",1000000);low.thermodynamics().read(state,h.getLevel().registryAccess());
        condenser.cold().fill(new FluidStack(Fluids.WATER,1000),EXECUTE);condenser.hot().fill(FluidForm.WARM_WATER.stack(CondenserWaterboxBlockEntity.CAPACITY),EXECUTE);condenser.tick();
        near(h,low.thermodynamics().pendingCondenserJoules(),1000000,"A blocked warm outlet consumes no condenser budget");h.assertTrue(condenser.cold().getFluidAmount()==1000,"A blocked outlet keeps all cooling water");
        condenser.hot().drain(1000,EXECUTE);condenser.tick();
        h.assertTrue(condenser.cold().isEmpty() && FluidForm.WARM_WATER.matches(condenser.hot().getFluid()) && condenser.hot().getFluidAmount()==CondenserWaterboxBlockEntity.CAPACITY,"Freeing output space converts exactly 1000 water into warm water");
        near(h,low.thermodynamics().pendingCondenserJoules(),980000,"The fixed cooling-water work is debited exactly once");h.succeed();
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 220)
    public static void condenserCoolingUsesAccessibleNativePumpPorts(GameTestHelper h) {
        var level = h.getLevel();var low = TurbineThermalGameTests.build(level, h.absolutePos(BlockPos.ZERO))[1];
        BlockPos box = low.getBlockPos().south(3);
        for (var cell : CondenserWaterboxBlockEntity.cells(box, Direction.NORTH)) level.setBlock(cell.pos(), cell.state(), 2);
        var condenser = (CondenserWaterboxBlockEntity)level.getBlockEntity(box);condenser.tick();
        BlockPos feedTank = box.west(5), productTank = box.east(5), feedPump = box.west(3), productPump = box.east(3);
        for (BlockPos pos : new BlockPos[]{feedTank, productTank}) level.setBlock(pos, AllBlocks.FLUID_TANK.getDefaultState(), 3);
        for (int offset : new int[]{-4, -2, 2, 4}) level.setBlock(box.east(offset), AllBlocks.FLUID_PIPE.getDefaultState(), 3);
        for (BlockPos pump : new BlockPos[]{feedPump, productPump}) {
            level.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST), 3);
            level.setBlock(pump.above(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
            level.setBlock(pump.above().east(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST), 3);
            ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)level.getBlockEntity(pump.above().east())).generatedSpeed.setValue(128);
        }
        ((FluidTankBlockEntity)level.getBlockEntity(feedTank)).getTankInventory().fill(water(8000, 285.15), EXECUTE);
        var pending=new net.minecraft.nbt.CompoundTag();low.thermodynamics().write(pending,level.registryAccess());pending.putDouble("RotorPendingCondenserJoules",1000000);low.thermodynamics().read(pending,level.registryAccess());
        h.runAfterDelay(180, () -> {
            var feed = ((FluidTankBlockEntity)level.getBlockEntity(feedTank)).getControllerBE().getTankInventory();
            var product = ((FluidTankBlockEntity)level.getBlockEntity(productTank)).getControllerBE().getTankInventory();
            h.assertTrue(product.getFluidAmount() > 0 && FluidForm.WARM_WATER.matches(product.getFluid()),
                "Actual Create pipes and pumps carry coolant through the side waterboxes and extract warmed water");
            h.assertTrue(feed.getFluidAmount() + product.getFluidAmount() + condenser.cold().getFluidAmount() + condenser.hot().getFluidAmount() == 8000,
                "The secondary circuit conserves every mB through the two native pumps");h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void formedTurbineEndsSurviveFlowingWater(GameTestHelper h) {
        TurbineThermalGameTests.build(h.getLevel(),h.absolutePos(BlockPos.ZERO));
        BlockPos lowTop=new BlockPos(4,6,10),highTop=new BlockPos(16,5,10);
        h.assertTrue(h.getBlockState(lowTop).is(CETurbine.LOW_PRESSURE_TURBINE_END.get())
                && h.getBlockState(highTop).is(CETurbine.HIGH_PRESSURE_TURBINE_END.get()),
            "The valid low- and high-pressure end rings are present before water flows");
        h.setBlock(lowTop.above(),Blocks.WATER);h.setBlock(highTop.above(),Blocks.WATER);
        h.runAfterDelay(40,()->{
            h.assertTrue(h.getBlockState(lowTop).is(CETurbine.LOW_PRESSURE_TURBINE_END.get())
                    && h.getBlockState(highTop).is(CETurbine.HIGH_PRESSURE_TURBINE_END.get()),
                "Formed turbine end rings survive water flowing over their top parts");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 160)
    public static void turbineHubReservesItsAxisForMechanicalOutput(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(BlockPos.ZERO);
        var turbines = TurbineThermalGameTests.build(level, base);
        BlockPos highPressureRotor = base.offset(13, 4, 10);
        BlockPos endCenter = base.offset(16, 4, 10);
        BlockPos endRing = endCenter.above();

        helper.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK,
                highPressureRotor, Direction.EAST) == null,
            "The rotor block itself must not expose a fluid handler on its shaft axis");
        helper.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, endCenter, Direction.EAST) == null,
            "The turbine hub's exposed axial face must be reserved for a Create shaft, not a steam pipe");
        helper.assertTrue(((HighPressureTurbineEndBlock) level.getBlockState(endCenter).getBlock())
                .hasShaftTowards(level, endCenter, level.getBlockState(endCenter), Direction.EAST),
            "The center of the turbine end plate must expose a mechanical shaft");
        helper.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, endRing, Direction.UP) != null,
            "Steam and exhaust remain accessible through the non-hub end-ring ports");

        BlockPos outputShaft = endCenter.east();
        level.setBlock(outputShaft, AllBlocks.SHAFT.getDefaultState()
            .setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
        FluidStack steam = FluidThermal.at(FluidForm.HIGH_PRESSURE_STEAM.stack(4_000), 750);
        IFluidHandler casingInlet = level.getCapability(Capabilities.FluidHandler.BLOCK,
            highPressureRotor.above(), Direction.UP);
        helper.assertTrue(casingInlet != null
                && casingInlet.fill(steam, IFluidHandler.FluidAction.EXECUTE) == 4_000,
            "The completed turbine accepts its startup steam through the outer casing instead of its shaft");

        helper.runAfterDelay(100, () -> {
            helper.assertTrue(turbines[0].thermodynamics().totalWork() > 0,
                "Steam entering through the casing must perform turbine work");
            helper.assertTrue(level.getBlockEntity(outputShaft) instanceof KineticBlockEntity shaft
                    && Math.abs(shaft.getSpeed()) > 0,
                "Steam operation must deliver Create rotation through the unobstructed axial hub");
            helper.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void twentySevenNormalBurnersSupplyAbout403713Su(GameTestHelper h) { verifyTurbine(h, 9, false); }

    @GameTest(template = "test_fractionation")
    public static void twentySevenSuperheatedBurnersDoubleTurbineSu(GameTestHelper h) { verifyTurbine(h, 9, true); }

    @GameTest(template = "test_fractionation")
    public static void shorterBoilerScalesTurbineSuWithLength(GameTestHelper h) { verifyTurbine(h, 5, false); }

    private static void verifyTurbine(GameTestHelper h, int length, boolean superheated) {
        var block = CETransport.STAINLESS_BOILER.get();
        var state = block.defaultBlockState().setValue(HorizontalFluidTankBlock.AXIS, Direction.Axis.X);
        for (int along = 0; along < length; along++) for (int across = 0; across < 3; across++) {
            var bottom = BASE.offset(along, 0, across);
            for (int y = 0; y < 3; y++) h.setBlock(bottom.above(y), state);
            firedBurner(h, bottom.below(), superheated);
        }
        var root = (HorizontalTankBlockEntity) part(h, BASE).getControllerBE();
        h.assertTrue(root.getHeight() == length && root.getWidth() == 3, "The heated bottom has exactly three rows of the selected length");
        int water = 300_000;
        h.assertTrue(port(h, BASE, Direction.NORTH).fill(new FluidStack(Fluids.WATER, water), EXECUTE) == water, "The formed boiler accepts finite feedwater");
        var first = new BlockPos(6, 3, 15);
        for (int i = 0; i < TurbineUnit.Stage.HIGH.sections(); i++) {
            var unit = new TurbineUnit.Layout(h.absolutePos(first.east(i)), Direction.Axis.X, TurbineUnit.Stage.HIGH);
            h.assertTrue(TurbineUnit.place(h.getLevel(), unit, null, ItemStack.EMPTY), "Real high-pressure turbine sections form the receiving stage");
        }
        var turbine = (SteamTurbineBlockEntity) h.getBlockEntity(first);
        var turbinePort = turbine.getSteamCapability();
        var outputs = new IFluidHandler[3];
        var ends = new HorizontalTankBlockEntity[3];
        for (int i = 0; i < ends.length; i++) {
            ends[i] = part(h, BASE.offset(length - 1, 0, i));
            outputs[i] = port(h, BASE.offset(1, 2, i), Direction.UP);
        }
        var grade = FluidState.with(new FluidStack(Fluids.WATER, 1), FluidState.kelvinInPhase(new FluidStack(Fluids.WATER, 1), 0, 60e5, true), 60e5);
        int ticks = 1250, converted = 0;
        double totalSU = 0;
        for (int tick = 0; tick < ticks; tick++) {
            int charge = 0;
            for (int i = 0; i < ends.length; i++) {
                ends[i].generateSteam();
                var steam = outputs[i].drain(Integer.MAX_VALUE, EXECUTE);
                // A burner now gives 15 times less heat, so a row boils a mB of water only every few ticks and a tick may carry no steam at all.
                h.assertTrue(steam.isEmpty() || Steam.is(steam) && Math.abs(Steam.joulesPerMb(steam) - Steam.joulesPerMb(grade)) * Steam.MB_PER_KG < 1 && turbinePort.fill(steam, EXECUTE) == steam.getAmount(), "A roof outlet carries its row's rated steam into the actual turbine inlet");
                charge += steam.getAmount();
            }
            h.assertTrue(turbine.thermodynamics().step(true, charge) == charge, "The high-pressure rotor expands the whole charge");
            totalSU += turbine.calculateAddedStressCapacity() * turbine.getGeneratedSpeed();
            converted += turbine.getSteamCapability().drain(charge, EXECUTE).getAmount();
        }
        h.assertTrue(converted > 0, "The boiler steamed the turbine over the run");
        double joules = Steam.joulesPerMb(Steam.saturated(60e5, 1)) * Steam.MB_PER_KG;
        // The heat of a kg of steam is what boiling the feed takes; the work of a kg is what the turbine takes out of the game's 2508 kJ/kg.
        double boiling = HorizontalTankBlockEntity.boilJoulesPerMb(root.getTankInventory().getFluid(), grade) * Steam.ratio();
        double target = TankHeating.LIT_WATTS * (joules - 2008) / boiling * 3 * length * (superheated ? 2 : 1);
        h.assertTrue(Math.abs(totalSU / ticks - target) < 50, "Mean Create stress capacity matches the burner count: " + totalSU / ticks + " / " + target);
        int paid = 0;
        for (var end : ends) paid += end.saveWithoutMetadata(h.getLevel().registryAccess()).getInt("TubePaid");
        h.assertTrue(root.getTankInventory().getFluidAmount() + (converted + paid) / Steam.ratio() == water, "Boiling and turbine expansion conserve the finite water charge, counting the water a row has taken for steam it has not made yet");

        var header = part(h, BASE.above(2));
        // One tick of a burner no longer boils a whole mB, so step each row until it has steam again.
        for (var end : ends) for (int tick = 0; tick < 15 && end.steam().isEmpty(); tick++) end.generateSteam();
        h.setBlock(BASE.offset(length - 1, -1, 2), AllBlocks.BLAZE_BURNER.getDefaultState());
        ends[2].generateSteam();
        h.assertTrue(ends[2].status().equals("heat") && !ends[2].steam().isEmpty(), "The stopped last row retains steam while the other rows run");
        h.assertTrue(statusKey(MachineReadings.status(header)).equals("tubular_boiler.running"), "The display link reads the whole working boiler from the upper wall");
        h.assertTrue(header.boilerReading().status().equals("running") && header.boilerReading().steamAmount() > 0,
            "The goggle readout reports active heat and retained steam together when one row is stopped");
        for (int i = 0; i < 2; i++) {
            h.setBlock(BASE.offset(length - 1, -1, i), AllBlocks.BLAZE_BURNER.getDefaultState());
            ends[i].generateSteam();
        }
        h.assertTrue(statusKey(MachineReadings.status(header)).equals("tubular_boiler.heat"), "If every row loses heat, the warning still appears");
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void exteriorTurbineEndPanelExposesTheSameExhaustAndDisconnectsSafely(GameTestHelper h) {
        BlockPos turbinePos=new BlockPos(3,1,3),end=turbinePos.east(),panel=end.above(2);
        h.setBlock(turbinePos,CETurbine.STEAM_TURBINE.get().defaultBlockState().setValue(SteamTurbineBlock.AXIS,Direction.Axis.X));
        var turbine=(SteamTurbineBlockEntity)h.getBlockEntity(turbinePos);
        var saved=turbine.saveWithoutMetadata(h.getLevel().registryAccess());saved.put("RotorExhaust",steamTank(5000,h));
        turbine.loadWithComponents(saved,h.getLevel().registryAccess());
        var state=CETurbine.LOW_PRESSURE_TURBINE_END.get().defaultBlockState();h.setBlock(end,state);
        var panelState=state.setValue(HighPressureTurbineEndBlock.RING_Y,HighPressureTurbineEndBlock.ringStateValue(2));h.setBlock(panel,panelState);
        var port=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(panel),Direction.EAST);
        h.assertTrue(port!=null && port.drain(5000,SIMULATE).getAmount()==5000 && turbine.getRecoverableExhaust()==5000,"The reachable outer end panel must expose the same finite internal exhaust, without consuming it in simulation");
        h.setBlock(end,Blocks.AIR);
        h.assertTrue(port.drain(5000,EXECUTE).isEmpty() && turbine.getRecoverableExhaust()==5000,"Removing the end connection must disable even a cached panel port");
        h.setBlock(end,state);h.setBlock(panel,panelState);
        var restored=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(panel),Direction.EAST);
        h.assertTrue(restored!=null && restored.drain(5000,EXECUTE).getAmount()==5000 && turbine.getSteamCapability().drain(5000,EXECUTE).isEmpty(),"Reconnecting a panel must recover the shared exhaust once, without a second copy at the center");h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void turbineRecoveryPreservesSavedExhaustAndCannotDrainUnspentSteam(GameTestHelper h) {
        BlockPos at=new BlockPos(3,1,3);h.setBlock(at,CETurbine.STEAM_TURBINE.get());
        var be=(SteamTurbineBlockEntity)h.getBlockEntity(at);
        var tag=be.saveWithoutMetadata(h.getLevel().registryAccess());tag.put("RotorExhaust",steamTank(5000,h));tag.put("RotorInput",steamTank(1234,h));
        be.loadWithComponents(tag,h.getLevel().registryAccess());
        var handler=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(at),Direction.UP);
        h.assertTrue(handler!=null && handler.getTanks()==2 && handler.getFluidInTank(1).getAmount()==5000,"The saved low-pressure exhaust must have a physical condenser port");
        h.assertTrue(handler.drain(5000,SIMULATE).getAmount()==5000 && be.getRecoverableExhaust()==5000,"Recovery simulation cannot spend saved exhaust");
        h.assertTrue(handler.drain(5000,EXECUTE).getAmount()==5000 && handler.drain(5000,EXECUTE).isEmpty() && be.thermodynamics().input().getFluidAmount()==1234,"Only spent exhaust may be extracted, exactly once; unspent turbine feed remains protected");
        h.setBlock(at,Blocks.AIR);h.assertTrue(handler.drain(5000,EXECUTE).isEmpty(),"Removed turbine ports must be inert");
        h.setBlock(at,CETurbine.HIGH_PRESSURE_STEAM_TURBINE.get());var high=(SteamTurbineBlockEntity)h.getBlockEntity(at);
        high.loadWithComponents(tag,h.getLevel().registryAccess());h.assertTrue(high.getSteamCapability().drain(5000,EXECUTE).getAmount()==5000,"A high-pressure stage exposes its finite exhaust for standard inter-stage pipes");
        CompoundTag wear = new CompoundTag();
        wear.putDouble("RotorWear", Double.NaN);
        high.thermodynamics().read(wear, h.getLevel().registryAccess());
        h.assertTrue(high.thermodynamics().wear() == 0, "A turbine rejects a non-finite saved wear");h.succeed();
    }

    private static net.minecraft.nbt.CompoundTag steamTank(int amount,GameTestHelper h){var tank=new net.createplant.thermal.ThermalFluidTank(64000,f->{});tank.fill(net.createplant.thermal.FluidThermal.at(FluidForm.STEAM.stack(amount),450),EXECUTE);return tank.writeToNBT(h.getLevel().registryAccess(),new net.minecraft.nbt.CompoundTag());}

    private static void near(GameTestHelper h, double a, double b, String message) {
        h.assertTrue(Double.isFinite(a) && Math.abs(a-b) <= Math.max(.001, Math.abs(b)*1e-8), message + ": " + a + " / " + b);
    }

}
