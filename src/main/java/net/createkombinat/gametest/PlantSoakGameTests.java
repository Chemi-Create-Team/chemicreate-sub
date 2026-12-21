package net.createkombinat.gametest;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import java.util.Arrays;
import java.util.Locale;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.TankBoiler;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.FluidForm;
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

@ExplicitGameTest @GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class PlantSoakGameTests {
    private static final int MAX_TICKS = 360000, TIMED_LIMIT = 50000000, HEARTBEAT = 1200;

    @GameTest(template = "test_fractionation", timeoutTicks = TIMED_LIMIT + 200)
    public static void continuousPlant(GameTestHelper h) {
        int seconds = Integer.getInteger("kombinat.plantSoakSeconds", 0);
        h.assertTrue(seconds >= 0 && seconds <= 18000, "Soak time must be at most five hours");
        int duration = seconds > 0 ? TIMED_LIMIT : Integer.getInteger("kombinat.plantSoakTicks", MAX_TICKS);
        h.assertTrue(seconds > 0 || duration >= HEARTBEAT && duration <= MAX_TICKS, "kombinat.plantSoakTicks must be between 1200 and 360000");
        var level = h.getLevel();
        var oil = DistillationGameTests.build(level, h.absolutePos(new BlockPos(5, 2, 5)), 1, DistillationProfile.REFERENCE_HEIGHT);
        var air = DistillationGameTests.build(level, h.absolutePos(new BlockPos(10, 2, 5)), 1, DistillationProfile.AIR_HEIGHT);
        DistillationGameTests.reflux(air);
        var crude = FluidThermal.at(FluidForm.PREHEATED_CRUDE_OIL.stack(1000), 650);
        var dryAir = FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(), 1000), 100, 130000);
        var recipe = DistillationProfile.fraction("distill_crude");
        int[] oilLayers = {24, 20, 14, 8, 0};
        int[] airLayers = {0, 10, 14};
        var drumAt = new BlockPos(14, 2, 5);
        var drum = HaberBoschGameTests.separator(level, h.absolutePos(drumAt));
        var ammoniaFeed = HaberBoschGameTests.coldLoop(9000);
        var boilerAt = new BlockPos(6, 3, 8);
        var burnerAt = boilerAt.below();
        h.setBlock(boilerAt, AllBlocks.FLUID_TANK.get());
        var tank = (FluidTankBlockEntity) h.getBlockEntity(boilerAt);
        ConnectivityHandler.formMulti(tank);
        var controller = tank.getControllerBE();
        var boiler = TankBoiler.of(controller);
        fire(h, burnerAt);
        var water = PowerPlantGameTests.water(1000, 293.15);

        String[] names = {"crude feed", "naphtha", "gasoline", "kerosene", "diesel", "heavy oil",
            "air feed", "oxygen", "argon", "nitrogen", "loop feed", "liquid ammonia", "recycle gas", "water feed", "steam"};
        long[] totals = new long[names.length], previous = new long[names.length];
        long[] lastHeartbeat = {System.nanoTime()};
        long start = lastHeartbeat[0];
        h.startSequence().thenExecuteFor(duration + 1, () -> {
            long tick = h.getTick();
            if (tick <= 0 || tick > duration) return;
            if ((!oil.ready() || !air.ready()) && tick < 100) return;
            h.assertTrue(oil.ready() && air.ready(), "Distillation columns must remain formed");
            if (tick % 2000 == 0) fire(h, burnerAt);
            if (tick % 20 == 1) {
                totals[0] += DistillationGameTests.inlet(oil, 3).fill(crude, EXECUTE);
                totals[6] += DistillationGameTests.inlet(air, 2).fill(dryAir, EXECUTE);
                totals[10] += port(h, drumAt.above(), Direction.NORTH).fill(ammoniaFeed, EXECUTE);
                totals[13] += port(h, boilerAt, Direction.NORTH).fill(water, EXECUTE);
            }
            if (tick % 5 == 0 || tick == duration) {
                for (int i = 0; i < oilLayers.length; i++) {
                    var outlet = DistillationGameTests.outlet(oil, oilLayers[i]);
                    if (outlet == null) continue;
                    var drawn = outlet.drain(Integer.MAX_VALUE, EXECUTE);
                    h.assertTrue(drawn.isEmpty() || drawn.is(recipe.outputs().get(i).getFluid()), "Wrong crude cut at layer " + oilLayers[i]);
                    totals[i + 1] += drawn.getAmount();
                }
                for (int i = 0; i < airLayers.length; i++) {
                    var outlet = DistillationGameTests.outlet(air, airLayers[i]);
                    if (outlet == null) continue;
                    var drawn = outlet.drain(Integer.MAX_VALUE, EXECUTE);
                    h.assertTrue(drawn.isEmpty() || drawn.is(DistillationProfile.fluid(DistillationProfile.PRODUCT[i])), "Wrong air product at layer " + airLayers[i]);
                    totals[i + 7] += drawn.getAmount();
                }
                var liquid = port(h, drumAt, Direction.DOWN).drain(Integer.MAX_VALUE, EXECUTE);
                h.assertTrue(liquid.isEmpty() || FluidForm.LIQUID_AMMONIA.matches(liquid), "Wrong liquid ammonia product");
                totals[11] += liquid.getAmount();
                var recycle = port(h, drumAt.above(), Direction.UP).drain(Integer.MAX_VALUE, EXECUTE);
                if (!recycle.isEmpty()) {
                    h.assertTrue(GasJunctionGameTests.amountOf(recycle, CEFluids.NITROGEN_GAS.get()) > 0
                        && GasJunctionGameTests.amountOf(recycle, CEFluids.HYDROGEN_GAS.get()) > 0, "Recycle must contain nitrogen and hydrogen");
                }
                totals[12] += recycle.getAmount();
                // An unheated roof exposes water; only draw the steam when the boiler has produced it.
                if (!boiler.steam().isEmpty()) {
                    var steam = port(h, boilerAt, Direction.UP).drain(Integer.MAX_VALUE, EXECUTE);
                    h.assertTrue(Steam.is(steam), "The boiler roof must export steam");
                    totals[14] += steam.getAmount();
                }
            }
            if (tick % HEARTBEAT == 0 || tick == duration) {
                long now = System.nanoTime();
                long interval = tick % HEARTBEAT == 0 ? HEARTBEAT : tick % HEARTBEAT;
                var runtime = Runtime.getRuntime();
                boolean complete = seconds > 0 && now - start >= seconds * 1000000000L;
                if (seconds == 0 || tick == HEARTBEAT || tick % 60000 == 0 || complete)
                    LogUtils.getLogger().info("Plant soak {}/{} ticks, effective TPS {}, heap used/committed/max MiB {}/{}/{}, totals (mB) {} = {}",
                    tick, duration, String.format(Locale.ROOT, "%.2f", interval * 1e9 / (now - lastHeartbeat[0])),
                    (runtime.totalMemory() - runtime.freeMemory()) >> 20, runtime.totalMemory() >> 20, runtime.maxMemory() >> 20,
                    Arrays.toString(names), Arrays.toString(totals));
                lastHeartbeat[0] = now;
                if (interval == HEARTBEAT) {
                    for (int i = 0; i < totals.length; i++) {
                        h.assertTrue(totals[i] > previous[i], names[i] + " made no progress in the last 1200 ticks");
                    }
                    System.arraycopy(totals, 0, previous, 0, totals.length);
                }
                long crudeConsumed = totals[0] - oil.stock(0);
                for (int i = 0; i < oilLayers.length; i++) {
                    double expected = crudeConsumed * (double) recipe.outputs().get(i).getAmount() / recipe.input().getAmount();
                    h.assertTrue(Math.abs(totals[i + 1] + oil.stock(i + 1) - expected) <= 2, "Crude cut balance for " + names[i + 1]);
                }
                h.assertTrue(totals[13] == controller.getTankInventory().getFluidAmount()
                    + (totals[14] + boiler.steam().getFluidAmount()) / Steam.ratio(), "Boiler water and steam must balance");
                h.assertTrue(totals[10] == totals[11] * HaberBoschGameTests.ammoniaRatio() + totals[12]
                    + drum.feed().getAmount() + drum.held().getAmount() + drum.liquid().getAmount() * (long) HaberBoschGameTests.ammoniaRatio()
                    + drum.recycle().getAmount(), "Ammonia loop gas and condensate must balance");
                if (complete) {
                    LogUtils.getLogger().info("Plant soak completed after {} seconds, {} ticks", (now - start) / 1000000000L, tick);
                    h.succeed();
                } else if (tick == duration) {
                    h.assertTrue(seconds == 0, "Tick limit reached before the requested duration");
                }
            }
        }).thenSucceed();
    }

    private static IFluidHandler port(GameTestHelper h, BlockPos relative, Direction side) {
        var handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(relative), side);
        h.assertTrue(handler != null, "Missing fluid port at " + relative + " " + side);
        return handler;
    }

    private static void fire(GameTestHelper h, BlockPos at) {
        h.setBlock(at, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        var burner = (BlazeBurnerBlockEntity) h.getBlockEntity(at);
        var tag = burner.saveWithoutMetadata(h.getLevel().registryAccess());
        tag.putInt("fuelLevel", 1);
        tag.putInt("burnTimeRemaining", 4000);
        burner.loadWithComponents(tag, h.getLevel().registryAccess());
        burner.updateBlockState();
    }
}
