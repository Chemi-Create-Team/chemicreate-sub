package net.createkombinat.client;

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
import net.createkombinat.block.CryogenicTankBlock;
import net.createkombinat.block.ThermalMachineBlock;
import net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity;
import net.createkombinat.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.gametest.AbsorptionTowerGameTests;
import net.createkombinat.gametest.GasBellGameTests;
import net.createkombinat.gametest.HaberBoschGameTests;
import net.createkombinat.gametest.ReactionTowerGameTests;
import net.createkombinat.gametest.ThermalControlGameTests;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidThermal;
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
import net.minecraft.world.level.block.Block;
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
 * the warmed nitrogen collects in a second gas holder; the two pipes join at a tee in front of the compressor's eye into one nitrogen-hydrogen mixture, which it takes in, compresses it and the converter turns it over iron to ammonia (Haber-Bosch), chilled with liquid nitrogen until the ammonia condenses, separated and recycled; the ammonia is boiled
 * and burnt over platinum gauze to nitric oxide, cooled, split from its water, oxidised and absorbed as nitric acid (Ostwald); ammonia and acid give
 * ammonium nitrate, which a mixer blends with charcoal and sulfur into gunpowder. It builds on the server, runs at a raised tick rate until gunpowder
 * lies in the product chest, checks the lines and saves the world for play.
 */
