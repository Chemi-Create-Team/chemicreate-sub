package net.createkombinat.client;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.GsonBuilder;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import net.createkombinat.block.entity.InstrumentBoardBlockEntity;
import net.createkombinat.registry.CEHeating;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.gametest.DistillationGameTests;
import net.createkombinat.registry.CEPetroFluids;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with a crude oil distillation plant: crude from a creative tank is pumped into a Create fluid tank over blaze
 * burners, which heats it to the preheated state, and on into a 25-layer distillation column; each of the five cuts (naphtha, gasoline, kerosene,
 * diesel, heavy oil) leaves the column's north face, runs down a riser that hugs the column to the floor and ends in its own tank. Everything
 * stands on the ground within a few blocks of the column. {@code -Dkombinat.oilDistillationPlaytest} builds it, runs it until every tank holds
 * its product, checks the lines and saves the world for play.
 */
public final class OilDistillationPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(OilDistillationPlaytestWorld.class);
    private static final String WORLD = "kombinat-oil-distillation-" + System.currentTimeMillis();
    private static final int TIMEOUT = 24_000, Y = -60, MIN_MB = 500, PLAYTEST_TICK_RATE = 100;
    private static final String RECIPE = "distill_crude";
    private static final String[] LABELS = {"ナフサ", "ガソリン", "灯油", "軽油", "重油"};
    private static final BlockPos COLUMN = at(0, 0, 0), SUPPLY = at(5, 0, -5), HEATER = at(5, 1, 0);
    /** Per cut, from the top of the column down: its layer, the floor cell of its two-block tank, and its sign beside the tank turned to read from the south or the west. */
    private static final int[] LAYERS = {24, 20, 14, 8, 0}, SIGN_ROTATIONS = {0, 0, 0, 4, 0};
    private static final BlockPos[] TANKS = {at(1, 0, 2), at(-2, 0, 0), at(2, 0, -1), at(-2, 0, -1), at(0, 0, -5)};
    private static final Direction[] SIGN_SIDES = {Direction.WEST, Direction.SOUTH, Direction.EAST, Direction.NORTH, Direction.WEST};
    private static final BlockPos BOARD = at(9, 0, 1);
    private static final String[] SHOTS = {"overview", "closeup", "board"};
    private static final double[][] VIEWS = {{-12, 10, 23, 4, 8, 0}, {1.5, 2.2, 6.5, 1.5, 0, 3.2}, {12.5, 1.86, 7.2, 12.5, 1.86, 1}};
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final List<FluidStack> PRODUCTS = new ArrayList<>();
    private static PlaytestPlant plant;
    private static volatile String failure;
    private static volatile boolean done;
    private static int phase, ticks;
    private static long serverTicks;

    private OilDistillationPlaytestWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Kombinat oil distillation", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 2;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        build(server.overworld(), server.getPlayerList().getPlayers().getFirst());
                        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, OilDistillationPlaytestWorld::serverTick);
                    } catch (RuntimeException error) {
                        LOG.error("OIL DISTILLATION build failed", error);
                        failure = error.toString();
                    }
                });
            } else if (phase == 2) {
                if (failure != null) throw new IllegalStateException(failure);
                if (!done) return;
                phase = 3;
                ticks = 0;
                mc.options.hideGui = true;
                mc.options.fov().set(70);
                look(mc, VIEWS[0]);
            } else if (phase == 3 && ++ticks % 60 == 0 && ticks / 60 <= SHOTS.length) {
                int shot = ticks / 60 - 1;
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "oil-distillation-" + SHOTS[shot] + ".png", mc.getMainRenderTarget(), message -> { });
                if (shot + 1 < SHOTS.length) look(mc, VIEWS[shot + 1]);
                else {
                    BlockPos spawn = new BlockPos(8, Y, 12);
                    view(mc, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 150, 15);
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> server.saveEverything(false, true, true));
                }
            } else if (phase == 3 && ticks > 60 * SHOTS.length + 40) {
                phase = -2;
                Files.writeString(mc.gameDirectory.toPath().resolve("oil-distillation-playtest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
                LOG.info("OIL DISTILLATION PLAYTEST VERIFIED: {}", REPORT);
                mc.stop();
            }
        } catch (Exception error) {
            phase = -1;
            LOG.error("OIL DISTILLATION PLAYTEST FAILED: {}", REPORT, error);
            mc.stop();
        }
    }

    /** Stands at the first three coordinates of the view and looks at the last three. */
    private static void look(Minecraft mc, double[] v) {
        double dx = v[3] - v[0], dy = v[4] - v[1], dz = v[5] - v[2];
        view(mc, v[0] + .5, Y + v[1], v[2] + .5, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    /** Moves the player to look over the plant, as a player standing there would. */
    private static void view(Minecraft mc, double x, double y, double z, float yaw, float pitch) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(x, y, z, yaw, pitch);
        });
    }

    /** A cell of the plant, counted from the column's base on the floor. */
    private static BlockPos at(int x, int y, int z) { return new BlockPos(x, Y + y, z); }

    private static void build(ServerLevel level, ServerPlayer player) {
        plant = new PlaytestPlant(level, Y);
        plant.straightRuns = true;
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        server.tickRateManager().setTickRate(PLAYTEST_TICK_RATE);

        // A one-block, 25-layer column: the crude enters its east face at the fourth block, the cuts leave its north face.
        var column = DistillationGameTests.build(level, COLUMN, 1, DistillationProfile.REFERENCE_HEIGHT);
        PlaytestPlant.require(column != null && column.ready(), "The column forms");
        var fraction = DistillationProfile.fraction(RECIPE);
        int count = fraction.outputs().size();
        for (int i = 0; i < count; i++) PlaytestPlant.require(DistillationProfile.fractionLayer(i + 1, DistillationProfile.REFERENCE_HEIGHT, count) == LAYERS[i], LABELS[i] + " leaves layer " + LAYERS[i]);

        // The real heating route: a creative tank of crude, a pump, and a 2x2 Create fluid tank standing on four blaze burners, which warm what it holds.
        plant.put(SUPPLY, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        plant.supply(SUPPLY, new FluidStack(CEPetroFluids.CRUDE_OIL.get(), 1_000));
        for (int x = 0; x < 2; x++) for (int z = -1; z < 1; z++) {
            plant.burner(HEATER.offset(x, -1, z), BlazeBurnerBlock.HeatLevel.SEETHING);
            plant.put(HEATER.offset(x, 0, z), AllBlocks.FLUID_TANK.getDefaultState());
        }
        // Every tank stands before its line is laid, so a bend beside one is encased instead of opening into it.
        for (BlockPos tank : TANKS) {
            plant.put(tank, AllBlocks.FLUID_TANK.getDefaultState());
            plant.put(tank.above(), AllBlocks.FLUID_TANK.getDefaultState());
        }

        // The crude goes up to the heater's north face, and from its west face along the floor and up beside the column to the feed layer.
        // Each pump turns through a cog beside it: on a shaft column from a motor on the floor where it stands upright, with the motor beyond the cog where it lies.
        line(Direction.SOUTH, SUPPLY.south(), List.of(at(5, 0, -2), at(5, 1, -2)), Direction.SOUTH, 1, Direction.EAST, Direction.NORTH);
        line(Direction.WEST, HEATER.west(), List.of(at(4, 0, 0), at(2, 0, 0), at(2, 3, 0), at(1, 3, 0)), Direction.WEST, 2, Direction.SOUTH, Direction.EAST);

        // Each cut leaves the column's north face at its layer and hugs the column down to the floor and its tank, one riser to a corner or face: naphtha the
        // south-east corner, gasoline the west face, kerosene the north-east corner, diesel the north-west corner, heavy oil straight out. The pump of each
        // line stands where neither side is further than the pump's reach.
        line(Direction.NORTH, at(0, 24, -1), List.of(at(1, 24, -1), at(1, 24, 1), at(1, 0, 1)), Direction.SOUTH, 13, Direction.EAST, Direction.DOWN);
        line(Direction.NORTH, at(0, 20, -1), List.of(at(-1, 20, -1), at(-1, 20, 0), at(-1, 0, 0)), Direction.WEST, 11, Direction.SOUTH, Direction.DOWN);
        line(Direction.NORTH, at(0, 14, -1), List.of(at(1, 14, -1), at(1, 0, -1)), Direction.EAST, 8, Direction.NORTH, Direction.DOWN);
        line(Direction.NORTH, at(0, 8, -1), List.of(at(-1, 8, -1), at(-1, 0, -1)), Direction.WEST, 8, Direction.NORTH, Direction.DOWN);
        line(Direction.NORTH, at(0, 0, -1), List.of(at(0, 0, -4)), Direction.NORTH, 2, Direction.WEST, Direction.NORTH);
        plant.requireIsolated();
        for (int i = 0; i < count; i++) PRODUCTS.add(fraction.outputs().get(i));

        plant.sign(at(0, 0, 1), "蒸留塔", 0);
        plant.sign(SUPPLY.east(), "原油供給", 0);
        plant.sign(HEATER.south(), "原油予熱器", 0);
        for (int i = 0; i < count; i++) plant.sign(TANKS[i].relative(SIGN_SIDES[i]), LABELS[i], SIGN_ROTATIONS[i]);
        player.getInventory().setItem(2, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        BlockPos spawn = new BlockPos(8, Y, 12);
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 150, 15);
        player.setRespawnPosition(Level.OVERWORLD, spawn, 150, true, false);
        level.setDefaultSpawnPos(spawn, 150);
        REPORT.put("world", WORLD);
        for (int i = 0; i < count; i++) REPORT.put(LABELS[i] + "Cut", at(0, LAYERS[i], -1).toShortString());
        check(level);
        var a = new ItemStack(Items.BLACK_DYE);
        var b = new ItemStack(Items.GOLD_INGOT);
        for (var device : List.of(SUPPLY, HEATER, COLUMN))
            AmmoniaGunpowderPlaytestWorld.mount(level, device, false, a, b);
        for (var tank : TANKS) AmmoniaGunpowderPlaytestWorld.mount(level, tank, false, a, b);
        for (int y = 0; y < 7; y++) for (int x = 0; x < 8; x++) {
            var pos = BOARD.offset(x, y, 0);
            var hit = new net.minecraft.world.phys.BlockHitResult(pos.getBottomCenter(), Direction.UP, pos.below(), false);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(CEHeating.INSTRUMENT_BOARD.get()));
            player.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
            PlaytestPlant.require(level.getBlockState(pos).is(CEHeating.INSTRUMENT_BOARD.get()), "Board placement failed at " + pos);
        }
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ((InstrumentBoardBlockEntity) level.getBlockEntity(BOARD)).frequency(a, b);
    }

    /** Lays a line with its one pump {@code pump} cells from its start and drives the pump through a cog on {@code cog} with its motor along {@code along}. */
    private static void line(Direction from, BlockPos first, List<BlockPos> corners, Direction into, int pump, Direction cog, Direction along) {
        var line = plant.route(from, first, corners, into, pump);
        REPORT.put("line " + first.toShortString(), line.size() + " pipes");
        plant.drive(plant.PUMPS.getLast(), cog, along);
    }

    /** Fails if a block of the plant is not joined to the floor, and reports what the plant covers on the floor. */
    private static void check(ServerLevel level) {
        var box = new net.minecraft.world.phys.AABB(-8, Y, -12, 14, Y + DistillationProfile.MAX_HEIGHT + 2, 12);
        var seen = new java.util.HashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>();
        int total = 0, minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE, top = Y;
        for (int x = (int) box.minX; x < box.maxX; x++) for (int y = (int) box.minY; y < box.maxY; y++) for (int z = (int) box.minZ; z < box.maxZ; z++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (level.getBlockState(pos).isAir()) continue;
            total++;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
            top = Math.max(top, y);
            if (y == Y) { seen.add(pos); queue.add(pos); }
        }
        // Pipes, pumps, shafts, cogs, motors and tanks hold each other and the column up from the floor; a sign counts only where it stands on the floor.
        while (!queue.isEmpty()) {
            BlockPos here = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = here.relative(side);
                if (box.contains(next.getX() + .5, next.getY() + .5, next.getZ() + .5) && !level.getBlockState(next).isAir() && seen.add(next)) queue.add(next);
            }
        }
        int unsupported = total - seen.size();
        REPORT.put("blocks", total);
        REPORT.put("unsupportedBlocks", unsupported);
        REPORT.put("footprint", (maxX - minX + 1) + "x" + (maxZ - minZ + 1) + " (x " + minX + ".." + maxX + ", z " + minZ + ".." + maxZ + ")");
        REPORT.put("height", top - Y + 1);
        PlaytestPlant.require(unsupported == 0, unsupported + " blocks of the plant are not joined to the floor");
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        ServerLevel level = event.getServer().overworld();
        try {
            serverTicks++;
            if (serverTicks == 5 || serverTicks == 40) plant.correctDrives((pos, speed) -> speed < 0);
            if (serverTicks < 20) return;
            var column = (FractionatingColumnBlockEntity) level.getBlockEntity(COLUMN);
            PlaytestPlant.require(column != null, "The generated world was left before the checks finished");
            boolean all = true;
            var amounts = new LinkedHashMap<String, Integer>();
            for (int i = 0; i < TANKS.length; i++) {
                int mb = plant.amount(TANKS[i], Direction.UP, PRODUCTS.get(i).getFluid());
                PlaytestPlant.require(plant.amount(TANKS[i], Direction.UP, null) == mb, "The " + LABELS[i] + " tank holds a fluid other than " + LABELS[i]);
                amounts.put(LABELS[i], mb);
                if (mb > 0) mark(LABELS[i] + "Arrived");
                all &= mb >= MIN_MB;
            }
            if (serverTicks % 400 == 0) {
                plant.logLines(LOG, "OIL DISTILLATION");
                LOG.info("OIL DISTILLATION tick {} column={} heater={} tanks={}", serverTicks, column.recipeId(), PlaytestPlant.describe(((net.minecraft.world.level.block.entity.BlockEntity) level.getBlockEntity(HEATER) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity tank) ? tank.getControllerBE().getTankInventory().getFluid() : FluidStack.EMPTY), amounts);
            }
            PlaytestPlant.require(serverTicks < TIMEOUT, "The plant stalled: " + REPORT + " " + amounts);
            if (!all || serverTicks < 120) return;
            var board = (InstrumentBoardBlockEntity) level.getBlockEntity(BOARD);
            board.update(level);
            REPORT.put("boardNodes", board.nodes.size());
            REPORT.put("boardEdges", board.edges.size());
            REPORT.put("overlaps", AmmoniaGunpowderPlaytestWorld.overlaps(board));
            PlaytestPlant.require(board.w == 8 && board.h == 7 && board.nodes.size() == 8 && board.edges.size() == 7, "Board incomplete: " + REPORT);
            plant.requireNoWear();
            level.getServer().tickRateManager().setTickRate(20);
            REPORT.put("ticks", serverTicks);
            REPORT.put("productsMb", amounts);
            REPORT.put("columnRecipe", column.recipeId());
            REPORT.put("linesChecked", plant.LINES.size());
            done = true;
        } catch (RuntimeException error) {
            LOG.error("OIL DISTILLATION tick failed", error);
            failure = error.getMessage();
        }
    }

    private static void mark(String key) {
        if (!REPORT.containsKey(key)) {
            REPORT.put(key, serverTicks);
            LOG.info("OIL DISTILLATION {} at tick {}", key, serverTicks);
        }
    }
}
