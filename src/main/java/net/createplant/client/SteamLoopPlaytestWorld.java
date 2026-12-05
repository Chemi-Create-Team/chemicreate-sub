package net.createplant.client;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.GsonBuilder;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createplant.block.ExchangerStructure;
import net.createplant.block.entity.ReactorMachineBlockEntity;
import net.createplant.block.HorizontalFluidTankBlock;
import net.createplant.block.entity.HorizontalTankBlockEntity;
import net.createplant.registry.CETransport;
import net.createplant.gametest.ThermalControlGameTests;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.ThermalFluidTank;
import net.createplant.transport.PipeMaterial;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with two closed water loops. A Create tank on four lit blaze burners boils its water into steam; a pump sends the
 * steam along a stainless line to the tube side of a fluid heat exchanger, and the condensate is pumped back into the boiler. Cooling water
 * runs through the exchanger's shell side, warms, goes up to a wet cooling tower (the atomics addon, so run with -Paddons), is cooled there and is
 * pumped back. Both loops are filled once; nothing in them is an infinite source.
 * {@code -Dcreateplant.steamLoopPlaytest} builds it, runs it for a few minutes while the measurements are taken, saves the world and stays open;
 * add {@code -Dcreateplant.steamLoopPlaytestClose} to quit after saving. {@code createplant.steamLoopSeconds} sets the measuring window.
 */
