package net.createplant.client;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.GsonBuilder;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import net.createplant.block.CryogenicTankBlock;
import net.createplant.block.ThermalMachineBlock;
import net.createplant.block.entity.AmmoniaSeparatorBlockEntity;
import net.createplant.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createplant.block.entity.ReactionTowerBlockEntity;
import net.createplant.gametest.AbsorptionTowerGameTests;
import net.createplant.gametest.GasBellGameTests;
import net.createplant.gametest.HaberBoschGameTests;
import net.createplant.gametest.ReactionTowerGameTests;
import net.createplant.gametest.ThermalControlGameTests;
import net.createplant.registry.CEItems;
import net.createplant.registry.CETransport;
import net.createplant.thermal.FluidForm;
import net.createplant.thermal.FluidThermal;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with a plant that makes gunpowder from nitrogen and hydrogen, laid out along one line on the ground in process order:
 * liquid nitrogen is kept cold in a cryogenic tank and is evaporated and warmed above 0 deg C by water in a heat exchanger only as it is fed, and water electrolysis gives hydrogen, kept in a telescoping gas holder;
 * the two pipes join at a tee in front of the compressor's eye into one nitrogen-hydrogen mixture, which it takes in, compresses it and the converter turns it over iron to ammonia (Haber-Bosch), chilled with liquid nitrogen until the ammonia condenses, separated and recycled; the ammonia is boiled
 * and burnt over platinum gauze to nitric oxide, cooled, split from its water, oxidised and absorbed as nitric acid (Ostwald); ammonia and acid give
 * ammonium nitrate, which a mixer blends with charcoal and sulfur into gunpowder. It builds on the server, runs at a raised tick rate until gunpowder
 * lies in the product chest, checks the lines and saves the world for play.
 */