public final class AmmoniaGunpowderPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(AmmoniaGunpowderPlaytestWorld.class);
    private static final String WORLD = "kombinat-ammonia-gunpowder-" + System.currentTimeMillis();
    private static final int TIMEOUT = Integer.getInteger("kombinat.ammoniaGunpowderTicks", 200_000), Y = -60, PLAYTEST_TICK_RATE = 100, HYDROGEN_VALVE = Integer.getInteger("kombinat.ammoniaHydrogenValve", 6), NITROGEN_RATIO = Integer.getInteger("kombinat.ammoniaNitrogenRatio", 40),
        TRICKLE_VALVE = Integer.getInteger("kombinat.ammoniaTrickleValve", 1);
    /** Outbound row z=0, return row z=-14. A vessel or tower is given by its corner. */
    private static final BlockPos LN2 = at(16, 0, -14), HYDROGEN_HOLDER = at(18, 0, -10), CELL = at(24, 1, -9),
        COMPRESSOR = at(25, 1, -1), CONVERTER = at(30, 0, -1), COOLER = at(37, 0, 0), SEPARATOR = at(44, 1, 0), EVAPORATOR = at(50, 0, -1),
        OXIDIZER = at(56, 0, -1), NITRIC_COOLER = at(63, 0, 0), NO_SEPARATOR = at(70, 1, 0), DIOXIDE = at(67, 0, -15), ABSORBER = at(61, 0, -14), NITRATE = at(50, 1, -15),
        BASIN = NITRATE.east(5).below(), CHEST = BASIN.east().south().below(2);
    /** The nitrogen's exchanger, twelve casings south from here: the liquid boils and the gas warms in the one run. */
    private static final BlockPos N2_EXCHANGER = at(16, 0, -9), NITROGEN_HOLDER = at(21, 0, 2);
    private static final int N2_LENGTH = 12;
    private static final BlockPos RECYCLE_HEATER = at(41, 0, -5), RECYCLE_WATER = at(36, 0, -2), RECYCLE_DRAIN = at(41, 0, -15);
    private static final int RECYCLE_LENGTH = 8;
    static final Map<String, Object> REPORT = new LinkedHashMap<>();
    /** Where to stand and what to look at for each screenshot; y counts from the floor. */
    private static final String[] SHOTS = {"overview", "aerial", "gasholders", "dcs-room", "graphic-panel-tags", "graphic-panel", "graphic-panel-hover"};
    private static final double[][] VIEWS = {{50, 30, 31, 48, 0, -3}, {48, 26, 0, 48, 0, -0.01}, {29, 7, 8, 21, 2, -3}, {41, 0, 15, 41, -0.05, 18}, {25.5, 1.4, 15.6, 25.5, 1.4, 9}, {25.5, 1.4, 15.6, 25.5, 1.4, 9}, {25.5, 1.4, 15.6, 25.5, 1.4, 9}};
    private static final Map<String, Integer> PEAK = new LinkedHashMap<>();
    /** The control room on the plant's south side: terminal on its inner south wall, window to the north. */
    private static final BlockPos TERMINAL = at(41, 1, 19), PANEL = at(15, 0, 9);
    private static volatile BlockPos linkRoot;
    /** The plant's frequency: every instrument link and the board are set to it, so they share one plant network. */
    private static final net.minecraft.world.item.ItemStack FREQ_A = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLUE_DYE), FREQ_B = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
    private static final java.util.UUID DCS_NETWORK = net.createkombinat.block.entity.InstrumentLinkBlockEntity.networkOf(net.createmod.catnip.data.Couple.create(
        com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency.of(FREQ_A), com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency.of(FREQ_B)));
    private static final Map<String, BlockPos> DCS_NODES = new LinkedHashMap<>();
    private static PlaytestPlant plant;
    private static ServerLevel level;
    static volatile String failure;
    static volatile boolean done;
    private static boolean compressing;
    private static double coldest = Double.MAX_VALUE;
    private static double recycleInK = Double.NaN, recycleOutK = Double.NaN;
    private static double recycleColdestK = Double.MAX_VALUE, recycleWarmestK = -Double.MAX_VALUE;
    private static double recyclePipeInK = Double.NaN, recyclePipeOutK = Double.NaN;
    private static List<BlockPos> nitrogenLine, hydrogenLine, separatorLine, liquidNitrogenLine;
    /** The control valves that set the flows now that every pump turns at 256 RPM: the trickle of liquid nitrogen, and the hydrogen with the nitrogen following it in ratio. */
    private static net.createkombinat.block.entity.SmartControlPipeBlockEntity trickleValve, hydrogenValve, nitrogenValve;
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
                    new LevelSettings("Kombinat ammonia gunpowder", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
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
                if (Boolean.getBoolean("kombinat.exportOnly")) {
                    phase = -2;
                    Files.writeString(mc.gameDirectory.toPath().resolve("ammonia-gunpowder-playtest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
                    LOG.info("AMMONIA GUNPOWDER EXPORT VERIFIED: {}", REPORT);
                    if (Boolean.getBoolean("kombinat.plantPhotos")) {
                        phase = 25;
                        ticks = 0;
                        mc.options.hideGui = true;
                        look(mc, PHOTOS[0]);
                        return;
                    }
                    mc.stop();
                    return;
                }
                phase = 3;
                ticks = 0;
                mc.options.fov().set(90);
                mc.options.hideGui = true;
                var server = mc.getSingleplayerServer();
                server.execute(() -> server.overworld().setDayTime(6000));
                look(mc, VIEWS[0]);
            } else if (phase == 25 && ++ticks % 65 == 0) {
                int shot = ticks / 65 - 1;
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "compact27-"+shot+".png", mc.getMainRenderTarget(), message -> {});
                if (shot + 1 < PHOTOS.length) look(mc, PHOTOS[shot+1]);
                else {
                    mc.options.hideGui = false;
                    view(mc, 48.5, Y, 14.5, 180, 12);
                    phase = 26;
                    ticks = 0;
                }
            } else if (phase == 26 && ++ticks > 35) {
                phase = -2;
                mc.stop();
            } else if (phase == 3 && mc.getToasts() != null && clearToasts(mc) && ++ticks % 80 == 0 && ticks / 80 <= SHOTS.length) {
                int shot = ticks / 80 - 1;
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "ammonia-gunpowder-" + SHOTS[shot] + ".png", mc.getMainRenderTarget(), message -> { });
                if (shot + 1 < SHOTS.length) {
                    mc.options.hideGui = !SHOTS[shot + 1].endsWith("hover");
                    // The board shows its tags without goggles and the measured values with them; only the client's copy of the helmet slot changes.
                    mc.player.setItemSlot(EquipmentSlot.HEAD, SHOTS[shot + 1].endsWith("tags") ? net.minecraft.world.item.ItemStack.EMPTY : AllItems.GOGGLES.asStack());
                    look(mc, SHOTS[shot + 1].endsWith("hover") ? hoverView(mc) : VIEWS[shot + 1]);
                }
                else {
                    mc.options.hideGui = false;
                    view(mc, 41.5, Y, 15.5, 180, 12);
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> server.saveEverything(false, true, true));
                    phase = 4;
                    ticks = 0;
                }
            } else if (phase == 4 && ++ticks > 40) {
                // The DCS screen on the terminal's first slot, once its snapshot has arrived.
                if (!(mc.screen instanceof PidControlScreen)) { mc.options.guiScale().set(2); mc.resizeDisplay(); mc.setScreen(new PidControlScreen(TERMINAL, 0)); }
                else if (((PidControlScreen) mc.screen).hasSnapshot() && ticks > 200) {
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, "ammonia-gunpowder-dcs-pid.png", mc.getMainRenderTarget(), message -> { });
                    phase = 5;
                    ticks = 0;
                }
            } else if (phase == 5 && ++ticks > 40) {
                // The settings screen of the product tank's gauge, as right-clicking it opens.
                if (!(mc.screen instanceof GraphicNodeScreen)) {
                    var board = (net.createkombinat.block.entity.InstrumentBoardBlockEntity) mc.level.getBlockEntity(PANEL);
                    for (int i = 0; i < board.nodes.size(); i++) if (board.nodes.get(i).info.root().equals(linkRoot)) GraphicNodeScreen.open(PANEL, i);
                } else if (ticks > 80) {
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, "ammonia-gunpowder-gauge-settings.png", mc.getMainRenderTarget(), message -> { });
                    phase = 6;
                    ticks = 0;
                }
            } else if (phase == 6 && ++ticks > 40) {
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

    private static boolean clearToasts(Minecraft mc) { mc.getToasts().clear(); return true; }

    /** Aims the crosshair at the product tank's slot on the screen (slot to block coordinates as the renderer does). */
    private static double[] hoverView(Minecraft mc) {
        var screen = (net.createkombinat.block.entity.InstrumentBoardBlockEntity) mc.level.getBlockEntity(PANEL);
        for (var n : screen.nodes) if (n.info.root().equals(linkRoot)) {
            // The board faces south, so its right is +x; the gauges hang on its front face, 13 px into the block. view() stands at the cell centre (+.5), hence the -.5 on x and z.
            double x = PANEL.getX() + (n.slotX + .5) * .5 - .5;
            return new double[] {x, 0.6, 13.5, x, (n.slotY + .5) * .5 - 1.62, 9 + 13 / 16.0 - .5};
        }
        throw new IllegalStateException("The product tank is not on the screen");
    }

    /** Stands at the first three coordinates of the view and looks at the last three. */
    private static final double[][] PHOTOS = {
        {45, 37, 19, 42, 0, -4}, {78, 18, -26, 59, 0, -7}, {11, 17, -22, 26, 0, -4}, {43, 38, -2, 43, 0, -3}
    };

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

    static void build(ServerLevel lvl, ServerPlayer player) {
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
        var nitrogen = ThermalControlGameTests.build(level, N2_EXCHANGER, Direction.EAST, N2_LENGTH);
        BlockPos nitrogenEnd = N2_EXCHANGER.south(N2_LENGTH - 1);
        PlaytestPlant.require(nitrogen.members().size() == N2_LENGTH && nitrogen.members().contains(nitrogenEnd), "Nitrogen exchanger must face south");
        GunpowderPlant.creative(nitrogenEnd.west(4), true);
        GunpowderPlant.creative(N2_EXCHANGER.west(4), false);
        holder(NITROGEN_HOLDER);
        holder(HYDROGEN_HOLDER);
        GunpowderPlant.cell(CELL);
        plant.support(CELL.offset(3, 1, -3));
        plant.support(CELL.offset(4, 1, -3));
        plant.support(CELL.offset(5, 0, -3));
        GunpowderPlant.creative(CELL.south(4), true);
        // Compression and synthesis.
        plant.compressor(COMPRESSOR, 256);
        plant.support(COMPRESSOR.south());
        plant.support(COMPRESSOR.south(2));
        var converter = ReactionTowerGameTests.tower(level, CONVERTER, 6, ItemStack.EMPTY);
        for (int i = 0; i < 6; i++) converter.insert(CEItems.IRON_CATALYST.toStack());
        plant.burner(CONVERTER.below(), BlazeBurnerBlock.HeatLevel.KINDLED);
        exchanger(COOLER, true);
        HaberBoschGameTests.separator(level, SEPARATOR);
        var recycleHeater = ThermalControlGameTests.build(level, RECYCLE_HEATER, Direction.SOUTH, RECYCLE_LENGTH);
        PlaytestPlant.require(recycleHeater.members().size() == RECYCLE_LENGTH && recycleHeater.members().contains(RECYCLE_HEATER.west(RECYCLE_LENGTH - 1))
            && recycleHeater.getBlockState().getValue(ThermalMachineBlock.FACING) == Direction.WEST, "The recycle heater runs west: " + recycleHeater.members());
        GunpowderPlant.creative(RECYCLE_WATER, false);
        GunpowderPlant.creative(RECYCLE_DRAIN, false);
        GunpowderPlant.vessel(EVAPORATOR, HeatCondition.HEATED);
        // Nitric acid.
        var oxidizer = ReactionTowerGameTests.tower(level, OXIDIZER, 3, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) oxidizer.insert(CEItems.OXIDATION_CATALYST.toStack());
        plant.burner(OXIDIZER.below(), BlazeBurnerBlock.HeatLevel.SEETHING);
        exchanger(NITRIC_COOLER);
        HaberBoschGameTests.separator(level, NO_SEPARATOR);
        var dioxide = ReactionTowerGameTests.tower(level, DIOXIDE, 3, ItemStack.EMPTY);
        AbsorptionTowerGameTests.tower(level, ABSORBER, 4, Direction.NORTH);
        GunpowderPlant.creative(ABSORBER.west(3), true);
        // Ammonium nitrate, and gunpowder in a mixer over a basin, turned through two cogs from a motor on the floor.
        GunpowderPlant.vessel(NITRATE, HeatCondition.NONE);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) if (x != 2 || z != 0) plant.put(NITRATE.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
        plant.put(BASIN, AllBlocks.BASIN.getDefaultState().setValue(BasinBlock.FACING, Direction.DOWN));
        plant.put(BASIN.above(2), AllBlocks.MECHANICAL_MIXER.getDefaultState());
        plant.put(BASIN.above(2).east(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.put(BASIN.above(2).east(2), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.put(BASIN.above().east(2), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.motor(BASIN.east(2), Direction.UP);
        // Extract only finished product so the hopper cannot drain the ingredients.
        plant.put(BASIN.below(), AllBlocks.SMART_CHUTE.getDefaultState());
        ((com.simibubi.create.foundation.blockEntity.SmartBlockEntity) level.getBlockEntity(BASIN.below()))
            .getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour.TYPE)
            .setFilter(new net.minecraft.world.item.ItemStack(Items.GUNPOWDER));
        plant.put(CHEST.above(), Blocks.AIR.defaultBlockState());
        plant.put(CHEST, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        GunpowderPlant.hoppers(List.of(BASIN.below(2), BASIN.east().below(2)), CHEST);
        GunpowderPlant.hoppers(List.of(NITRATE.offset(2, -1, 0), NITRATE.offset(3, -1, 0), NITRATE.offset(4, -1, 0)), BASIN);
        GunpowderPlant.feeder(BASIN.north(), Direction.SOUTH, Items.CHARCOAL, "木炭");
        GunpowderPlant.feeder(BASIN.south(), Direction.NORTH, CEItems.SULFUR_DUST.get(), "硫黄");

        // Nitrogen is stored cold, as liquid in the cryogenic tank (a water-sealed gas holder holds no gas below 0 deg C). It boils in a long shell-and-tube exchanger against water
        // and leaves it warmed above 0 deg C, into a separate gas holder; the hydrogen holder's gas goes on to the compressor's suction.
        liquidNitrogenLine = line(Direction.SOUTH, LN2.south(), List.of(N2_EXCHANGER.north()), Direction.SOUTH);
        line(Direction.EAST, nitrogenEnd.west(3), List.of(nitrogenEnd.west(), nitrogenEnd.west().above(), nitrogenEnd.above()), Direction.DOWN);
        line(Direction.UP, N2_EXCHANGER.above(), List.of(N2_EXCHANGER.west().above(), N2_EXCHANGER.west(), N2_EXCHANGER.west(3)), Direction.WEST);
        line(Direction.SOUTH, nitrogenEnd.south(), List.of(at(20, 0, 3)), Direction.EAST);
        nitrogenLine = line(Direction.NORTH, at(22, 0, 1), List.of(at(22, 0, -2), at(25, 0, -2), at(25, 1, -2)), Direction.SOUTH);
        hydrogenLine = line(Direction.SOUTH, at(19, 0, -7), List.of(at(19, 0, -4), at(25, 0, -4), at(25, 1, -4), at(25, 1, -3)), Direction.SOUTH);
        // The hydrogen joins the nitrogen at a tee in front of the compressor's eye: one pipe takes the two gases on as a mixture.
        plant.branch(PlaytestPlant.suction(COMPRESSOR), Direction.NORTH);
        // Each pump stands near the tee: a pump's pressure runs up to 16 cells into every branch, so a farther one would push its gas back into the other line.
        plant.nearEnd.add(nitrogenLine);
        plant.nearEnd.add(hydrogenLine);
        // The cell takes water through its floor and gives hydrogen west and oxygen east.
        line(Direction.NORTH, CELL.south(3), List.of(CELL.south(3).below(), CELL.below()), Direction.UP);
        line(Direction.WEST, CELL.west(), List.of(CELL.west().below(), at(21, 0, -9)), Direction.WEST);
        // The oxygen runs along the north side to the two towers that burn with it, split at the first.
        BlockPos split = at(57, 0, -8);
        line(Direction.EAST, CELL.east(), List.of(at(27, 1, -9), at(27, 0, -9), at(27, 0, -8), split, at(57, 0, -2)), Direction.SOUTH);
        plant.branch(split, Direction.EAST);
        line(Direction.EAST, split.east(), List.of(at(68, 0, -8), at(68, 0, -12)), Direction.NORTH);
        // Compression: the nitrogen and the hydrogen join at a tee in front of the compressor's eye into one mixture at the atmosphere;
        // the compressor lifts it, about fourteenfold at 256 RPM, to the converter's pressure.
        line(Direction.UP, PlaytestPlant.discharge(COMPRESSOR), List.of(at(29, 3, -1), at(29, 3, 0), at(29, 0, 0)), Direction.EAST);
        // Synthesis: the hot gas through an exchanger chilled by liquid nitrogen (water cannot cool it below the ammonia's condensing point at this pressure) to the separator,
        // which condenses the ammonia: the liquid goes on to be boiled and the unreacted nitrogen and hydrogen go back.
        line(Direction.EAST, at(33, 0, 0), List.of(at(36, 0, 0)), Direction.EAST);
        coolerWater(COOLER);
        separatorLine = line(Direction.EAST, COOLER.east(3), List.of(at(40, 0, -1), at(44, 0, -1), SEPARATOR.above().north()), Direction.SOUTH);
        line(Direction.DOWN, SEPARATOR.below(), List.of(at(49, 0, 0)), Direction.EAST);
        // Cold recycle enters the east end; warm water flows countercurrent from the west shell port.
        line(Direction.UP, SEPARATOR.above(2), List.of(at(44, 3, -5), at(44, 0, -5), RECYCLE_HEATER.east()), Direction.WEST);
        line(Direction.WEST, RECYCLE_HEATER.west(RECYCLE_LENGTH), List.of(at(31, 0, -5), at(31, 0, -2)), Direction.SOUTH);
        line(Direction.NORTH, RECYCLE_WATER.north(), List.of(RECYCLE_WATER.north(2), at(34, 0, -4), at(34, 1, -4), at(34, 1, -5)), Direction.DOWN);
        line(Direction.UP, RECYCLE_HEATER.above(), List.of(at(41, 1, -10), at(41, 0, -10), RECYCLE_DRAIN.south()), Direction.NORTH);
        // Two lines leave the boiling ammonia's roof, to the oxidiser and to the nitrate tank, each with its own pumps.
        line(Direction.UP, EVAPORATOR.offset(1, 2, 2), List.of(at(53, 2, 1), at(53, 0, 1), at(55, 0, 1), at(55, 0, 0)), Direction.EAST);
        line(Direction.UP, EVAPORATOR.offset(2, 2, 0), List.of(at(52, 2, -10), at(52, 0, -10), at(52, 0, -11), at(52, 1, -11), NITRATE.offset(2, 0, 3)), Direction.NORTH);
        // Nitric acid: the oxidiser's gas cooled and split from its water in the drum; the nitric oxide oxidised and absorbed.
        line(Direction.EAST, at(59, 0, 0), List.of(at(62, 0, 0)), Direction.EAST);
        coolerWater(NITRIC_COOLER);
        line(Direction.EAST, NITRIC_COOLER.east(3), List.of(at(67, 0, 0), at(67, 2, 0), NO_SEPARATOR.above().west()), Direction.EAST);
        line(Direction.DOWN, NO_SEPARATOR.below(), List.of(at(70, 0, -5)), Direction.NORTH);
        GunpowderPlant.creative(at(70, 0, -6), false);
        // Turn at the drum, then run west beside the oxygen header. The two vessels share a short northbound feed.
        line(Direction.UP, NO_SEPARATOR.above(2), List.of(at(72, 3, 0), at(72, 0, 0), at(72, 0, -14), DIOXIDE.offset(3, 0, 1)), Direction.WEST);
        line(Direction.WEST, DIOXIDE.offset(-1, 0, 1), List.of(at(64, 0, -14), at(64, 0, -17), at(61, 0, -17), at(61, 1, -17), ABSORBER.above().north(2)), Direction.SOUTH);
        line(Direction.NORTH, ABSORBER.above(3).north(2), List.of(at(61, 3, -18), at(68, 3, -18), at(68, 0, -18), DIOXIDE.east().north()), Direction.SOUTH);
        line(Direction.EAST, ABSORBER.west(2), List.of(at(59, 4, -14), ABSORBER.above(4)), Direction.DOWN);
        line(Direction.NORTH, ABSORBER.north(2), List.of(at(59, 0, -16), at(59, 0, -18), at(51, 0, -18), at(51, 1, -18), NITRATE.east().north()), Direction.SOUTH);
        plant.pumpRoutes(List.of());
        // Keep pumps at full speed. Each independent line is throttled by its own valve.
        for (var drive : plant.DRIVES) ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity) level.getBlockEntity(drive[1])).generatedSpeed.setValue(256);
        for (var route : plant.ROUTES) {
            @SuppressWarnings("unchecked") var cells = (List<BlockPos>) route[0];
            rack(cells);
        }
        plant.requireIsolated();

        dcsHardware();
        sign(14, -14, "液体窒素");
        sign(14, -7, "窒素蒸発器");
        sign(14, 0, "窒素加温器（水）");
        sign(22, 5, "窒素ガスホルダー");
        sign(17, -7, "水素ガスホルダー");
        sign(22, -6, "電解槽（水素・酸素）");
        sign(28, 3, "圧縮機（手前のT字で窒素と水素が合流）");
        sign(31, 3, "アンモニア合成塔");
        sign(38, 2, "冷却器（液体窒素）");
        sign(45, 2, "アンモニア分離器");
        sign(51, 4, "アンモニア蒸発器");
        sign(57, 4, "アンモニア酸化塔");
        sign(64, 2, "冷却器");
        sign(71, 3, "一酸化窒素の気液分離器");
        sign(68, -11, "二酸化窒素塔");
        sign(61, -11, "硝酸吸収塔");
        sign(50, -11, "硝酸アンモニウム");
        sign(56, -12, "火薬");
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        REPORT.put("world", WORLD);
        GunpowderArchitecture.build(level);
        check();
    }

    /** A smart control pipe on the straight cell of {@code line} nearest its end past its last pump, else the one nearest that pump before it. */
    private static net.createkombinat.block.entity.SmartControlPipeBlockEntity valveOn(List<BlockPos> line) {
        int pump = -1;
        for (int i = 0; i < line.size(); i++) if (plant.PUMPS.contains(line.get(i))) pump = i;
        var order = new ArrayList<Integer>();
        for (int i = line.size() - 2; i > pump; i--) order.add(i);
        for (int i = pump - 1; i > 0; i--) order.add(i);
        order.add(line.size() - 1);
        order.add(0);
        for (int i : order) {
            BlockPos cell = line.get(i);
            var state = level.getBlockState(cell);
            if (!state.is(CETransport.STAINLESS_STRAIGHT_PIPE.get())) continue;
            var axis = state.getValue(BlockStateProperties.AXIS);
            level.setBlock(cell, net.createkombinat.registry.CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, axis), 3);
            level.setBlock(cell, Block.updateFromNeighbourShapes(level.getBlockState(cell), level, cell), 3);
            REPORT.put("valve " + line.getFirst().toShortString(), cell.toShortString());
            return (net.createkombinat.block.entity.SmartControlPipeBlockEntity) level.getBlockEntity(cell);
        }
        throw new IllegalStateException("No straight cell for a valve on the line from " + line.getFirst().toShortString());
    }

    /** Field transmitters on the main equipment (one network), a smart control pipe on the ammonia feed and the control room. */
    private static void dcsHardware() {
        BlockPos valve = at(47, 0, 0);
        PlaytestPlant.require(com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, valve) != null, "The ammonia feed line has a plain pipe at " + valve.toShortString() + ": " + level.getBlockState(valve));
        level.setBlock(valve, net.createkombinat.registry.CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
        level.setBlock(valve, Block.updateFromNeighbourShapes(level.getBlockState(valve), level, valve), 3);
        // Flow control with every pump at 256 RPM: the liquid nitrogen's trickle, and the two gases into the tee, the nitrogen following the hydrogen in ratio.
        trickleValve = valveOn(liquidNitrogenLine);
        trickleValve.setSetting(TRICKLE_VALVE);
        hydrogenValve = valveOn(hydrogenLine);
        hydrogenValve.setSetting(0);
        nitrogenValve = valveOn(nitrogenLine);
        PlaytestPlant.require(net.createkombinat.control.ControlLinking.linkLocal(nitrogenValve, hydrogenValve.getBlockPos()), "The nitrogen valve follows the hydrogen valve");
        nitrogenValve.setSetting(NITROGEN_RATIO);
        for (var route : plant.ROUTES) {
            @SuppressWarnings("unchecked") var cells = (List<BlockPos>) route[0];
            if (cells.stream().anyMatch(p -> level.getBlockEntity(p) instanceof net.createkombinat.block.entity.SmartControlPipeBlockEntity)) continue;
            // Limit both draws from the shared vessel so neither branch can starve the other.
            int setting = cells.getFirst().equals(EVAPORATOR.offset(1, 2, 2)) ? 3 : cells.getFirst().equals(EVAPORATOR.offset(2, 2, 0)) ? 1 : 100;
            valveOn(cells).setSetting(setting);
        }
        // Use ordinary pipes after the drives and valves have reserved their straight spans.
        for (var pos : plant.LINES) {
            var state = level.getBlockState(pos);
            if (!state.is(CETransport.STAINLESS_STRAIGHT_PIPE.get())) continue;
            var axis = state.getValue(BlockStateProperties.AXIS);
            boolean crowded = false;
            for (var side : Direction.values()) if (side.getAxis() != axis) {
                var beside = pos.relative(side);
                if (plant.LINES.contains(beside) || level.getCapability(Capabilities.FluidHandler.BLOCK, beside, side.getOpposite()) != null) crowded = true;
            }
            if (crowded) continue;
            var pipe = CETransport.STAINLESS_PIPE.get().defaultBlockState();
            for (var side : Direction.values()) pipe = pipe.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side), side.getAxis() == axis);
            level.setBlock(pos, pipe, 3);
        }
        plant.requireIsolated();
        REPORT.put("valves", plant.LINES.stream().filter(p -> level.getBlockEntity(p) instanceof net.createkombinat.block.entity.SmartControlPipeBlockEntity).count());
        DCS_NODES.put("LN2", mount(LN2, false));
        DCS_NODES.put("N2", mount(NITROGEN_HOLDER, false));
        DCS_NODES.put("H2", mount(HYDROGEN_HOLDER, false));
        // Only the compressor's port cells resolve to it, and a pipe stands on each; its transmitter reads the discharge line instead (a pipe sensor).
        DCS_NODES.put("COMPRESSOR", mount(PlaytestPlant.discharge(COMPRESSOR), true));
        DCS_NODES.put("REACTOR", mount(CONVERTER.offset(1, 0, 1), false));
        DCS_NODES.put("SEPARATOR", mount(SEPARATOR, false));
        DCS_NODES.put("VALVE", mount(valve, true));
        DCS_NODES.put("NH3", mount(EVAPORATOR, false));
        DCS_NODES.put("RECYCLE-IN", mount(RECYCLE_HEATER.east(), true));
        DCS_NODES.put("RECYCLE-HX", mount(RECYCLE_HEATER, false));
        DCS_NODES.put("RECYCLE-OUT", mount(RECYCLE_HEATER.west(RECYCLE_LENGTH), true));
        DCS_NODES.forEach((name, pos) -> REPORT.put("dcs " + name, pos.toShortString()));
        // The room: iron walls, a window to the plant, lanterns in the roof, a gap for a door in the east wall.
        var wall = Blocks.IRON_BLOCK.defaultBlockState();
        int stray = 0;
        for (int x = 12; x <= 44; x++) for (int z = 8; z <= 20; z++) for (int y = 0; y <= 7; y++) if (!level.getBlockState(at(x, y, z)).isAir()) stray++;
        LOG.info("AMMONIA GUNPOWDER control room site holds {} blocks", stray);
        for (int x = 12; x <= 44; x++) for (int z = 8; z <= 20; z++) {
            plant.put(at(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
            boolean edge = x == 12 || x == 44 || z == 8 || z == 20;
            for (int y = 0; y <= 6; y++) {
                BlockPos c = at(x, y, z);
                if (edge) plant.put(c, wall);
                else level.removeBlock(c, false);
            }
            plant.put(at(x, 7, z), (x + z) % 2 == 0 && !edge ? Blocks.SEA_LANTERN.defaultBlockState() : wall);
        }
        for (int x = 41; x <= 43; x++) for (int y = 1; y <= 2; y++) plant.put(at(x, y, 8), Blocks.GLASS.defaultBlockState());
        for (int y = 0; y <= 1; y++) level.removeBlock(at(44, y, 10), false);
        // The instrument board: 22x6 blocks on the inner north wall, facing south, wide enough for the plant laid out as it stands with room for the lines.
        for (int x = 15; x <= 36; x++) for (int y = 0; y <= 5; y++)
            level.setBlock(at(x, y, 9), net.createkombinat.registry.CEHeating.INSTRUMENT_BOARD.get().defaultBlockState().setValue(net.createkombinat.block.InstrumentBoardBlock.FACING, Direction.SOUTH), 3);
        var terminal = net.createkombinat.registry.CEHeating.DCS_TERMINAL.get().defaultBlockState()
            .setValue(net.createkombinat.block.DcsTerminalBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL).setValue(net.createkombinat.block.DcsTerminalBlock.FACING, Direction.NORTH);
        level.setBlock(TERMINAL, terminal, 3);
        if (level.getBlockEntity(TERMINAL) instanceof net.createkombinat.block.entity.DcsTerminalBlockEntity be) for (int i = 0; i < 4; i++) be.addSlot(i, DCS_NETWORK);
        plantLinks();
    }

    /**
     * An instrument link on every other piece of equipment in the plant, so the board shows the whole plant: every machine or vessel whose master is not read yet.
     * Pumps are left out (they are part of the line), as are plain pipes, which have no master.
     */
    private static void plantLinks() {
        var linked = new java.util.HashSet<BlockPos>();
        for (var pos : DCS_NODES.values()) linked.add(net.createkombinat.control.ProcessMeasurement.master(level, pos.relative(level.getBlockState(pos).getValue(net.createkombinat.block.InstrumentLinkBlock.FACING).getOpposite())));
        linked.add(COMPRESSOR); // its discharge port carries the compressor's link
        var masters = new java.util.LinkedHashSet<BlockPos>();
        var rings = new java.util.ArrayList<BlockPos>();
        for (int x = 0; x <= 76; x++) for (int z = -21; z <= 14; z++) for (int y = -1; y <= 10; y++) {
            var master = net.createkombinat.control.ProcessMeasurement.master(level, at(x, y, z));
            if (master == null || linked.contains(master) || net.createkombinat.dcs.DeviceType.classify(level.getBlockEntity(master)) == net.createkombinat.dcs.DeviceType.PUMP) continue;
            // Burners heat the towers above them and the compressor's ports belong to the compressor: neither is a facility of its own.
            if (level.getBlockEntity(master) instanceof com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity || master.closerThan(COMPRESSOR, 3)) continue;
            // The absorber reads through its ring ports, one per storey: one link (the highest with room) stands for the tower.
            if (level.getBlockState(master).is(net.createkombinat.registry.CEReactor.LARGE_ABSORPTION_RING.get())) { rings.addFirst(master); continue; }
            if (!(level.getBlockEntity(master) instanceof net.createkombinat.block.entity.SmartControlPipeBlockEntity)) masters.add(master);
        }
        int placed = 0;
        for (var master : masters) {
            LOG.info("AMMONIA GUNPOWDER link {} {}", master.toShortString(), BuiltInRegistries.BLOCK.getKey(level.getBlockState(master).getBlock()));
            try { mount(master, false); placed++; }
            catch (IllegalStateException crowded) { LOG.warn("AMMONIA GUNPOWDER no free cell for a link at {} {}", master.toShortString(), level.getBlockState(master)); }
        }
        for (var ring : rings) try { mount(ring, false); placed++; break; } catch (IllegalStateException crowded) { }
        REPORT.put("plantLinks", placed + "/" + (masters.size() + 1));
    }

    /** Puts an instrument link on a free cell beside the device (or its multiblock), clear of pipes, set to the plant's frequency. */
    private static BlockPos mount(BlockPos device, boolean exact) { return mount(device, exact, FREQ_A, FREQ_B); }

    /** As above, set to the frequency {@code a} + {@code b}, for a board of another network. */
    static BlockPos mount(BlockPos device, boolean exact, net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        return mount(level, device, exact, a, b);
    }

    static BlockPos mount(ServerLevel level, BlockPos device, boolean exact, net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        BlockPos master = exact ? device : net.createkombinat.control.ProcessMeasurement.master(level, device);
        PlaytestPlant.require(master != null, "No measurable device at " + device.toShortString());
        for (int pass = 0; pass < 2; pass++) for (Direction side : new Direction[] {Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.NORTH, Direction.UP})
            for (int y = -2; y <= 2; y++) for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                BlockPos p = device.offset(dx, y, dz), target = p.relative(side.getOpposite());
                if (!level.getBlockState(p).isAir()) continue;
                if (exact ? !target.equals(master) : !master.equals(net.createkombinat.control.ProcessMeasurement.master(level, target))) continue;
                boolean crowded = false;
                for (Direction d : Direction.values()) if (com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, p.relative(d)) != null) crowded = true;
                if (crowded && pass == 0 || p.getY() < Y) continue;
                level.setBlock(p, net.createkombinat.registry.CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(net.createkombinat.block.InstrumentLinkBlock.FACING, side), 3);
                ((net.createkombinat.block.entity.InstrumentLinkBlockEntity) level.getBlockEntity(p)).frequency(a, b);
                return p;
            }
        throw new IllegalStateException("No free cell for a transmitter at " + device.toShortString());
    }

    /** Once the transmitters have resolved: canvas positions left to right in process order, the terminal's four faces, the interlock and a pipe rescan. */
    private static void dcsSetup() {
        var data = net.createkombinat.dcs.PlantNetworkSavedData.get(level.getServer());
        var network = data.network(DCS_NETWORK);
        PlaytestPlant.require(network != null && network.nodes.size() >= DCS_NODES.size(), "The DCS network has " + (network == null ? "no" : network.nodes.size()) + " nodes");
        float[][] canvas = {{-115, -50}, {0, -50}, {0, 50}, {115, 0}, {235, 0}, {355, 0}, {455, 0}, {565, 0}, {355, -130}, {235, -130}, {115, -130}};
        int i = 0;
        var tags = new LinkedHashMap<String, String>();
        for (var entry : DCS_NODES.entrySet()) {
            var node = network.nodes.get(net.minecraft.core.GlobalPos.of(level.dimension(), entry.getValue()));
            PlaytestPlant.require(node != null && node.device != null && node.tag != null, "The transmitter for " + entry.getKey() + " reads nothing");
            node.canvasX = canvas[i][0];
            node.canvasY = canvas[i++][1];
            node.placed = true;
            tags.put(entry.getKey(), node.tag);
        }
        network.name = "NH3-PLANT";
        if (level.getBlockEntity(TERMINAL) instanceof net.createkombinat.block.entity.DcsTerminalBlockEntity be) {
            int slot = 0;
            for (String key : new String[] {"REACTOR", "SEPARATOR", "NH3", "VALVE"}) be.show(slot++, tags.get(key));
        }
        // The product tank must not overfill: above 90 % the feed valve goes to 0 %.
        String refused = net.createkombinat.dcs.Interlocks.update(level.getServer(), network,
            new net.createkombinat.dcs.Interlocks.Rule(-1, tags.get("NH3"), net.createkombinat.dcs.Interlocks.Metric.LEVEL, "", true, 90, tags.get("VALVE"), 0, true, false));
        PlaytestPlant.require(refused == null, "Interlock refused: " + refused);
        data.rescan(level, network);
        data.setDirty();
        REPORT.put("dcsTags", tags);
        LOG.info("AMMONIA GUNPOWDER DCS tags {} edges {}", tags, network.edges);
    }

    /** Sets the instrument board to the plant's frequency, now that the pipes carry fluid, lays it out and puts the product tank in pull mode. */
    private static void graphicPanel() {
        var screen = layoutBoard(PANEL, FREQ_A, FREQ_B, 22, 6);
        var product = net.createkombinat.dcs.PlantNetworkSavedData.get(level.getServer()).network(DCS_NETWORK).nodes.get(net.minecraft.core.GlobalPos.of(level.dimension(), DCS_NODES.get("NH3")));
        PlaytestPlant.require(product != null && product.device != null, "The product tank's link reads nothing");
        linkRoot = product.device.pos();
        int placed = screen.nodes.size();
        for (int i = 0; i < screen.nodes.size(); i++) {
            var n = screen.nodes.get(i);
            LOG.info("AMMONIA GUNPOWDER PANEL node {} {} {} at {},{}", i, n.info.type(), n.info.root().toShortString(), n.slotX, n.slotY);
            if (n.info.root().equals(linkRoot)) LOG.info("AMMONIA GUNPOWDER PANEL pull on {} -> {}", i, screen.apply(i, 80, 30, true, false));
        }
        LOG.info("AMMONIA GUNPOWDER PANEL edges {}", screen.edges);
        REPORT.put("graphicPanelNodes", placed);
    }

    /** Sets the {@code w}x{@code h} instrument board whose controller is at {@code panel} to the frequency {@code a} + {@code b} and lays its network out. */
    static net.createkombinat.block.entity.InstrumentBoardBlockEntity layoutBoard(BlockPos panel, net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b, int w, int h) {
        var screen = (net.createkombinat.block.entity.InstrumentBoardBlockEntity) level.getBlockEntity(panel);
        PlaytestPlant.require(screen != null && screen.isController() && screen.w == w && screen.h == h, "The instrument board did not join into " + w + "x" + h);
        screen.frequency(a, b);
        int placed = screen.update(level);
        PlaytestPlant.require(placed > 0, "The panel needs " + -placed + " slots");
        for (var n : screen.nodes) LOG.info("BOARD {} node {} {} at {},{}", panel.toShortString(), n.info.type(), n.info.root().toShortString(), n.slotX, n.slotY);
        return screen;
    }

    /** Gauge pairs whose symbols or tag plates overlap on the board. */
    static int overlaps(net.createkombinat.block.entity.InstrumentBoardBlockEntity board) {
        int count = 0;
        for (int i = 0; i < board.nodes.size(); i++) for (int j = i + 1; j < board.nodes.size(); j++) {
            var a = board.nodes.get(i);
            var b = board.nodes.get(j);
            if (net.createkombinat.dcs.GraphicLayout.clash(a.slotX, a.slotY, a.info.type(), b.slotX, b.slotY, b.info.type())) count++;
        }
        return count;
    }

    private static void sign(int x, int z, String label) { plant.sign(at(x, 0, z), label); }

    /** A telescoping gas holder, three tanks wide and high, on the floor. */
    private static void holder(BlockPos corner) {
        var holder = GasBellGameTests.build(level, corner, 3, 3);
        PlaytestPlant.require(holder.formed(), "The gas holder at " + corner.toShortString() + " forms: " + holder.status());
    }

    private static void exchanger(BlockPos first) { exchanger(first, false); }
    private static void exchanger(BlockPos first, boolean chilled) { exchanger(first, chilled, 3); }

    /** A shell-and-tube exchanger of {@code length} casings along east from {@code first}, cooled by water or when {@code chilled} by liquid nitrogen, with the pipes to its ends laid by {@link #coolerWater}. */
    private static void exchanger(BlockPos first, boolean chilled, int length) {
        var cooler = ThermalControlGameTests.build(level, first, Direction.NORTH, length);
        PlaytestPlant.require(cooler.getBlockState().getValue(ThermalMachineBlock.FACING) == Direction.EAST && cooler.members().size() == length && cooler.members().contains(first.east(length - 1)), "The cooler's tubes run east: " + cooler.members());
        GunpowderPlant.creative(first.offset(length - 1, 0, 4), !chilled);
        if (chilled) GunpowderPlant.LIQUID_NITROGEN.add(first.offset(2, 0, 4));
    }

    /** The coolant (water, or liquid nitrogen for a chilled exchanger) from its creative tank into the shell over the cooler's last casing, and what leaves from the first to a void. */
    private static void coolerWater(BlockPos first) { coolerWater(first, 3); }
    private static void coolerWater(BlockPos first, int length) {
        BlockPos in = first.offset(length - 1, 0, 3);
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
        var box = new AABB(-6, Y, -24, 80, Y + 32, 23);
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
        var warmWater = new FluidStack(Fluids.WATER, 1_000);
        net.createkombinat.thermal.FluidState.setKelvin(warmWater, 333.15);
        plant.supply(RECYCLE_WATER, warmWater);
        for (BlockPos chill : GunpowderPlant.LIQUID_NITROGEN) plant.supply(chill, FluidForm.LIQUID_NITROGEN.stack(1_000));
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, LN2, Direction.SOUTH);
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
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, N2_EXCHANGER.south(N2_LENGTH - 1), Direction.SOUTH);
        return handler == null ? "-" : PlaytestPlant.describe(handler.getFluidInTank(0));
    }

    /** Notes the temperature of the nitrogen gas the exchanger gives, and fails if it leaves colder than 0 deg C, which no gas holder or ordinary pipe line is rated for. */
    private static void requireWarmNitrogen() {
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, N2_EXCHANGER.south(N2_LENGTH - 1), Direction.SOUTH);
        var gas = handler == null ? net.neoforged.neoforge.fluids.FluidStack.EMPTY : handler.getFluidInTank(0);
        if (gas.isEmpty() || !gas.is(net.createkombinat.registry.CEFluids.NITROGEN_GAS.get())) return;
        double kelvin = FluidThermal.kelvin(gas);
        if (kelvin < coldest) {
            coldest = kelvin;
            LOG.info("AMMONIA GUNPOWDER nitrogen leaves the exchangers at {} K (tick {})", kelvin, serverTicks);
        }
        PlaytestPlant.require(kelvin >= 273.15, "The nitrogen leaves the exchangers below 0 deg C: " + kelvin + " K");
    }

    /** Measure the actual tube-side tanks while the recycle heater is exchanging and retain observations through intermittent flows. */
    private static void measureRecycle() {
        if (!(level.getBlockEntity(RECYCLE_HEATER) instanceof net.createkombinat.block.entity.ReactorMachineBlockEntity heater)) return;
        var in = net.createkombinat.transport.PipeMaterial.contents(level.getBlockEntity(RECYCLE_HEATER.east()));
        var out = net.createkombinat.transport.PipeMaterial.contents(level.getBlockEntity(RECYCLE_HEATER.west(RECYCLE_LENGTH)));
        if (!in.isEmpty()) recyclePipeInK = net.createkombinat.thermal.FluidState.kelvin(in);
        if (!out.isEmpty()) {
            recyclePipeOutK = net.createkombinat.thermal.FluidState.kelvin(out);
            if (recyclePipeOutK >= 273.15 && recyclePipeOutK > recyclePipeInK && !REPORT.containsKey("recycleFlowWarmedAt")) {
                REPORT.put("dcsRecycleWarmedInletK", recyclePipeInK);
                REPORT.put("dcsRecycleWarmedOutletK", recyclePipeOutK);
                mark("recycleFlowWarmed");
            }
        }
        var inlet = heater.thermal().tank(0);
        var outlet = heater.thermal().tank(1);
        if (!inlet.isEmpty()) {
            recycleInK = inlet.kelvin();
            recycleColdestK = Math.min(recycleColdestK, recycleInK);
        }
        if (!outlet.isEmpty()) {
            recycleOutK = outlet.kelvin();
            recycleWarmestK = Math.max(recycleWarmestK, recycleOutK);
            if (recycleOutK >= 273.15 && recycleOutK > recycleInK && !REPORT.containsKey("recycleWarmedAt")) {
                REPORT.put("recycleWarmedInletK", recycleInK);
                REPORT.put("recycleWarmedOutletK", recycleOutK);
                mark("recycleWarmed");
            }
        }
    }

    /** The compressor's status and the pressure ratio of its last pass. */
    private static String compressor() {
        return level.getBlockEntity(COMPRESSOR) instanceof CentrifugalTurbomachineBlockEntity t ? t.status() + " x" + String.format(java.util.Locale.ROOT, "%.2f", t.ratio())
            + " | suction " + contents(t.inlet().getFluid()) + " | discharge " + contents(t.outlet().getFluid()) : "-";
    }

    /** What a gas tank holds, by component. */
    private static String contents(net.neoforged.neoforge.fluids.FluidStack stack) {
        return stack.isEmpty() ? "-" : stack.getAmount() + " mB " + net.createkombinat.mixture.MixtureHelper.extractContents(stack).amounts() + " " + Math.round(net.createkombinat.thermal.FluidState.pascal(stack) / 1000) + " kPa";
    }

    private static String status() {
        var converter = level.getBlockEntity(CONVERTER.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        var oxidizer = level.getBlockEntity(OXIDIZER.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        var dioxide = level.getBlockEntity(DIOXIDE.offset(1, 0, 1)) instanceof ReactionTowerBlockEntity t ? t : null;
        return "\n  pumps         " + pumps() + "\n  valves        LN2 " + trickleValve.flow() + " H2 " + hydrogenValve.flow() + " N2 " + nitrogenValve.flow() + " mB/t (N2 opening " + nitrogenValve.opening() + ")" + "\n  N2 exchanger  " + exchangerOut() + "\n  hydrogen      " + gas(HYDROGEN_HOLDER) + " mB in the holder"
            + "\n  compressor    " + compressor() + "\n  converter     " + (converter == null ? "-" : converter.status()) + " | liquid ammonia " + liquidAmmonia()
            + (level.getBlockEntity(SEPARATOR) instanceof AmmoniaSeparatorBlockEntity separator ? "\n  separator     feed " + contents(separator.feed()) + " | recycle " + contents(separator.recycle()) : "")
            + "\n  recycle heater " + recycleInK + " K in / " + recycleOutK + " K out"
            + "\n  evaporator    " + GunpowderPlant.tanks(EVAPORATOR) + "\n  oxidizer      " + (oxidizer == null ? "-" : oxidizer.status()) + " | dioxide " + (dioxide == null ? "-" : dioxide.status())
            + "\n  nitrate       " + GunpowderPlant.tanks(NITRATE) + " | items " + nitrate() + "\n  gunpowder     " + gunpowder();
    }

    static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        try {
            serverTicks++;
            if (serverTicks == 5 || serverTicks == 40) plant.correctDrives((pos, speed) -> speed < 0);
            if (serverTicks == 20) start();
            if (serverTicks == 100) dcsSetup();
            // Refresh the live readings once the plant is running.
            if (serverTicks == 1000) { var data = net.createkombinat.dcs.PlantNetworkSavedData.get(level.getServer());data.rescan(level, data.network(DCS_NETWORK)); graphicPanel(); }
            if (serverTicks > 100 && serverTicks % 100 == 0) dcsWatch();
            if (serverTicks < 20) return;
            int hydrogen = gas(HYDROGEN_HOLDER), ammonia = liquidAmmonia(), acid = fluid(NITRATE, "nitric_acid");
            PEAK.merge("hydrogenInHolderMb", hydrogen, Math::max);
            PEAK.merge("liquidAmmoniaMb", ammonia, Math::max);
            PEAK.merge("nitricAcidInNitrateTankMb", acid, Math::max);
            PEAK.merge("ammoniumNitrate", nitrate(), Math::max);
            requireWarmNitrogen();
            measureRecycle();
            if (hydrogen > 0) mark("hydrogenInHolder");
            if (ammonia > 0) mark("liquidAmmonia");
            if (acid > 0) mark("nitricAcid");
            if (nitrate() > 0) mark("ammoniumNitrate");
            if (!compressing && hydrogen >= 6_000 && gas(NITROGEN_HOLDER) >= 2_000 && coldest < Double.MAX_VALUE) {
                compressing = true;
                hydrogenValve.setSetting(HYDROGEN_VALVE);
                GunpowderPlant.drive(level, COMPRESSOR, 256);
                mark("compressorStart");
            }
            if (serverTicks % 400 == 0) {
                plant.logLines(LOG, "AMMONIA GUNPOWDER");
                LOG.info("AMMONIA GUNPOWDER tick {}{}", serverTicks, status());
            }
            PlaytestPlant.require(serverTicks < TIMEOUT, "The plant stalled: " + REPORT + status());
            int powder = gunpowder();
            if (serverTicks < 1200 || GunpowderPlant.count(CHEST, Items.GUNPOWDER) < 2 || !REPORT.containsKey("recycleWarmedAt")
                || !REPORT.containsKey("recycleFlowWarmedAt")) return;
            mark("gunpowder");
            plant.requireNoWear();
            plant.requireIsolated();
            level.getServer().tickRateManager().setTickRate(20);
            for (var pump : plant.PUMPS)
                PlaytestPlant.require(level.getBlockEntity(pump) instanceof PumpBlockEntity be && Math.abs(be.getSpeed()) == 256, "Pump not at 256 RPM: " + pump);
            PlaytestPlant.require(gas(NITROGEN_HOLDER) > 0, "The nitrogen holder is empty");
            REPORT.put("nitrogenInHolderMb", gas(NITROGEN_HOLDER));
            REPORT.put("ticks", serverTicks);
            REPORT.put("seconds", serverTicks / 20);
            REPORT.put("nitrogenFromExchangerK", Math.round(coldest * 100) / 100.0);
            REPORT.put("recycleInletMinK", recycleColdestK);
            REPORT.put("recycleOutletMaxK", recycleWarmestK);
            REPORT.put("recycleLastInletK", recycleInK);
            REPORT.put("recycleLastOutletK", recycleOutK);
            REPORT.put("dcsRecycleInletK", recyclePipeInK);
            REPORT.put("dcsRecycleOutletK", recyclePipeOutK);
            REPORT.put("hydrogenInHolderMb", hydrogen);
            REPORT.put("liquidAmmoniaMb", ammonia);
            REPORT.put("nitricAcidInNitrateTankMb", acid);
            REPORT.put("ammoniumNitrateItems", nitrate());
            REPORT.put("gunpowderItems", powder);
            REPORT.put("peaks", new LinkedHashMap<>(PEAK));
            REPORT.put("linesChecked", plant.LINES.size());
            if (level.getBlockEntity(PANEL) instanceof net.createkombinat.block.entity.InstrumentBoardBlockEntity board)
{
                REPORT.put("graphicPanelFlowingLines", board.edges.stream().filter(e -> e.flowing()).count() + "/" + board.edges.size());
                REPORT.put("graphicPanelOverlaps", overlaps(board));
            }
            check();
            done = true;
        } catch (RuntimeException error) {
            LOG.error("AMMONIA GUNPOWDER tick failed", error);
            failure = error.getMessage();
        }
    }

    /** Logs the interlock's source level and the valve, so a trip in the normal run shows up. */
    private static void dcsWatch() {
        var network = net.createkombinat.dcs.PlantNetworkSavedData.get(level.getServer()).network(DCS_NETWORK);
        if (network.rules.stream().anyMatch(net.createkombinat.dcs.Interlocks.Rule::tripped)) { LOG.error("AMMONIA GUNPOWDER interlock tripped at tick {}", serverTicks); mark("interlockTripped"); }
        var valve = level.getBlockEntity(at(47, 0, 0)) instanceof net.createkombinat.block.entity.SmartControlPipeBlockEntity v ? v : null;
        var inlet = network.nodes.get(net.minecraft.core.GlobalPos.of(level.dimension(), DCS_NODES.get("RECYCLE-IN")));
        var outlet = network.nodes.get(net.minecraft.core.GlobalPos.of(level.dimension(), DCS_NODES.get("RECYCLE-OUT")));
        PlaytestPlant.require(inlet != null && inlet.device != null && inlet.device.pos().equals(RECYCLE_HEATER.east()), "The recycle inlet transmitter lost its pipe");
        PlaytestPlant.require(outlet != null && outlet.device != null && outlet.device.pos().equals(RECYCLE_HEATER.west(RECYCLE_LENGTH)), "The recycle outlet transmitter lost its pipe");
        if (serverTicks % 400 == 0) LOG.info("AMMONIA GUNPOWDER DCS valve {} tank {} recycle {}: {} K / {}: {} K", valve == null ? "-" : valve.setting(), fluid(EVAPORATOR, ""), inlet.tag, recyclePipeInK, outlet.tag, recyclePipeOutK);
    }

    private static void mark(String key) {
        if (!REPORT.containsKey(key + "At")) {
            REPORT.put(key + "At", serverTicks);
            LOG.info("AMMONIA GUNPOWDER {} at tick {}", key, serverTicks);
        }
    }
}