public final class SteamLoopPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(SteamLoopPlaytestWorld.class);
    private static final String WORLD = "createplant-steam-loop-" + System.currentTimeMillis();
    private static final int G = -60, BOILER_WATER = 8000, BOILER_LENGTH = 4, COOLING_WATER = 16_000, SEGMENTS = 6;
    private static final int WINDOW_TICKS = Integer.getInteger("createplant.steamLoopSeconds", 180) * 20, WARMUP_TICKS = System.getProperty("createplant.steamLoopReload") != null ? 400 : 1200;
    /** Set to the name of a saved world to open it and run the same measurements on it, instead of building a new one; nothing is saved. */
    private static final String RELOAD = System.getProperty("createplant.steamLoopReload");
    /** Overview shots of a reloaded world: "x,y,z,yaw,pitch" views separated by ";", saved to screenshots/steam-loop-N.png with the HUD hidden. */
    private static final String[] SHOTS = System.getProperty("createplant.steamLoopShots", "").isEmpty() ? new String[0] : System.getProperty("createplant.steamLoopShots").split(";");
    private static int shot, shotTicks;
    private static final int LOOP_RPM = PlaytestPlant.RPM;
    private static final BlockPos BOILER = new BlockPos(0, G + 1, 0), EXCHANGER = new BlockPos(12, G + 1, 0), TOWER = new BlockPos(34, G, 0);
    private static final BlockPos HOT_LINE_END = TOWER.offset(3, 1, -8);
    private static final int EXCHANGER_LENGTH = 4, TOWER_SIZE = 0;
    private static final String TOWER_STRUCTURE = "net.createplant.atomics.block.CoolingTowerStructure";
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final List<String> FAILED = new ArrayList<>(), SERIES = new ArrayList<>();
    private static final Map<BlockPos, Integer> PUMP_RPM = new java.util.HashMap<>();
    private static PlaytestPlant plant;
    private static volatile String failure;
    private static volatile boolean done;
    private static int phase, ticks;
    private static long serverTicks;
    private static HorizontalTankBlockEntity boiler, outlet;
    private static ReactorMachineBlockEntity exchanger;
    private static BlockPos towerController, hotLineEnd, coldLineStart;
    private static ThermalFluidTank towerHot, towerCold;
    private static int lastWater = -1, lastCold = -1, startWater, minWater = Integer.MAX_VALUE, maxWater, maxSteam, maxExchangerSteam;
    private static final long[] RETURNED = new long[SEGMENTS], BOILED = new long[SEGMENTS], COOLED = new long[SEGMENTS], PULLED = new long[SEGMENTS];
    private static double inSum, outSum, beforeSum, afterSum, maxOut;
    private static int exchangeSamples, towerSamples;

    private SteamLoopPlaytestWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                if (RELOAD != null) mc.createWorldOpenFlows().openWorld(RELOAD, () -> { });
                else mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Create-Plant steam boiler and cooling loops", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 2;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        if (RELOAD != null) attach(server.overworld());
                        else build(server.overworld(), server.getPlayerList().getPlayers().getFirst());
                        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, SteamLoopPlaytestWorld::serverTick);
                    } catch (RuntimeException | ReflectiveOperationException error) {
                        LOG.error("STEAM LOOP PLAYTEST build failed", error);
                        failure = error.toString();
                    }
                });
            } else if (phase == 2 && shot < SHOTS.length) {
                if (++shotTicks == 1) {
                    double[] v = java.util.Arrays.stream(SHOTS[shot].split(",")).mapToDouble(Double::parseDouble).toArray();
                    mc.options.hideGui = true;
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        var player = server.getPlayerList().getPlayers().getFirst();
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                        player.teleportTo(server.overworld(), v[0], v[1], v[2], (float) v[3], (float) v[4]);
                    });
                } else if (shotTicks > 100) {
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, "steam-loop-" + shot + ".png", mc.getMainRenderTarget(), message -> { });
                    shot++;
                    shotTicks = 0;
                    if (shot == SHOTS.length) mc.stop();
                }
            } else if (phase == 2) {
                if (failure != null) throw new IllegalStateException(failure);
                if (!done) return;
                phase = 3;
                ticks = 0;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    if (RELOAD == null) server.saveEverything(false, true, true);
                    server.getPlayerList().getPlayers().getFirst().sendSystemMessage(Component.literal(FAILED.isEmpty()
                        ? "蒸気ループを作り、動作を確認しました。看板で各設備を確認できます。" : "確認できなかった項目：" + String.join(" / ", FAILED)));
                });
            } else if (phase == 3 && ++ticks > 40) {
                phase = 4;
                REPORT.put("failedChecks", FAILED);
                Files.writeString(mc.gameDirectory.toPath().resolve(RELOAD == null ? "steam-loop-playtest-result.json" : "steam-loop-reload-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
                if (FAILED.isEmpty()) LOG.info("STEAM LOOP PLAYTEST VERIFIED: {}", REPORT);
                else LOG.error("STEAM LOOP PLAYTEST FAILED {} CHECKS: {}", FAILED.size(), REPORT);
                if (Boolean.getBoolean("createplant.steamLoopPlaytestClose")) mc.stop();
            }
        } catch (Exception error) {
            phase = -1;
            LOG.error("STEAM LOOP PLAYTEST FAILED: {}", REPORT, error);
            if (Boolean.getBoolean("createplant.steamLoopPlaytestClose")) mc.stop();
        }
    }

    private static void build(ServerLevel level, ServerPlayer player) throws ReflectiveOperationException {
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        plant = new PlaytestPlant(level, G);

        // Boiler: a stainless horizontal tank of four sections, each on a lit burner, holding its one filling of water; it boils at 60 bar.
        var boilerState = CETransport.STAINLESS_BOILER.get().defaultBlockState().setValue(HorizontalFluidTankBlock.AXIS, Direction.Axis.X);
        for (int x = 0; x < BOILER_LENGTH; x++) {
            plant.burner(BOILER.offset(x, -1, 0), BlazeBurnerBlock.HeatLevel.KINDLED);
            plant.put(BOILER.offset(x, 0, 0), boilerState);
        }
        boiler = (HorizontalTankBlockEntity) ((HorizontalTankBlockEntity) level.getBlockEntity(BOILER)).getControllerBE();
        PlaytestPlant.require(boiler.getHeight() == BOILER_LENGTH, "The boiler sections form one tank");
        outlet = (HorizontalTankBlockEntity) level.getBlockEntity(BOILER.east(BOILER_LENGTH - 1));
        boiler.getTankInventory().fill(new FluidStack(Fluids.WATER, BOILER_WATER), IFluidHandler.FluidAction.EXECUTE);

        // Fluid heat exchanger: steam through the tube side west to east, cooling water through the shell side east to west.
        exchanger = ThermalControlGameTests.exchanger(level, EXCHANGER, Direction.EAST, EXCHANGER_LENGTH, ExchangerStructure.Kind.SHELL);
        PlaytestPlant.require(exchanger.formed(), "The heat exchanger forms");

        BlockPos last = EXCHANGER.east(EXCHANGER_LENGTH - 1), shellOut = EXCHANGER.above(), shellIn = last.above();
        BlockPos roof = BOILER.east(BOILER_LENGTH - 1);
        // Loop A: steam from the boiler roof to the tube inlet, condensate from the tube outlet into the boiler's side.
        route(Direction.UP, roof.above(), LOOP_RPM, Direction.EAST, roof.above(3), new BlockPos(10, roof.getY() + 3, 0), new BlockPos(10, EXCHANGER.getY(), 0), EXCHANGER.west());
        BlockPos drain = last.east();
        route(Direction.EAST, drain, LOOP_RPM, Direction.NORTH, drain.south(3), new BlockPos(2, drain.getY(), 3), new BlockPos(2, drain.getY(), 1));

        // The wet cooling tower of the atomics addon, in its smallest size, built cell by cell from the addon's own structure list.
        var tower = tower(level);
        BlockPos hotPort = tower[0], coldPort = tower[1];
        // Loop B: warm water from the shell outlet up and over to the tower's hot port, cooled water from its cold port back to the shell inlet.
        BlockPos hotPipe = hotPort.north(), coldPipe = coldPort.south();
        var hotLine = route(Direction.UP, shellOut, LOOP_RPM, Direction.SOUTH, shellOut.above(2), new BlockPos(shellOut.getX(), shellOut.getY() + 2, hotPipe.getZ() - 2),
            new BlockPos(hotPipe.getX(), shellOut.getY() + 2, hotPipe.getZ() - 2), new BlockPos(hotPipe.getX(), hotPipe.getY(), hotPipe.getZ() - 2), hotPipe);
        hotLineEnd = hotLine.getLast();
        PlaytestPlant.require(hotLineEnd.equals(HOT_LINE_END), "The hot line ends at the tower's hot port");
        coldLineStart = coldPipe;
        route(Direction.SOUTH, coldPipe, LOOP_RPM, Direction.DOWN, new BlockPos(coldPipe.getX(), coldPipe.getY(), 12), new BlockPos(shellIn.getX(), coldPipe.getY(), 12),
            new BlockPos(shellIn.getX(), shellIn.getY() + 1, 12), new BlockPos(shellIn.getX(), shellIn.getY() + 1, 0), shellIn);
        plant.driveAll();
        for (BlockPos[] drive : plant.DRIVES)
            if (level.getBlockEntity(drive[1]) instanceof CreativeMotorBlockEntity motor) motor.generatedSpeed.setValue(PUMP_RPM.getOrDefault(drive[0], LOOP_RPM));

        plant.sign(new BlockPos(-3, G, -2), "蒸気ボイラー");
        plant.sign(new BlockPos(-3, G, 2), "ブレイズバーナー4基(各5MW)");
        plant.sign(new BlockPos(5, G, -1), "蒸気管→");
        plant.sign(new BlockPos(13, G, -2), "熱交換器");
        plant.sign(new BlockPos(9, G, 4), "←復水をボイラーへ");
        plant.sign(new BlockPos(18, G, 13), "←冷却水(冷却塔から)");
        plant.sign(new BlockPos(30, G, -11), "冷却水(熱交換器から)→");
        plant.sign(new BlockPos(TOWER.getX(), G, -12), "湿式冷却塔");

        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        BlockPos spawn = new BlockPos(17, G, 22);
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 180, 5);
        player.setRespawnPosition(Level.OVERWORLD, spawn, 180, true, false);
        level.setDefaultSpawnPos(spawn, 180);
        REPORT.put("world", WORLD);
        REPORT.put("boiler", BOILER.toShortString() + " ～ " + BOILER.east(BOILER_LENGTH - 1).toShortString());
        REPORT.put("heatExchanger", EXCHANGER.toShortString() + " ～ " + last.toShortString());
        REPORT.put("coolingTowerCentre", TOWER.toShortString());
        REPORT.put("pumps", plant.PUMPS.stream().map(BlockPos::toShortString).toList());
    }

    /** A stainless line from a port with its pumps at {@code rpm}; returns its cells. */
    private static List<BlockPos> route(Direction from, BlockPos first, int rpm, Direction into, BlockPos... waypoints) {
        var cells = plant.route(from, first, List.of(waypoints), into);
        for (BlockPos cell : cells) if (plant.PUMPS.contains(cell)) PUMP_RPM.put(cell, rpm);
        return cells;
    }

    /** Builds the smallest tower; returns the hot and cold port cells nearest the centre line on the east side. */
    private static BlockPos[] tower(ServerLevel level) throws ReflectiveOperationException {
        Class<?> structure = Class.forName(TOWER_STRUCTURE);
        var cells = (List<?>) structure.getMethod("cells", int.class).invoke(null, TOWER_SIZE);
        Method offset = null, block = null, role = null;
        BlockPos hot = null, cold = null;
        for (Object cell : cells) {
            if (offset == null) {
                offset = cell.getClass().getMethod("offset");
                block = cell.getClass().getMethod("block");
                role = cell.getClass().getMethod("role");
            }
            BlockPos at = TOWER.offset((BlockPos) offset.invoke(cell));
            String kind = role.invoke(cell).toString();
            level.setBlock(at, (BlockState) ((Block) block.invoke(cell)).defaultBlockState(), Block.UPDATE_CLIENTS);
            if (kind.equals("CONTROLLER")) towerController = at;
            else if (kind.equals("HOT") && at.getX() == TOWER.getX() + 3) hot = at;
            else if (kind.equals("COLD") && at.getX() == TOWER.getX() + 3) cold = at;
        }
        PlaytestPlant.require(towerController != null && hot != null && cold != null, "The tower has its controller and ports");
        PlaytestPlant.require(structure.getMethod("centre", BlockPos.class, int.class).invoke(null, towerController, TOWER_SIZE).equals(TOWER), "The tower stands on its centre");
        // The tower validates a slice a tick and tries its sizes in turn; do it now, so its ports answer before Create's pipes look at them.
        var controller = level.getBlockEntity(towerController);
        var formed = controller.getClass().getMethod("formed");
        var validate = controller.getClass().getMethod("validateSlice");
        for (int pass = 0; pass < 40 && !(boolean) formed.invoke(controller); pass++) validate.invoke(controller);
        PlaytestPlant.require((boolean) formed.invoke(controller), "The cooling tower forms");
        towerTanks(controller);
        towerCold.fill(new FluidStack(Fluids.WATER, COOLING_WATER), IFluidHandler.FluidAction.EXECUTE);
        return new BlockPos[] {hot, cold};
    }

    private static void towerTanks(Object controller) throws ReflectiveOperationException {
        var tank = controller.getClass().getMethod("tank", int.class);
        towerHot = (ThermalFluidTank) tank.invoke(controller, 0);
        towerCold = (ThermalFluidTank) tank.invoke(controller, 1);
    }

    /** Finds the parts of a saved world again, at the places {@link #build} put them. */
    private static void attach(ServerLevel level) throws ReflectiveOperationException {
        boiler = (HorizontalTankBlockEntity) ((HorizontalTankBlockEntity) level.getBlockEntity(BOILER)).getControllerBE();
        outlet = (HorizontalTankBlockEntity) level.getBlockEntity(BOILER.east(BOILER_LENGTH - 1));
        exchanger = (ReactorMachineBlockEntity) level.getBlockEntity(EXCHANGER);
        towerController = TOWER.offset(0, 1, -8);
        hotLineEnd = HOT_LINE_END;
        towerTanks(level.getBlockEntity(towerController));
    }

    private static void check(boolean passed, String what) {
        if (!passed) FAILED.add(what);
    }

    private static double celsius(double kelvin) { return Math.round((kelvin - 273.15) * 100) / 100d; }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        ServerLevel level = event.getServer().overworld();
        try {
            serverTicks++;
            // A cog train sets each pump's turning direction; a positive speed moves fluid toward its front.
            if (plant != null && (serverTicks == 5 || serverTicks == 40)) plant.correctDrives((pos, speed) -> speed < 0);
            long since = serverTicks - WARMUP_TICKS;
            if (since < 0) return;
            if (since == 0) {
                startWater = lastWater = boiler.getTankInventory().getFluidAmount();
                lastCold = towerCold.getFluidAmount();
            }
            if (since >= WINDOW_TICKS) {
                finish(level);
                return;
            }
            sample(level, (int) (since * SEGMENTS / WINDOW_TICKS), since);
        } catch (RuntimeException error) {
            LOG.error("STEAM LOOP PLAYTEST serverTick failed", error);
            failure = error.toString();
        }
    }

    private static void sample(ServerLevel level, int segment, long since) {
        int water = boiler.getTankInventory().getFluidAmount(), cold = towerCold.getFluidAmount();
        if (water > lastWater) RETURNED[segment] += water - lastWater;
        else BOILED[segment] += lastWater - water;
        if (cold > lastCold) COOLED[segment] += cold - lastCold;
        else PULLED[segment] += lastCold - cold;
        lastWater = water;
        lastCold = cold;
        minWater = Math.min(minWater, water);
        maxWater = Math.max(maxWater, water);
        var steam = outlet.steam().getFluidAmount();
        maxSteam = Math.max(maxSteam, steam);
        var thermal = exchanger.thermal();
        maxExchangerSteam = Math.max(maxExchangerSteam, thermal.tank(0).getFluidAmount());
        if (since % 20 != 0) return;
        if (!thermal.tank(3).isEmpty()) {
            double in = towerCold.isEmpty() ? FluidState.AMBIENT_K : towerCold.kelvin(), out = thermal.tank(3).kelvin();
            inSum += in;
            outSum += out;
            maxOut = Math.max(maxOut, out);
            exchangeSamples++;
        }
        var hotLine = PipeMaterial.contents(level.getBlockEntity(hotLineEnd));
        if (!hotLine.isEmpty() && !towerCold.isEmpty()) {
            beforeSum += FluidState.kelvin(hotLine);
            afterSum += towerCold.kelvin();
            towerSamples++;
        }
        if (since % 200 == 0) {
            LOG.info("STEAM LOOP t={}s boiler {} water={} steam={}", since / 20, outlet.status(), water, steam);
        }
        if (since % 600 == 0) SERIES.add(String.format("t=%ds water=%d steam=%d exchangerSteam=%d exchangerCooling=%d/%d towerCold=%d towerHot=%d outlet=%s°C", since / 20, water, steam,
            thermal.tank(0).getFluidAmount(), thermal.tank(2).getFluidAmount(), thermal.tank(3).getFluidAmount(), cold, towerHot.getFluidAmount(),
            thermal.tank(3).isEmpty() ? "-" : celsius(thermal.tank(3).kelvin())));
    }

    private static void finish(ServerLevel level) {
        double seconds = WINDOW_TICKS / 20d;
        long boiled = java.util.Arrays.stream(BOILED).sum(), returned = java.util.Arrays.stream(RETURNED).sum(), pulled = java.util.Arrays.stream(PULLED).sum(), cooled = java.util.Arrays.stream(COOLED).sum();
        int end = boiler.getTankInventory().getFluidAmount();
        double inlet = exchangeSamples == 0 ? 0 : inSum / exchangeSamples, outlet = exchangeSamples == 0 ? 0 : outSum / exchangeSamples;
        double before = towerSamples == 0 ? 0 : beforeSum / towerSamples, after = towerSamples == 0 ? 0 : afterSum / towerSamples;
        REPORT.put("windowSeconds", seconds);
        REPORT.put("series", SERIES);
        REPORT.put("boilerWaterMb", Map.of("start", startWater, "end", end, "min", minWater, "max", maxWater));
        REPORT.put("boilerSteamPeakMb", maxSteam);
        REPORT.put("exchangerSteamBufferPeakMb", maxExchangerSteam);
        REPORT.put("steamMadeWaterMbPerSecond", Math.round(boiled / seconds * 100) / 100d);
        REPORT.put("condensateReturnedMbPerSecond", Math.round(returned / seconds * 100) / 100d);
        REPORT.put("condensateReturnedPerSegmentMb", RETURNED);
        REPORT.put("steamMadePerSegmentMb", BOILED);
        REPORT.put("coolingWaterPulledFromTowerMbPerSecond", Math.round(pulled / seconds * 100) / 100d);
        REPORT.put("cooledWaterReturnedToTowerMbPerSecond", Math.round(cooled / seconds * 100) / 100d);
        REPORT.put("coolingPulledPerSegmentMb", PULLED);
        REPORT.put("coolingReturnedPerSegmentMb", COOLED);
        REPORT.put("exchangerCoolingInletC", celsius(inlet));
        REPORT.put("exchangerCoolingOutletC", celsius(outlet));
        REPORT.put("exchangerCoolingOutletPeakC", celsius(maxOut));
        REPORT.put("towerInletC", celsius(before));
        REPORT.put("towerOutletC", celsius(after));
        REPORT.put("exchangerSamples", exchangeSamples);
        REPORT.put("towerSamples", towerSamples);
        check(boiled > 0 && maxSteam > 0, "ボイラーが蒸気を作っていない");
        check(maxExchangerSteam > 0, "蒸気が熱交換器に届いていない");
        check(returned > 0 && Math.abs(end - startWater) <= Math.max(100, startWater / 20) && minWater >= startWater * 9 / 10, "復水がボイラーに戻らず水位が保てていない");
        check(exchangeSamples > 0 && outlet > inlet + .5 && maxOut < 333.15, "熱交換器の冷却水出口が入口より高く60℃未満になっていない");
        check(towerSamples > 0 && after < before - .5, "冷却塔の出口が入口より低くなっていない");
        for (int i = 0; i < SEGMENTS; i++) check(RETURNED[i] > 0 && BOILED[i] > 0 && PULLED[i] > 0 && COOLED[i] > 0, "区間" + i + "で流れが止まった");
        try {
            if (plant != null) plant.requireNoWear();
        } catch (IllegalStateException error) {
            check(false, error.getMessage());
        }
        done = true;
    }
}
