package net.createkombinat.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.GsonBuilder;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.ExchangerStructure;
import net.createkombinat.block.HorizontalFluidTankBlock;
import net.createkombinat.block.entity.HorizontalTankBlockEntity;
import net.createkombinat.block.entity.RadiatorBlockEntity;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.gametest.ThermalControlGameTests;
import net.createkombinat.registry.CEProcessBlocks;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.Steam;
import net.createkombinat.thermal.ThermalFluidTank;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with the closed steam plant: a 3x3x9 stainless horizontal tank boiler on 27 lit blaze burners (135 MW) makes 60 bar steam
 * through its three row outlets; six 12-long shell-and-tube fluid heat exchangers condense it in parallel and the condensate is pumped back into
 * the boiler. Their shell side carries cooling water that goes to two open (core) cooling towers of four cells (3 wide, 4 tall, 12 long) with
 * driven fans, and the cooled water is pumped back. Nothing in the loops is an infinite source; the towers hold their own starting water,
 * of which their evaporation uses a little.
 * {@code -Dkombinat.steamLoopPlaytest} builds it, runs it for a few minutes while the measurements are taken, saves the world and stays open;
 * add {@code -Dkombinat.steamLoopPlaytestClose} to quit after saving. {@code kombinat.steamLoopSeconds} sets the measuring window.
 */