public final class AmmoniaGunpowderPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(AmmoniaGunpowderPlaytestWorld.class);
    private static final String WORLD = "createplant-ammonia-gunpowder-" + System.currentTimeMillis();
    private static final int TIMEOUT = Integer.getInteger("createplant.ammoniaGunpowderTicks", 200_000), Y = -60, PLAYTEST_TICK_RATE = 100, NITROGEN_RPM = Integer.getInteger("createplant.ammoniaNitrogenRpm", 6), HYDROGEN_RPM = Integer.getInteger("createplant.ammoniaHydrogenRpm", 15), TRICKLE_RPM = Integer.getInteger("createplant.ammoniaTrickleRpm", 1);
    /** Units along the line, west to east; every port row is z=0. A vessel or tower is given by its corner. */
    private static final BlockPos LN2 = at(0, 0, 3), HYDROGEN_HOLDER = at(18, 0, -10), CELL = at(24, 1, -9),
        COMPRESSOR = at(25, 1, -1), CONVERTER = at(30, 0, -1), COOLER = at(37, 0, 0), SEPARATOR = at(44, 1, 0), EVAPORATOR = at(50, 0, -1),
        OXIDIZER = at(56, 0, -1), NITRIC_COOLER = at(63, 0, 0), COLUMN = at(70, 0, -1), DIOXIDE = at(76, 0, -1), ABSORBER = at(84, 0, 0), NITRATE = at(90, 1, -1),
        BASIN = at(95, 0, -1), CHEST = BASIN.east();
    /** The nitrogen's exchangers in series, west to east: the first boils the liquid, the others warm the gas. */
    private static final List<BlockPos> N2_EXCHANGERS = List.of(at(6, 0, 3), at(13, 0, 3), at(20, 0, 3));
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    /** Where to stand and what to look at for each screenshot; y counts from the floor. */
    private static final String[] SHOTS = {"overview", "gasholders"};
    private static final double[][] VIEWS = {{50, 30, 31, 48, 0, -3}, {29, 7, 8, 21, 2, -3}};
    private static final Map<String, Integer> PEAK = new LinkedHashMap<>();
    private static PlaytestPlant plant;
    private static ServerLevel level;
    private static volatile String failure;
    private static volatile boolean done;
    private static boolean compressing;
    private static double coldest = Double.MAX_VALUE;
    private static List<BlockPos> nitrogenLine, hydrogenLine, separatorLine;
    private static int phase, ticks;
    private static long serverTicks;

    private AmmoniaGunpowderPlaytestWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Create-Plant ammonia gunpowder", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 2;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        build(server.overworld(), server.getPlayerList().getPlayers().getFirst());
                        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, AmmoniaGunpowderPlaytestWorld::serverTick);
                    } catch (RuntimeException error) {
                        LOG.error("AMMONIA GUNPOWDER build failed", error);
                        failure = error.toString();
                    }
                });
            } else if (phase == 2) {
                if (failure != null) throw new IllegalStateException(failure);
                if (!done) return;
                phase = 3;
                ticks = 0;
                mc.options.hideGui = true;
                var server = mc.getSingleplayerServer();
                server.execute(() -> server.overworld().setDayTime(6000));
                look(mc, VIEWS[0]);
            } else if (phase == 3 && ++ticks % 80 == 0 && ticks / 80 <= SHOTS.length) {
                int shot = ticks / 80 - 1;
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "ammonia-gunpowder-" + SHOTS[shot] + ".png", mc.getMainRenderTarget(), message -> { });
                if (shot + 1 < SHOTS.length) look(mc, VIEWS[shot + 1]);
                else {
                    mc.options.hideGui = false;
                    view(mc, 48.5, Y, 12.5, 180, 12);
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> server.saveEverything(false, true, true));
                }
            } else if (phase == 3 && ticks > 80 * SHOTS.length + 40) {
                phase = -2;
                Files.writeString(mc.gameDirectory.toPath().resolve("ammonia-gunpowder-playtest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
                LOG.info("AMMONIA GUNPOWDER PLAYTEST VERIFIED: {}", REPORT);
                mc.stop();
            }
        } catch (Exception error) {
            phase = -1;
            LOG.error("AMMONIA GUNPOWDER PLAYTEST FAILED: {}", REPORT, error);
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

    /** A cell of the plant, counted from the floor. */
    private static BlockPos at(int x, int y, int z) { return new BlockPos(x, Y + y, z); }

    private static void build(ServerLevel lvl, ServerPlayer player) {
        level = lvl;
        plant = new PlaytestPlant(level, Y);
        plant.straightRuns = true;
        plant.deferPumps = true;
        GunpowderPlant.attach(plant, level);
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        server.tickRateManager().setTickRate(PLAYTEST_TICK_RATE);
        BlockPos spawn = new BlockPos(48, Y, 14);
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 180, 12);
        player.setRespawnPosition(Level.OVERWORLD, spawn, 180, true, false);
        level.setDefaultSpawnPos(spawn, 180);

        // Every unit, source and store stands before any line is laid, so a bend beside one is encased instead of opening into it.
        // Gas storage: liquid nitrogen in its cryogenic tank with its evaporator, the electrolysis cell with its hydrogen holder.
        for (int y = 0; y < 2; y++) plant.put(LN2.above(y), CETransport.CRYOGENIC_TANK.get().defaultBlockState().setValue(CryogenicTankBlock.RUN_AXIS, Direction.Axis.Y));
        for (BlockPos exchanger : N2_EXCHANGERS) exchanger(exchanger);
        holder(HYDROGEN_HOLDER);
        GunpowderPlant.cell(CELL);
        plant.support(CELL.offset(3, 1, -3));
        plant.support(CELL.offset(4, 1, -3));
        plant.support(CELL.offset(5, 0, -3));
        GunpowderPlant.creative(CELL.south(3), true);
        // Compression and synthesis.
        plant.compressor(COMPRESSOR, 256);
        plant.support(COMPRESSOR.south());
        plant.support(COMPRESSOR.south(2));
        var converter = ReactionTowerGameTests.tower(level, CONVERTER, 6, ItemStack.EMPTY);
        for (int i = 0; i < 6; i++) converter.insert(CEItems.IRON_CATALYST.toStack());
        plant.burner(CONVERTER.below(), BlazeBurnerBlock.HeatLevel.KINDLED);
        exchanger(COOLER, true);
        HaberBoschGameTests.separator(level, SEPARATOR);
        GunpowderPlant.vessel(EVAPORATOR, HeatCondition.HEATED);
        // Nitric acid.
        var oxidizer = ReactionTowerGameTests.tower(level, OXIDIZER, 3, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) oxidizer.insert(CEItems.OXIDATION_CATALYST.toStack());
        plant.burner(OXIDIZER.below(), BlazeBurnerBlock.HeatLevel.SEETHING);
        exchanger(NITRIC_COOLER);
        var column = plant.column(COLUMN, "separate_nitric_oxide");
        var dioxide = ReactionTowerGameTests.tower(level, DIOXIDE, 3, ItemStack.EMPTY);
        AbsorptionTowerGameTests.tower(level, ABSORBER, 4, Direction.SOUTH);
        GunpowderPlant.creative(ABSORBER.east(3), true);
        // Ammonium nitrate, and gunpowder in a mixer over a basin, turned through two cogs from a motor on the floor.
        GunpowderPlant.vessel(NITRATE, HeatCondition.NONE);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) if (x != 2 || z != 0) plant.put(NITRATE.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
        plant.put(BASIN, AllBlocks.BASIN.getDefaultState().setValue(BasinBlock.FACING, Direction.EAST));
        plant.put(BASIN.above(2), AllBlocks.MECHANICAL_MIXER.getDefaultState());
        plant.put(BASIN.above(2).east(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.put(BASIN.above(2).east(2), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.put(BASIN.above().east(2), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.motor(BASIN.east(2), Direction.UP);
        plant.put(CHEST, Blocks.CHEST.defaultBlockState());
        GunpowderPlant.hoppers(List.of(NITRATE.offset(2, -1, 0), NITRATE.offset(3, -1, 0), NITRATE.offset(4, -1, 0)), BASIN);
        GunpowderPlant.feeder(BASIN.north(), Direction.SOUTH, Items.CHARCOAL, "木炭");
        GunpowderPlant.feeder(BASIN.south(), Direction.NORTH, CEItems.SULFUR_DUST.get(), "硫黄");

        // Nitrogen is stored cold, as liquid in the cryogenic tank (a water-sealed gas holder holds no gas below 0 deg C). It boils in a long shell-and-tube exchanger against water
        // and leaves it warmed above 0 deg C, straight to the tee; the hydrogen holder's gas goes on to the compressor's suction.
        var liquidNitrogen = line(Direction.EAST, LN2.east(), List.of(N2_EXCHANGERS.getFirst().west()), Direction.EAST);
        for (int i = 0; i < N2_EXCHANGERS.size(); i++) {
            coolerWater(N2_EXCHANGERS.get(i));
            if (i > 0) line(Direction.EAST, N2_EXCHANGERS.get(i - 1).east(3), List.of(N2_EXCHANGERS.get(i).west()), Direction.EAST);
        }
        nitrogenLine = line(Direction.EAST, N2_EXCHANGERS.getLast().east(3), List.of(at(23, 0, 3), at(23, 0, -2), at(25, 0, -2), at(25, 1, -2)), Direction.SOUTH);
        hydrogenLine = line(Direction.SOUTH, at(19, 0, -7), List.of(at(19, 0, -4), at(25, 0, -4), at(25, 1, -4), at(25, 1, -3)), Direction.SOUTH);
        // The hydrogen joins the nitrogen at a tee in front of the compressor's eye: one pipe takes the two gases on as a mixture.
        plant.branch(PlaytestPlant.suction(COMPRESSOR), Direction.NORTH);
        // Each pump stands near the tee: a pump's pressure runs up to 16 cells into every branch, so a farther one would push its gas back into the other line.
        plant.nearEnd.add(nitrogenLine);
        plant.nearEnd.add(hydrogenLine);
        // The cell takes water through its floor and gives hydrogen west and oxygen east.
        line(Direction.NORTH, CELL.south(2), List.of(CELL.south(2).below(), CELL.below()), Direction.UP);
        line(Direction.WEST, CELL.west(), List.of(CELL.west().below(), at(21, 0, -9)), Direction.WEST);
        // The oxygen runs along the north side to the two towers that burn with it, split at the first.
        BlockPos split = at(57, 0, -8);
        line(Direction.EAST, CELL.east(), List.of(at(27, 1, -9), at(27, 0, -9), at(27, 0, -8), split, at(57, 0, -2)), Direction.SOUTH);
        plant.branch(split, Direction.EAST);
        line(Direction.EAST, split.east(), List.of(at(77, 0, -8), at(77, 0, -2)), Direction.SOUTH);
        // Compression: the nitrogen and the hydrogen join at a tee in front of the compressor's eye into one mixture at the atmosphere;
        // the compressor lifts it, about fourteenfold at 256 RPM, to the converter's pressure.
        line(Direction.UP, PlaytestPlant.discharge(COMPRESSOR), List.of(at(29, 3, -1), at(29, 3, 0), at(29, 0, 0)), Direction.EAST);
        // Synthesis: the hot gas through an exchanger chilled by liquid nitrogen (water cannot cool it below the ammonia's condensing point at this pressure) to the separator,
        // which condenses the ammonia: the liquid goes on to be boiled and the unreacted nitrogen and hydrogen go back.
        line(Direction.EAST, at(33, 0, 0), List.of(at(36, 0, 0)), Direction.EAST);
        coolerWater(COOLER);
        separatorLine = line(Direction.EAST, COOLER.east(3), List.of(at(40, 0, -1), at(44, 0, -1), SEPARATOR.above().north()), Direction.SOUTH);
        line(Direction.DOWN, SEPARATOR.below(), List.of(at(49, 0, 0)), Direction.EAST);
        line(Direction.UP, SEPARATOR.above(2), List.of(at(44, 3, -3), at(44, 0, -3), at(31, 0, -3), at(31, 0, -2)), Direction.SOUTH);
        // Two lines leave the boiling ammonia's roof, to the oxidiser and to the nitrate tank, each with its own pumps.
        line(Direction.UP, EVAPORATOR.offset(1, 2, 2), List.of(at(53, 2, 1), at(53, 0, 1), at(55, 0, 1), at(55, 0, 0)), Direction.EAST);
        line(Direction.UP, EVAPORATOR.offset(2, 2, 0), List.of(at(52, 2, -10), at(52, 0, -10), at(90, 0, -10), at(90, 0, -3), at(90, 1, -3), at(90, 1, -2)), Direction.SOUTH);
        // Nitric acid: the oxidiser's gas cooled and split from its water in the column; the nitric oxide oxidised and absorbed.
        line(Direction.EAST, at(59, 0, 0), List.of(at(62, 0, 0)), Direction.EAST);
        coolerWater(NITRIC_COOLER);
        BlockPos columnIn = plant.inlet(column, "separate_nitric_oxide");
        line(Direction.EAST, NITRIC_COOLER.east(3), List.of(at(66, 0, -1), at(66, 3, -1), columnIn.atY(Y + 3), columnIn), Direction.WEST);
        for (var cut : plant.cuts(column, "separate_nitric_oxide")) {
            BlockPos c = cut.pipe();
            if (cut.fluid().isSame(Fluids.WATER)) {
                line(Direction.NORTH, c, List.of(c.north(), c.north().atY(Y), c.north(3).atY(Y)), Direction.NORTH);
                GunpowderPlant.creative(c.north(4).atY(Y), false);
            } else line(Direction.NORTH, c, List.of(c.east(3), c.east(3).atY(Y), new BlockPos(c.getX() + 3, Y, 0), at(75, 0, 0)), Direction.EAST);
        }
        line(Direction.EAST, at(79, 0, 0), List.of(at(81, 0, 0), at(81, 0, 3), at(84, 0, 3), at(84, 1, 3), at(84, 1, 2)), Direction.NORTH);
        line(Direction.SOUTH, ABSORBER.above(3).south(2), List.of(at(84, 3, 4), at(77, 3, 4), at(77, 0, 4), at(77, 0, 2)), Direction.NORTH);
        line(Direction.WEST, ABSORBER.east(2), List.of(at(86, 4, 0), at(84, 4, 0)), Direction.DOWN);
        line(Direction.SOUTH, ABSORBER.south(2), List.of(at(91, 0, 2), at(91, 1, 2)), Direction.NORTH);
        plant.pumpRoutes(List.of());
        // The exchanger evaporates liquid only when little of it meets much water in a pass, so its pump trickles the liquid nitrogen in; the warmed gas fills its pipe up to the nitrogen pump.
        // The two gas pumps draw at the 1:3 pace the synthesis wants, slower than the supply, so the hydrogen holder fills and its bell rises; the pumps stand still, like the compressor,
        // until the holder holds hydrogen and the pipe holds nitrogen, so the suction fills with both gases instead of with whichever came first.
        GunpowderPlant.turn(plant, level, liquidNitrogen, TRICKLE_RPM);
        GunpowderPlant.turn(plant, level, nitrogenLine, 0);
        GunpowderPlant.turn(plant, level, hydrogenLine, 0);
        // The drum takes a stream whole and condenses 963 mB of ammonia vapour per mB of liquid, so the pump to it turns at the top speed: a fuller parcel holds enough ammonia whatever inert gas rides with it.
        GunpowderPlant.turn(plant, level, separatorLine, 256);
        for (var route : plant.ROUTES) {
            @SuppressWarnings("unchecked") var cells = (List<BlockPos>) route[0];
            rack(cells);
        }
        plant.requireIsolated();

        sign(0, 5, "液体窒素");
        sign(7, 5, "窒素蒸発器");
        sign(14, 5, "窒素加温器（水）");
        sign(21, 5, "窒素加温器（水）");
        sign(17, -7, "水素ガスホルダー");
        sign(22, -6, "電解槽（水素・酸素）");
        sign(28, 3, "圧縮機（手前のT字で窒素と水素が合流）");
        sign(31, 3, "アンモニア合成塔");
        sign(38, 2, "冷却器（液体窒素）");
        sign(45, 2, "アンモニア分離器");
        sign(51, 4, "アンモニア蒸発器");
        sign(57, 4, "アンモニア酸化塔");
        sign(64, 2, "冷却器");
        sign(71, 3, "一酸化窒素の分離塔");
        sign(75, 4, "二酸化窒素塔");
        sign(88, 4, "硝酸吸収塔");
        sign(91, 3, "硝酸アンモニウム");
        sign(96, 1, "火薬");
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        REPORT.put("world", WORLD);
        check();
    }

    private static void sign(int x, int z, String label) { plant.sign(at(x, 0, z), label); }

    /** A telescoping gas holder, three tanks wide and high, on the floor. */
    private static void holder(BlockPos corner) {
        var holder = GasBellGameTests.build(level, corner, 3, 3);
        PlaytestPlant.require(holder.formed(), "The gas holder at " + corner.toShortString() + " forms: " + holder.status());
    }

    private static void exchanger(BlockPos first) { exchanger(first, false); }

    /** A shell-and-tube exchanger of three casings along east from {@code first}, cooled by water or when {@code chilled} by liquid nitrogen, with the pipes to its ends laid by {@link #coolerWater}. */
    private static void exchanger(BlockPos first, boolean chilled) {
        var cooler = ThermalControlGameTests.build(level, first, Direction.NORTH, 3);
        PlaytestPlant.require(cooler.getBlockState().getValue(ThermalMachineBlock.FACING) == Direction.EAST && cooler.members().size() == 3 && cooler.members().contains(first.east(2)), "The cooler's tubes run east: " + cooler.members());
        GunpowderPlant.creative(first.offset(2, 0, 4), !chilled);
        if (chilled) GunpowderPlant.LIQUID_NITROGEN.add(first.offset(2, 0, 4));
    }

    /** The coolant (water, or liquid nitrogen for a chilled exchanger) from its creative tank into the shell over the cooler's last casing, and what leaves from the first to a void. */
    private static void coolerWater(BlockPos first) {
        BlockPos in = first.offset(2, 0, 3);
        line(Direction.NORTH, in, List.of(in.north(2), in.north(2).above(), in.north(3).above()), Direction.DOWN);
        BlockPos out = first.above();
        line(Direction.UP, out, List.of(out.south(), out.south().below(), out.south(3).below()), Direction.SOUTH);
        GunpowderPlant.creative(first.south(4), false);
    }

    private static List<BlockPos> line(Direction from, BlockPos first, List<BlockPos> waypoints, Direction into) {
        var cells = plant.route(from, first, waypoints, into);
        REPORT.put("line " + first.toShortString(), cells.size() + " pipes");
        return cells;
    }

    /** Posts of andesite casing under every fourth cell of a line that runs more than a block above the floor, where the column below is free. */
    private static void rack(List<BlockPos> cells) {
        for (int i = 2; i < cells.size() - 1; i += 4) {
            BlockPos cell = cells.get(i);
            boolean free = cell.getY() >= Y + 2;
            for (int y = Y; free && y < cell.getY(); y++) free = level.getBlockState(cell.atY(y)).isAir();
            if (free) for (int y = Y; y < cell.getY(); y++) plant.put(cell.atY(y), AllBlocks.ANDESITE_CASING.getDefaultState());
        }
    }

    /** Fails if a block of the plant is not joined to the floor, and reports what the plant covers on the floor. */
    private static void check() {
        var box = new AABB(-6, Y, -16, 102, Y + 32, 14);
        var seen = new java.util.HashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>();
        int total = 0, minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE, top = Y;
        var loose = new ArrayList<String>();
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
        // Pipes, pumps, shafts, cogs, motors, tanks and towers hold each other up from the floor; a sign counts only where it stands on the floor.
        while (!queue.isEmpty()) {
            BlockPos here = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = here.relative(side);
                if (box.contains(next.getX() + .5, next.getY() + .5, next.getZ() + .5) && !level.getBlockState(next).isAir() && seen.add(next)) queue.add(next);
            }
        }
        for (int x = (int) box.minX; x < box.maxX; x++) for (int y = (int) box.minY; y < box.maxY; y++) for (int z = (int) box.minZ; z < box.maxZ; z++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getBlockState(pos).isAir() && !seen.contains(pos) && loose.size() < 12) loose.add(pos.toShortString() + " " + level.getBlockState(pos).getBlock());
        }
        int unsupported = total - seen.size();
        REPORT.put("blocks", total);
        REPORT.put("unsupportedBlocks", unsupported);
        REPORT.put("footprint", (maxX - minX + 1) + "x" + (maxZ - minZ + 1) + " (x " + minX + ".." + maxX + ", z " + minZ + ".." + maxZ + ")");
        REPORT.put("height", top - Y + 1);
        REPORT.put("pumps", plant.PUMPS.size());
        PlaytestPlant.require(unsupported == 0, unsupported + " blocks of the plant are not joined to the floor, such as " + loose);
    }

    /** The plant's water and liquid nitrogen on, the cell wired and started, at the first tick. */
    private static void start() {
        for (BlockPos water : GunpowderPlant.WATER) plant.supply(water, new FluidStack(Fluids.WATER, 1_000));
        for (BlockPos chill : GunpowderPlant.LIQUID_NITROGEN) plant.supply(chill, FluidForm.LIQUID_NITROGEN.stack(1_000));
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, LN2, Direction.EAST);
        PlaytestPlant.require(tank != null && tank.fill(FluidThermal.at(FluidForm.LIQUID_NITROGEN.stack(1_000_000), 77.36), IFluidHandler.FluidAction.EXECUTE) > 0, "The cryogenic tank takes liquid nitrogen");
        LOG.info("AMMONIA GUNPOWDER liquid nitrogen in the cryogenic tank: {} of {} mB", tank.getFluidInTank(0).getAmount(), tank.getTankCapacity(0));
        GunpowderPlant.startCell();
        GunpowderPlant.drive(level, COMPRESSOR, 0);
    }


    private static int gas(BlockPos holder) { return plant.amount(holder, Direction.WEST, null); }

    /** What a tank or vessel holds of the fluids whose name contains {@code name}. */
    private static int fluid(BlockPos pos, String name) {
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        int total = 0;
        if (handler != null) for (int tank = 0; tank < handler.getTanks(); tank++)
            if (BuiltInRegistries.FLUID.getKey(handler.getFluidInTank(tank).getFluid()).getPath().contains(name)) total += handler.getFluidInTank(tank).getAmount();
        return total;
    }

    private static int gunpowder() { return GunpowderPlant.count(CHEST, Items.GUNPOWDER) + GunpowderPlant.count(BASIN, Items.GUNPOWDER); }

    private static int nitrate() { return GunpowderPlant.count(NITRATE.offset(2, -1, 0), CEItems.AMMONIUM_NITRATE.get()) + GunpowderPlant.count(BASIN, CEItems.AMMONIUM_NITRATE.get()); }

    private static int liquidAmmonia() {
        return level.getBlockEntity(SEPARATOR) instanceof AmmoniaSeparatorBlockEntity separator ? separator.liquid().getAmount() : 0;
    }

    /** How many pumps turn, and where the others stand. */
    private static String pumps() {
        var still = new ArrayList<String>();
        var back = new ArrayList<String>();
        for (BlockPos pump : plant.PUMPS) {
            float speed = level.getBlockEntity(pump) instanceof KineticBlockEntity kinetic ? kinetic.getSpeed() : 0;
            if (speed == 0) still.add(pump.toShortString());
            if (speed < 0) back.add(pump.toShortString() + " " + speed);
        }
        return (plant.PUMPS.size() - still.size()) + "/" + plant.PUMPS.size() + " turn, still " + still + ", backwards " + back;
    }

    /** What the nitrogen exchanger gives at its cold end: the fluid with its state data. */
    private static String exchangerOut() {
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, N2_EXCHANGERS.getLast().east(2), Direction.EAST);
        return handler == null ? "-" : PlaytestPlant.describe(handler.getFluidInTank(0));
    }

    /** Notes the temperature of the nitrogen gas the exchanger gives, and fails if it leaves colder than 0 deg C, which no gas holder or ordinary pipe line is rated for. */
    private static void requireWarmNitrogen() {
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, N2_EXCHANGERS.getLast().east(2), Direction.EAST);
        var gas = handler == null ? net.neoforged.neoforge.fluids.FluidStack.EMPTY : handler.getFluidInTank(0);
        if (gas.isEmpty() || !gas.is(net.createplant.registry.CEFluids.NITROGEN_GAS.get())) return;
        double kelvin = FluidThermal.kelvin(gas);
        if (kelvin < coldest) {
            coldest = kelvin;
            LOG.info("AMMONIA GUNPOWDER nitrogen leaves the exchangers at {} K (tick {})", kelvin, serverTicks);
        }
        PlaytestPlant.require(kelvin >= 273.15, "The nitrogen leaves the exchangers below 0 deg C: " + kelvin + " K");
    }

    /** The compressor's status and the pressure ratio of its last pass. */
    private static String compressor() {
        return level.getBlockEntity(COMPRESSOR) instanceof CentrifugalTurbomachineBlockEntity t ? t.status() + " x" + String.format(java.util.Locale.ROOT, "%.2f", t.ratio())
            + " | suction " + contents(t.inlet().getFluid()) + " | discharge " + contents(t.outlet().getFluid()) : "-";
    }

    /** What a gas tank holds, by component. */
    private static String contents(net.neoforged.neoforge.fluids.FluidStack stack) {
        return stack.isEmpty() ? "-" : stack.getAmount() + " mB " + net.createplant.mixture.MixtureHelper.extractContents(stack).amounts() + " " + Math.round(net.createplant.thermal.FluidState.pascal(stack) / 1000) + " kPa";
    }

    private static String status() {
        var converter = level.getBlockEntity(CONVERTER.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        var oxidizer = level.getBlockEntity(OXIDIZER.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        var dioxide = level.getBlockEntity(DIOXIDE.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        return "\n  pumps         " + pumps() + "\n  N2 exchanger  " + exchangerOut() + "\n  hydrogen      " + gas(HYDROGEN_HOLDER) + " mB in the holder"
            + "\n  compressor    " + compressor() + "\n  converter     " + (converter == null ? "-" : converter.status()) + " | liquid ammonia " + liquidAmmonia()
            + (level.getBlockEntity(SEPARATOR) instanceof AmmoniaSeparatorBlockEntity separator ? "\n  separator     feed " + contents(separator.feed()) + " | recycle " + contents(separator.recycle()) : "")
            + "\n  evaporator    " + GunpowderPlant.tanks(EVAPORATOR) + "\n  oxidizer      " + (oxidizer == null ? "-" : oxidizer.status()) + " | dioxide " + (dioxide == null ? "-" : dioxide.status())
            + "\n  nitrate       " + GunpowderPlant.tanks(NITRATE) + " | items " + nitrate() + "\n  gunpowder     " + gunpowder();
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        try {
            serverTicks++;
            if (serverTicks == 5 || serverTicks == 40) plant.correctDrives((pos, speed) -> speed < 0);
            if (serverTicks == 20) start();
            if (serverTicks < 20) return;
            int hydrogen = gas(HYDROGEN_HOLDER), ammonia = liquidAmmonia(), acid = fluid(NITRATE, "nitric_acid");
            PEAK.merge("hydrogenInHolderMb", hydrogen, Math::max);
            PEAK.merge("liquidAmmoniaMb", ammonia, Math::max);
            PEAK.merge("nitricAcidInNitrateTankMb", acid, Math::max);
            PEAK.merge("ammoniumNitrate", nitrate(), Math::max);
            requireWarmNitrogen();
            if (hydrogen > 0) mark("hydrogenInHolder");
            if (ammonia > 0) mark("liquidAmmonia");
            if (acid > 0) mark("nitricAcid");
            if (nitrate() > 0) mark("ammoniumNitrate");
            if (!compressing && hydrogen >= 6_000 && coldest < Double.MAX_VALUE) {
                compressing = true;
                GunpowderPlant.turn(plant, level, nitrogenLine, NITROGEN_RPM);
                GunpowderPlant.turn(plant, level, hydrogenLine, HYDROGEN_RPM);
                GunpowderPlant.drive(level, COMPRESSOR, 256);
                mark("compressorStart");
            }
            if (serverTicks % 400 == 0) {
                plant.logLines(LOG, "AMMONIA GUNPOWDER");
                LOG.info("AMMONIA GUNPOWDER tick {}{}", serverTicks, status());
            }
            PlaytestPlant.require(serverTicks < TIMEOUT, "The plant stalled: " + REPORT + status());
            int powder = gunpowder();
            if (powder == 0) return;
            mark("gunpowder");
            plant.requireNoWear();
            plant.requireIsolated();
            level.getServer().tickRateManager().setTickRate(20);
            REPORT.put("ticks", serverTicks);
            REPORT.put("seconds", serverTicks / 20);
            REPORT.put("nitrogenFromExchangerK", Math.round(coldest * 100) / 100.0);
            REPORT.put("hydrogenInHolderMb", hydrogen);
            REPORT.put("liquidAmmoniaMb", ammonia);
            REPORT.put("nitricAcidInNitrateTankMb", acid);
            REPORT.put("ammoniumNitrateItems", nitrate());
            REPORT.put("gunpowderItems", powder);
            REPORT.put("peaks", new LinkedHashMap<>(PEAK));
            REPORT.put("linesChecked", plant.LINES.size());
            check();
            done = true;
        } catch (RuntimeException error) {
            LOG.error("AMMONIA GUNPOWDER tick failed", error);
            failure = error.getMessage();
        }
    }

    private static void mark(String key) {
        if (!REPORT.containsKey(key + "At")) {
            REPORT.put(key + "At", serverTicks);
            LOG.info("AMMONIA GUNPOWDER {} at tick {}", key, serverTicks);
        }
    }
}
