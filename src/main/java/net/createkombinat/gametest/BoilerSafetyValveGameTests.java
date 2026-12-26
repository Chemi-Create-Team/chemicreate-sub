package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.HorizontalFluidTankBlock;
import net.createkombinat.block.BoilerSafetyValveBlock;
import net.createkombinat.block.entity.HorizontalTankBlockEntity;
import net.createkombinat.block.entity.BoilerSafetyValveBlockEntity;
import net.createkombinat.registry.CEPressure;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.Steam;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BoilerSafetyValveGameTests {
    private BoilerSafetyValveGameTests() { }

    private static void firedBurner(GameTestHelper h, BlockPos under) {
        h.setBlock(under, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        var burner = (com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity) h.getBlockEntity(under);
        var tag = burner.saveWithoutMetadata(h.getLevel().registryAccess());tag.putInt("fuelLevel", 1);tag.putInt("burnTimeRemaining", 4000);
        burner.loadWithComponents(tag, h.getLevel().registryAccess());burner.updateBlockState();
    }

    /** A three-cell stainless boiler over lit burners, filled with hot water; returns its controller cell. */
    private static HorizontalTankBlockEntity boiler(GameTestHelper h, BlockPos base) {
        var state = CETransport.STAINLESS_BOILER.get().defaultBlockState().setValue(HorizontalFluidTankBlock.AXIS, Direction.Axis.X);
        for (int section = 0; section < 3; section++) { h.setBlock(base.east(section), state);firedBurner(h, base.east(section).below()); }
        var root = (HorizontalTankBlockEntity) ((HorizontalTankBlockEntity) h.getBlockEntity(base)).getControllerBE();
        root.getTankInventory().fill(FluidThermal.at(new FluidStack(Fluids.WATER, 4000), 360), EXECUTE);
        return root;
    }

    private static IFluidHandler port(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), side);
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 400)
    public static void valveSetsPressureAndBoilerSuppliesSteam(GameTestHelper h) {
        BlockPos base = new BlockPos(6, 3, 8), fitted = base.east().above();
        var root = boiler(h, base);
        h.setBlock(fitted, CEPressure.SAFETY_VALVE.get().defaultBlockState().setValue(BoilerSafetyValveBlock.FACING, Direction.UP));
        var controller = (BoilerSafetyValveBlockEntity) h.getBlockEntity(fitted);
        controller.setTargetPascal(1e6);
        h.assertTrue(controller.boiler() == root, "The controller finds the boiler behind its flange");
        h.assertTrue(port(h, fitted, Direction.NORTH) == null, "Valve has no side port");
        // Steam boiled before the controller first ticked is mixed in at 6 MPa; empty it, as a changed setting blends in over time.
        h.runAfterDelay(5, () -> root.drainSteam(Integer.MAX_VALUE, EXECUTE));
        h.runAfterDelay(120, () -> {
            var front = port(h, base, Direction.WEST);
            var steam = front.drain(Integer.MAX_VALUE, EXECUTE);
            h.assertTrue(Steam.is(steam) && steam.getAmount() > 0, "Steam leaves through the front: " + steam);
            h.assertTrue(Math.abs(FluidState.pascal(steam) - 1e6) < 1e4, "It is at the set 1 MPa: " + FluidState.pascal(steam));
            double boiling = FluidState.boilingKelvin(steam, 1e6);
            h.assertTrue(Math.abs(FluidState.kelvin(steam) - boiling) < 2 && boiling > 450 && boiling < 457, "It is saturated near 180 C: " + FluidState.kelvin(steam));
            h.assertTrue(front.fill(new FluidStack(Fluids.WATER, 100), SIMULATE) == 0, "The port takes nothing in");
            // Without the controller the boiler goes back to its rated 6 MPa.
            h.setBlock(fitted, net.minecraft.world.level.block.Blocks.AIR);
            h.runAfterDelay(80, () -> {
                var rated = root.drainSteam(Integer.MAX_VALUE, SIMULATE);
                h.assertTrue(Steam.is(rated) && FluidState.pascal(rated) > 5e6, "Unheld, the boiler makes 6 MPa steam again: " + FluidState.pascal(rated));
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void reliefOnlyVentsFullSteamWithClearOutlet(GameTestHelper h) {
        var base = new BlockPos(6, 3, 8);
        var root = boiler(h, base);
        var valve = base.east().above();
        h.setBlock(valve, CEPressure.SAFETY_VALVE.get().defaultBlockState());
        h.setBlock(valve.above(), net.minecraft.world.level.block.Blocks.STONE);
        var end = (HorizontalTankBlockEntity) h.getBlockEntity(base.east(2));
        var lookup = h.getLevel().registryAccess();
        var tag = end.saveWithoutMetadata(lookup);
        var tank = new net.createkombinat.thermal.ThermalFluidTank(HorizontalTankBlockEntity.STEAM_CAPACITY, ignored -> {}) {
            @Override protected double ratingPascal() { return 6e6; }
        };
        int full = tank.fill(Steam.saturated(6e6, 2000000), EXECUTE);
        tag.put("TubeSteam", tank.writeToNBT(lookup, new net.minecraft.nbt.CompoundTag()));
        end.loadWithComponents(tag, lookup);
        h.runAfterDelay(15, () -> {
            h.assertTrue(root.boilerReading().steamAmount() == full, "Blocked vent retains steam " + full + " actual " + root.boilerReading());
            h.setBlock(valve.above(), net.minecraft.world.level.block.Blocks.AIR);
            var safety = (BoilerSafetyValveBlockEntity) h.getBlockEntity(valve);
            h.assertTrue(safety.lift(.5f) == 0, "Blocked valve stays closed");
            h.runAfterDelay(4, () -> {
                h.assertTrue(safety.lift(.5f) > 0, "Surplus lifts the mouth");
                h.assertTrue(root.boilerReading().steamAmount() == full, "Reserve retained");
                safety.setTargetPascal(1e6);
                h.runAfterDelay(5, () -> {
                    h.assertTrue(safety.lift(.5f) == 1, "Renewed discharge keeps the valve fully raised");
                    int held = root.boilerReading().steamAmount();
                    h.assertTrue(held > 0 && held < full / 2, "Lower set point releases excess steam");
                    port(h, base, Direction.WEST).drain(Integer.MAX_VALUE, EXECUTE);
                    h.runAfterDelay(12, () -> {
                        h.assertTrue(safety.lift(.5f) == 0, "Valve closes after drawdown");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void valveHasNoPortOnAnyBoilerFace(GameTestHelper h) {
        var base = new BlockPos(6, 4, 8);
        h.setBlock(base, CETransport.STAINLESS_BOILER.get().defaultBlockState());
        for (Direction face : Direction.values()) {
            var pos = base.relative(face);
            h.setBlock(pos, CEPressure.SAFETY_VALVE.get().defaultBlockState().setValue(BoilerSafetyValveBlock.FACING, face));
            var valve = (BoilerSafetyValveBlockEntity) h.getBlockEntity(pos);
            h.assertTrue(valve.boiler() == h.getBlockEntity(base), "Flange faces boiler " + face);
            for (Direction side : Direction.values())
                h.assertTrue(port(h, pos, side) == null, "No valve port on " + face);
        }
        h.succeed();
    }
}