public final class SteamLoopPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(SteamLoopPlaytestWorld.class);
    private static final String WORLD = "kombinat-steam-loop-" + System.currentTimeMillis();
    private static final int G = -60, SEGMENTS = 6;
    private static final int WINDOW_TICKS = Integer.getInteger("kombinat.steamLoopSeconds", 180) * 20;
    private static final int COOLANT_PRIME_TICKS = 400;
    private static final int WARMUP_TICKS = System.getProperty("kombinat.steamLoopReload") != null ? 400 : Integer.getInteger("kombinat.steamLoopWarmup", 1800);
    /** Set to the name of a saved world to open it and run the same measurements on it, instead of building a new one; nothing is saved. */
    private static final String RELOAD = System.getProperty("kombinat.steamLoopReload");
    /** Overview shots of a reloaded world: "x,y,z,yaw,pitch" views separated by ";", saved to screenshots/steam-loop-N.png with the HUD hidden. */
    private static final String[] SHOTS = System.getProperty("kombinat.steamLoopShots", "").isEmpty() ? new String[0] : System.getProperty("kombinat.steamLoopShots").split(";");
    private static int shot, shotTicks;
    private static final int PUMP_RPM = 256, FAN_RPM = Integer.getInteger("kombinat.steamLoopFanRpm", 256);
    private static final int BOILER_LENGTH = 9, BOILER_WATER = 150_000, TOWER_WATER = 120_000, EXCHANGERS = 6, EXCHANGER_LENGTH = 12, CELLS = 4;
    private static final int[] TOWER_Z = {-3, -7, -11, -15};
    private static final int EXCHANGER_X = 14, EXCHANGER_Z = 7, TOWER_X = 14;
    private static final BlockPos BOILER = new BlockPos(-2, G + 1, 7);
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final List<String> FAILED = new ArrayList<>(), SERIES = new ArrayList<>();
    private static final Map<BlockPos, EnumSet<Direction>> PIPES = new LinkedHashMap<>();
    private static final Map<BlockPos, Direction> PUMPS = new LinkedHashMap<>();
    private static PlaytestPlant plant;
    private static volatile String failure;
    private static volatile boolean done;
    private static int phase, ticks;
    private static long serverTicks;
    private static HorizontalTankBlockEntity boiler;
    private static ServerLevel world;
    private static final HorizontalTankBlockEntity[] ENDS = new HorizontalTankBlockEntity[3];
    private static final ReactorMachineBlockEntity[] EX = new ReactorMachineBlockEntity[EXCHANGERS];
    private static final RadiatorBlockEntity[][] TOWERS = new RadiatorBlockEntity[TOWER_Z.length][CELLS];
    private static Method leader;
    private static Field inputField, outputField;
    private static int lastWater = -1, startWater, minWater = Integer.MAX_VALUE, maxWater, maxSteam, startStore, ratio;
    private static final long[] RETURNED = new long[SEGMENTS], BOILED = new long[SEGMENTS], FLOWED = new long[SEGMENTS];
    private static final List<Integer> SECOND_STEAM = new ArrayList<>();
    private static long madeTicks, madeSecond;
    private static double heatSum, flowSum, towerInSum, towerOutSum, maxTowerIn, exchangerInSum, exchangerOutSum, maxExchangerOut;
    private static long heatSamples, flowSamples, towerSamples, exchangerSamples;
    private static final double[] STEAM_FLOW = new double[EXCHANGERS], COOLANT_FLOW = new double[EXCHANGERS], LEAK_PEAK = new double[EXCHANGERS];
    private static final double[] ROW_FLOW = new double[TOWER_Z.length];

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
                    new LevelSettings("Kombinat steam boiler and cooling loops", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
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
                if (Boolean.getBoolean("kombinat.steamLoopPlaytestClose")) mc.stop();
            }
        } catch (Exception error) {
            phase = -1;
            LOG.error("STEAM LOOP PLAYTEST FAILED: {}", REPORT, error);
            if (Boolean.getBoolean("kombinat.steamLoopPlaytestClose")) mc.stop();
        }
    }


    private static BlockPos exchanger(int i) { return new BlockPos(EXCHANGER_X, G, EXCHANGER_Z + 2 * i); }

    private static BlockPos towerCell(int row, int cell) { return new BlockPos(TOWER_X + 3 * cell, G + 2, TOWER_Z[row]); }

    private static void build(ServerLevel level, ServerPlayer player) throws ReflectiveOperationException {
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        plant = new PlaytestPlant(level, G);
        world = level;

        // Boiler: a 3x3x9 stainless horizontal tank that boils at 60 bar. Fire its burners after the cooling water arrives.
        var boilerState = CETransport.STAINLESS_BOILER.get().defaultBlockState().setValue(HorizontalFluidTankBlock.AXIS, Direction.Axis.X);
        for (int x = 0; x < BOILER_LENGTH; x++) for (int z = 0; z < 3; z++) {
            for (int y = 0; y < 3; y++) plant.put(BOILER.offset(x, y, z), boilerState);
            plant.burner(BOILER.offset(x, -1, z), BlazeBurnerBlock.HeatLevel.NONE);
        }
        attach(level);
        PlaytestPlant.require(boiler.getHeight() == BOILER_LENGTH && boiler.getWidth() == 3, "The boiler is one 3x3x9 tank");
        boiler.getTankInventory().fill(new FluidStack(Fluids.WATER, BOILER_WATER), IFluidHandler.FluidAction.EXECUTE);

        // Fluid heat exchangers: steam through the tube side west to east, cooling water through the shell side east to west.
        for (int i = 0; i < EXCHANGERS; i++) {
            EX[i] = ThermalControlGameTests.exchanger(level, exchanger(i), Direction.EAST, EXCHANGER_LENGTH, ExchangerStructure.Kind.SHELL);
            PlaytestPlant.require(EX[i].formed(), "The heat exchanger " + i + " forms");
        }
        for (int row = 0; row < TOWER_Z.length; row++) tower(level, row);
        attach(level);

        // Steam: each of the boiler's three rows has its own east-face outlet and pump, and its line splits to two exchangers, so every row condenses its own 45 MW.
        for (int row = 0; row < 3; row++) {
            int za = exchanger(2 * row).getZ(), zb = exchanger(2 * row + 1).getZ(), turn = row == 1 ? 11 : 12;
            BlockPos port = new BlockPos(7, G + 1 + row, 7 + row);
            pump(port.east(1 + row), Direction.EAST);
            lay(Direction.EAST, Direction.EAST, port, new BlockPos(turn, G + 1 + row, 7 + row), new BlockPos(turn, G + 1 + row, za), new BlockPos(turn, G, za), new BlockPos(13, G, za));
            lay(null, Direction.EAST, new BlockPos(turn, G + 1 + row, za), new BlockPos(turn, G + 1 + row, zb), new BlockPos(turn, G, zb), new BlockPos(13, G, zb));
        }
        // Condensate: a pump at each tube outlet, one header, and a return line to the boiler's south face with a pump every 14 blocks.
        int lastZ = exchanger(EXCHANGERS - 1).getZ();
        for (int i = 0; i < EXCHANGERS; i++) {
            int z = exchanger(i).getZ();
            pump(new BlockPos(27, G, z), Direction.EAST);
            lay(Direction.EAST, null, new BlockPos(26, G, z), new BlockPos(28, G, z));
        }
        pump(new BlockPos(28, G, lastZ + 2), Direction.SOUTH);
        pump(new BlockPos(20, G, lastZ + 4), Direction.WEST);
        pump(new BlockPos(8, G, lastZ + 4), Direction.WEST);
        pump(new BlockPos(4, G, lastZ), Direction.NORTH);
        lay(null, Direction.NORTH, new BlockPos(28, G, exchanger(0).getZ()), new BlockPos(28, G, lastZ + 4), new BlockPos(4, G, lastZ + 4), new BlockPos(4, G, 10), new BlockPos(4, G + 1, 10));
        // Warm cooling water: a pump on each shell outlet (west end), a header and one trunk pump to the tower inlets.
        for (int i = 0; i < EXCHANGERS; i++) {
            int z = exchanger(i).getZ();
            pump(new BlockPos(14, G + 2, z), Direction.UP);
            lay(Direction.UP, null, new BlockPos(14, G + 1, z), new BlockPos(14, G + 3, z));
        }
        // Keep the farthest shell outlet and the next trunk pump within the 16-block pump range.
        pump(new BlockPos(14, G + 3, 5), Direction.NORTH);
        pump(new BlockPos(12, G + 4, -6), Direction.NORTH);
        int lastRow = TOWER_Z[TOWER_Z.length - 1];
        lay(null, null, new BlockPos(14, G + 3, lastZ), new BlockPos(14, G + 3, 1), new BlockPos(12, G + 3, 1), new BlockPos(12, G + 4, 1), new BlockPos(12, G + 4, lastRow));
        for (int zc : TOWER_Z) lay(null, Direction.EAST, new BlockPos(12, G + 4, zc));
        // Cooled water: a pump on each tower outlet (east end), one header and a trunk pump to the shell inlets (east end).
        for (int zc : TOWER_Z) {
            pump(new BlockPos(26, G + 2, zc), Direction.EAST);
            lay(Direction.EAST, null, new BlockPos(25, G + 2, zc), new BlockPos(27, G + 2, zc));
        }
        pump(new BlockPos(27, G + 2, -9), Direction.SOUTH);
        // Include the bends down to the farthest shell inlet in the pump's reach.
        pump(new BlockPos(27, G + 2, 6), Direction.SOUTH);
        lay(null, null, new BlockPos(27, G + 2, lastRow), new BlockPos(27, G + 2, lastZ));
        for (int i = 0; i < EXCHANGERS; i++) {
            int z = exchanger(i).getZ();
            lay(Direction.UP, null, new BlockPos(25, G + 1, z), new BlockPos(25, G + 2, z), new BlockPos(27, G + 2, z));
        }
        placePipes(level);
        for (var pump : PUMPS.entrySet()) drive(level, pump.getKey(), pump.getValue());

        // Fill the towers with cold water; the open towers have no make-up port, so this is the loop's whole stock besides the pipes.
        for (int row = 0; row < TOWER_Z.length; row++) {
            BlockPos inlet = towerCell(row, 0).offset(-1, 2, 0);
            var port = level.getCapability(Capabilities.FluidHandler.BLOCK, inlet, Direction.WEST);
            PlaytestPlant.require(port != null && port.fill(new FluidStack(Fluids.WATER, TOWER_WATER), IFluidHandler.FluidAction.EXECUTE) == TOWER_WATER, "The tower " + row + " takes its water");
        }
        plant.sign(new BlockPos(-5, G, 5), "蒸気ボイラー 3x3x9 (ステンレス・60bar)");
        plant.sign(new BlockPos(-5, G, 11), "ブレイズバーナー27基 (各5MW=135MW)");
        plant.sign(new BlockPos(10, G, 2), "蒸気管(60bar)→");
        plant.sign(new BlockPos(19, G, 2), "流体熱交換器 x" + EXCHANGERS + " (長さ12・並列)");
        plant.sign(new BlockPos(17, G, lastZ + 3), "←復水をボイラーへ(閉ループ)");
        plant.sign(new BlockPos(29, G, 8), "冷却水(塔→熱交換器)");
        plant.sign(new BlockPos(11, G, -2), "温水(熱交換器→塔)→");
        plant.sign(new BlockPos(19, G, TOWER_Z[0] + 3), "水冷式冷却塔(開放式) 3x4x12");
        plant.sign(new BlockPos(19, G, TOWER_Z[TOWER_Z.length - 1] - 3), "水冷式冷却塔(開放式) 3x4x12");

        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        BlockPos spawn = new BlockPos(14, G, lastZ + 8);
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 180, 5);
        player.setRespawnPosition(Level.OVERWORLD, spawn, 180, true, false);
        level.setDefaultSpawnPos(spawn, 180);
        REPORT.put("world", WORLD);
        REPORT.put("boiler", BOILER.toShortString() + " ～ " + BOILER.offset(BOILER_LENGTH - 1, 2, 2).toShortString());
        REPORT.put("heatExchangers", java.util.stream.IntStream.range(0, EXCHANGERS).mapToObj(i -> exchanger(i).toShortString() + " ～ " + exchanger(i).east(EXCHANGER_LENGTH - 1).toShortString()).toList());
        REPORT.put("towers", java.util.stream.IntStream.range(0, TOWER_Z.length).mapToObj(r -> towerCell(r, 0).toShortString() + " ～ " + towerCell(r, CELLS - 1).toShortString() + " (cell centres)").toList());
        REPORT.put("pumps", PUMPS.keySet().stream().map(BlockPos::toShortString).toList());
    }

    private static void pump(BlockPos at, Direction facing) { PUMPS.put(at, facing); }

    /**
     * A stainless line through the corner cells, straight between them. Its first cell leaves a port through {@code from} and its last enters one through
     * {@code into}; a null end joins another line there. Cells shared by several lines become junctions.
     */
    private static void lay(Direction from, Direction into, BlockPos... corners) {
        var cells = new ArrayList<BlockPos>();
        cells.add(corners[0]);
        for (int i = 1; i < corners.length; i++) {
            BlockPos at = cells.getLast(), target = corners[i];
            PlaytestPlant.require(at.getX() == target.getX() && at.getY() == target.getY() || at.getX() == target.getX() && at.getZ() == target.getZ()
                || at.getY() == target.getY() && at.getZ() == target.getZ(), "A straight segment from " + at.toShortString() + " to " + target.toShortString());
            while (!at.equals(target)) {
                at = at.offset(Integer.signum(target.getX() - at.getX()), Integer.signum(target.getY() - at.getY()), Integer.signum(target.getZ() - at.getZ()));
                cells.add(at);
            }
        }
        for (int i = 0; i < cells.size(); i++) {
            var sides = PIPES.computeIfAbsent(cells.get(i), cell -> EnumSet.noneOf(Direction.class));
            if (i == 0 && from != null) sides.add(from.getOpposite());
            if (i > 0) sides.add(Direction.fromDelta(cells.get(i - 1).getX() - cells.get(i).getX(), cells.get(i - 1).getY() - cells.get(i).getY(), cells.get(i - 1).getZ() - cells.get(i).getZ()));
            if (i < cells.size() - 1) sides.add(Direction.fromDelta(cells.get(i + 1).getX() - cells.get(i).getX(), cells.get(i + 1).getY() - cells.get(i).getY(), cells.get(i + 1).getZ() - cells.get(i).getZ()));
            if (i == cells.size() - 1 && into != null) sides.add(into);
        }
    }

    /** Places every laid cell: a pump where one was set, an encased pipe where a closed side meets another line or a port, else an open stainless pipe. */
    private static void placePipes(ServerLevel level) {
        for (var line : PIPES.entrySet()) {
            BlockPos cell = line.getKey();
            if (PUMPS.containsKey(cell)) {
                plant.put(cell, BuiltInRegistries.BLOCK.get(CreateKombinat.location("stainless_steel_pump")).defaultBlockState().setValue(BlockStateProperties.FACING, PUMPS.get(cell)));
                plant.PUMPS.add(cell);
                continue;
            }
            var open = line.getValue();
            PlaytestPlant.require(level.getBlockState(cell).isAir(), "The line crosses " + level.getBlockState(cell) + " at " + cell.toShortString());
            boolean crowded = false;
            for (Direction side : Direction.values()) {
                if (open.contains(side)) continue;
                BlockPos beside = cell.relative(side);
                crowded |= PIPES.containsKey(beside) || level.getBlockState(beside).getBlock() instanceof FluidPipeBlock
                    || level.getCapability(Capabilities.FluidHandler.BLOCK, beside, side.getOpposite()) != null;
            }
            BlockState state;
            if (crowded) {
                state = CETransport.STAINLESS_ENCASED_PIPE.get().defaultBlockState();
                for (Direction side : Direction.values()) state = state.setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side), open.contains(side));
            } else {
                state = CETransport.STAINLESS_PIPE.get().defaultBlockState();
                for (Direction side : Direction.values()) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), open.contains(side));
            }
            plant.put(cell, state);
        }
    }

    /** Turns a pump through a cog beside it and a motor beyond the cog; the cog touches no other cog or pump, which would turn with it. */
    private static void drive(ServerLevel level, BlockPos pump, Direction facing) {
        var axis = facing.getAxis();
        for (Direction side : new Direction[] {Direction.UP, Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH, Direction.DOWN}) {
            if (side.getAxis() == axis) continue;
            BlockPos cog = pump.relative(side);
            if (!level.getBlockState(cog).isAir() || meshes(level, cog, pump)) continue;
            for (var along : new Direction[] {Direction.get(Direction.AxisDirection.POSITIVE, axis), Direction.get(Direction.AxisDirection.NEGATIVE, axis)}) {
                BlockPos motor = cog.relative(along);
                if (!level.getBlockState(motor).isAir()) continue;
                plant.put(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
                plant.motor(motor, along.getOpposite(), PUMP_RPM);
                plant.DRIVES.add(new BlockPos[] {pump, motor});
                return;
            }
        }
        throw new IllegalStateException("No room to drive the pump at " + pump.toShortString());
    }

    private static boolean meshes(ServerLevel level, BlockPos cog, BlockPos own) {
        for (Direction side : Direction.values()) {
            BlockPos beside = cog.relative(side);
            if (!beside.equals(own) && level.getBlockState(beside).getBlock() instanceof IRotate) return true;
        }
        return false;
    }

    /** An open cooling tower row of four cells along X, each with its own creative motor and shaft under it; the cells join into one row. */
    private static void tower(ServerLevel level, int row) {
        for (int cell = 0; cell < CELLS; cell++) {
            BlockPos centre = towerCell(row, cell);
            plant.put(centre.below(), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
            plant.motor(centre.below(2), Direction.UP, FAN_RPM);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 4; y++)
                plant.put(centre.offset(x, y, z), y < 3 ? CEProcessBlocks.OPEN_COOLING_RADIATOR.get().defaultBlockState().setValue(CoolerRadiatorBlock.FACING, Direction.WEST)
                    : x == 0 && z == 0 ? CEProcessBlocks.COOLING_FAN.get().defaultBlockState() : CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState());
        }
        for (int pass = 0; pass < 2; pass++) for (int cell = 0; cell < CELLS; cell++) ((RadiatorBlockEntity) level.getBlockEntity(towerCell(row, cell))).lazyTick();
    }

    /** Finds the parts of the plant again, at the places {@link #build} put them. */
    private static void attach(ServerLevel level) {
        try {
            leader = RadiatorBlockEntity.class.getDeclaredMethod("leader");
            inputField = RadiatorBlockEntity.class.getDeclaredField("input");
            outputField = RadiatorBlockEntity.class.getDeclaredField("output");
            leader.setAccessible(true);
            inputField.setAccessible(true);
            outputField.setAccessible(true);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        boiler = (HorizontalTankBlockEntity) ((HorizontalTankBlockEntity) level.getBlockEntity(BOILER)).getControllerBE();
        for (int z = 0; z < 3; z++) ENDS[z] = (HorizontalTankBlockEntity) level.getBlockEntity(BOILER.offset(BOILER_LENGTH - 1, 0, z));
        for (int i = 0; i < EXCHANGERS; i++) if (level.getBlockEntity(exchanger(i)) instanceof ReactorMachineBlockEntity machine) EX[i] = machine;
        for (int row = 0; row < TOWER_Z.length; row++) for (int cell = 0; cell < CELLS; cell++)
            if (level.getBlockEntity(towerCell(row, cell)) instanceof RadiatorBlockEntity radiator) TOWERS[row][cell] = radiator;
        world = level;
        ratio = Steam.ratio();
    }

    private static ThermalFluidTank rowTank(int row, boolean input) {
        try {
            Object lead = leader.invoke(TOWERS[row][0]);
            return (ThermalFluidTank) (input ? inputField : outputField).get(lead);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void check(boolean passed, String what) {
        if (!passed) FAILED.add(what);
    }

    private static double celsius(double kelvin) { return Math.round((kelvin - 273.15) * 100) / 100d; }

    private static double round(double value) { return Math.round(value * 100) / 100d; }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        ServerLevel level = event.getServer().overworld();
        try {
            serverTicks++;
            // A cog train sets each pump's turning direction; a positive speed moves fluid toward its front.
            if (plant != null && (serverTicks == 5 || serverTicks == 40)) plant.correctDrives((pos, speed) -> speed < 0);
            if (plant != null && serverTicks == COOLANT_PRIME_TICKS) {
                var coolant = new ArrayList<Integer>();
                for (int i = 0; i < EXCHANGERS; i++) {
                    var inlet = EX[i].thermal().tank(2);
                    coolant.add(inlet.getFluidAmount());
                    check(inlet.getFluidAmount() >= EX[i].thermal().flowPerStep() && FluidState.liquidWater(inlet.getFluid()),
                        "熱交換器" + i + "に起動前の冷却水が届いていない");
                }
                REPORT.put("coolantBeforeFiringMb", coolant);
                for (int x = 0; x < BOILER_LENGTH; x++) for (int z = 0; z < 3; z++)
                    plant.burner(BOILER.offset(x, -1, z), BlazeBurnerBlock.HeatLevel.KINDLED);
            }
            long since = serverTicks - WARMUP_TICKS - (plant == null ? 0 : COOLANT_PRIME_TICKS);
            if (since < 0) return;
            if (since == 0) {
                startWater = lastWater = boiler.getTankInventory().getFluidAmount();
                for (int row = 0; row < TOWER_Z.length; row++) startStore += rowTank(row, true).getFluidAmount() + rowTank(row, false).getFluidAmount();
            }
            if (since >= WINDOW_TICKS) {
                finish();
                return;
            }
            sample((int) (since * SEGMENTS / WINDOW_TICKS), since);
        } catch (RuntimeException error) {
            LOG.error("STEAM LOOP PLAYTEST serverTick failed", error);
            failure = error.toString();
        }
    }

    private static void sample(int segment, long since) {
        int water = boiler.getTankInventory().getFluidAmount(), steam = 0;
        if (water > lastWater) RETURNED[segment] += water - lastWater;
        else BOILED[segment] += lastWater - water;
        lastWater = water;
        minWater = Math.min(minWater, water);
        maxWater = Math.max(maxWater, water);
        double heat = 0;
        int made = 0;
        for (var end : ENDS) {
            steam += end.steam().getFluidAmount();
            heat += end.heatWatts();
            made += end.steamMade();
        }
        if (made > 0) madeTicks++;
        madeSecond += made;
        if (since % 20 == 19) {
            SECOND_STEAM.add((int) madeSecond);
            madeSecond = 0;
        }
        maxSteam = Math.max(maxSteam, steam);
        heatSum += heat;
        heatSamples++;
        for (int i = 0; i < EXCHANGERS; i++) {
            var thermal = EX[i].thermal();
            STEAM_FLOW[i] += thermal.coldFlow();
            COOLANT_FLOW[i] += thermal.hotFlow();
            var out = thermal.tank(1);
            if (!out.isEmpty() && FluidState.gas(out.getFluid())) LEAK_PEAK[i] = Math.max(LEAK_PEAK[i], out.getFluidAmount());
        }
        for (int row = 0; row < TOWER_Z.length; row++) for (int cell = 0; cell < CELLS; cell++) {
            ROW_FLOW[row] += TOWERS[row][cell].actualFlow();
            FLOWED[segment] += TOWERS[row][cell].actualFlow();
        }
        if (since % 20 != 0) return;
        for (int i = 0; i < EXCHANGERS; i++) {
            var thermal = EX[i].thermal();
            if (thermal.tank(2).isEmpty() || thermal.tank(3).isEmpty()) continue;
            exchangerInSum += thermal.tank(2).kelvin();
            exchangerOutSum += thermal.tank(3).kelvin();
            maxExchangerOut = Math.max(maxExchangerOut, thermal.tank(3).kelvin());
            exchangerSamples++;
        }
        for (int row = 0; row < TOWER_Z.length; row++) {
            var in = rowTank(row, true);
            var out = rowTank(row, false);
            if (in.isEmpty() || out.isEmpty()) continue;
            towerInSum += in.kelvin();
            towerOutSum += out.kelvin();
            maxTowerIn = Math.max(maxTowerIn, in.kelvin());
            towerSamples++;
        }
        if (since % 200 == 0) LOG.info("STEAM LOOP t={}s boiler {} water={} steam={} heat={}kW", since / 20, ENDS[0].status(), water, steam, heat);
        if (since % 600 == 0) SERIES.add(String.format("t=%ds water=%d steam=%d heat=%.0fkW towerIn=%s towerOut=%s", since / 20, water, steam, heat,
            rowTank(0, true).isEmpty() ? "-" : celsius(rowTank(0, true).kelvin()) + "°C", rowTank(0, false).isEmpty() ? "-" : celsius(rowTank(0, false).kelvin()) + "°C"));
    }

    private static void finish() {
        double seconds = WINDOW_TICKS / 20d;
        long boiled = java.util.Arrays.stream(BOILED).sum(), returned = java.util.Arrays.stream(RETURNED).sum();
        int end = boiler.getTankInventory().getFluidAmount(), store = 0;
        for (int row = 0; row < TOWER_Z.length; row++) store += rowTank(row, true).getFluidAmount() + rowTank(row, false).getFluidAmount();
        double megawatts = heatSamples == 0 ? 0 : heatSum / heatSamples / 1000;
        double kilojoulesPerKg = HorizontalTankBlockEntity.boilJoulesPerMb(boiler.getTankInventory().getFluid(), Steam.saturated(60e5, 1)) * ratio;
        double[] steamKg = new double[EXCHANGERS], coolant = new double[EXCHANGERS], rowFlow = new double[TOWER_Z.length];
        double totalSteamKg = 0, totalCoolant = 0, peakLeak = 0;
        for (int i = 0; i < EXCHANGERS; i++) {
            steamKg[i] = round(STEAM_FLOW[i] / WINDOW_TICKS * 4 / ratio);
            coolant[i] = round(COOLANT_FLOW[i] / WINDOW_TICKS * 4);
            totalSteamKg += steamKg[i];
            totalCoolant += coolant[i];
            peakLeak = Math.max(peakLeak, LEAK_PEAK[i]);
        }
        double totalRow = 0;
        for (int row = 0; row < TOWER_Z.length; row++) {
            rowFlow[row] = round(ROW_FLOW[row] / WINDOW_TICKS * 4);
            totalRow += rowFlow[row];
        }
        REPORT.put("windowSeconds", seconds);
        REPORT.put("series", SERIES);
        REPORT.put("boilerWaterMb", Map.of("start", startWater, "end", end, "min", minWater, "max", maxWater));
        REPORT.put("boilerSteamPeakMb", maxSteam);
        REPORT.put("steamMadePerSecondMb", Map.of("min", SECOND_STEAM.stream().mapToInt(Integer::intValue).min().orElse(0), "max", SECOND_STEAM.stream().mapToInt(Integer::intValue).max().orElse(0), "ticksWithSteam", madeTicks + "/" + WINDOW_TICKS));
        REPORT.put("boilerHeatMegawatts", round(megawatts));
        REPORT.put("steamMadeWaterMbPerSecondFromHeat", round(megawatts * 1000 / kilojoulesPerKg));
        REPORT.put("steamMadeWaterMbPerSecondFromLevel", round(boiled / seconds));
        REPORT.put("condensateReturnedMbPerSecondFromLevel", round(returned / seconds));
        REPORT.put("steamCondensedPerExchangerKgPerSecond", steamKg);
        REPORT.put("steamCondensedTotalKgPerSecond", round(totalSteamKg));
        REPORT.put("coolantPerExchangerMbPerSecond", coolant);
        REPORT.put("coolantTotalMbPerSecond", round(totalCoolant));
        REPORT.put("steamLeftUncondensedPeakMb", peakLeak);
        REPORT.put("steamLeftUncondensedPeakPerExchangerMb", LEAK_PEAK);
        REPORT.put("towerRowFlowMbPerSecond", rowFlow);
        REPORT.put("exchangerCoolingInletC", celsius(exchangerSamples == 0 ? 0 : exchangerInSum / exchangerSamples));
        REPORT.put("exchangerCoolingOutletC", celsius(exchangerSamples == 0 ? 0 : exchangerOutSum / exchangerSamples));
        REPORT.put("exchangerCoolingOutletPeakC", celsius(maxExchangerOut));
        REPORT.put("towerInletC", celsius(towerSamples == 0 ? 0 : towerInSum / towerSamples));
        REPORT.put("towerInletPeakC", celsius(maxTowerIn));
        REPORT.put("towerOutletC", celsius(towerSamples == 0 ? 0 : towerOutSum / towerSamples));
        REPORT.put("towerWaterStoreMb", Map.of("start", startStore, "end", store, "lossMbPerSecond", round((startStore - store) / seconds)));
        REPORT.put("heatRemovedByCoolantMegawatts", round(totalCoolant * 4.18 * (exchangerOutSum - exchangerInSum) / Math.max(1, exchangerSamples) / 1000));
        check(megawatts > 0.9 * 135 && madeTicks > 0, "ボイラーが135 MWの90%以上で蒸気を作っていない");
        check(totalSteamKg > 0.9 * megawatts * 1000 / kilojoulesPerKg, "熱交換器が蒸気の全量を凝縮していない");
        check(peakLeak == 0, "凝縮しきれない蒸気が熱交換器から出ている");
        check(Math.abs(end - startWater) <= Math.max(300, startWater / 50) && minWater >= startWater * 19 / 20, "復水がボイラーに戻らず水位が保てていない");
        check(maxTowerIn <= 333.15, "冷却塔の入口が60℃を超えた");
        for (int i = 0; i < EXCHANGERS; i++) check(steamKg[i] > 0 && coolant[i] > 0, "熱交換器" + i + "が動いていない");
        for (int row = 0; row < TOWER_Z.length; row++) check(rowFlow[row] > 0, "冷却塔" + row + "に水が流れていない");
        check(madeTicks == WINDOW_TICKS, "ボイラーが蒸気を作らないtickがある");
        for (int i = 0; i < SEGMENTS; i++) check(RETURNED[i] > 0 && BOILED[i] > 0 && FLOWED[i] > 0, "区間" + i + "で流れが止まった");
        try {
            for (var cell : PIPES.keySet()) {
                var wear = world.getBlockEntity(cell) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity smart ? smart.getBehaviour(net.createkombinat.transport.ContainmentWear.TYPE) : null;
                if (wear != null && wear.wear() != 0) check(false, "配管 " + cell.toShortString() + " が摩耗している: " + wear.reason());
            }
        } catch (IllegalStateException error) {
            check(false, error.getMessage());
        }
        done = true;
    }
}
