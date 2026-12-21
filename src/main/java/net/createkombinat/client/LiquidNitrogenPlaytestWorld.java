package net.createkombinat.client;

import java.util.Arrays;
import java.util.List;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CentrifugalTurbomachineBlock;
import net.createkombinat.block.DirectContactCoolerBlock;
import net.createkombinat.block.MolecularSieveAdsorberBlock;
import net.createkombinat.block.PlateFinHeatExchangerBlock;
import net.createkombinat.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.createkombinat.block.entity.MolecularSieveAdsorberBlockEntity;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.control.ControlLinking;
import net.createkombinat.registry.CEAirSeparation;
import net.createkombinat.registry.CEHeating;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEPressure;
import net.createkombinat.registry.CEProcessBlocks;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.AirImpurities;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.TwoPhase;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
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
 * Opt-in creative flat world with a real air separation plant that makes liquid nitrogen from atmospheric air with no creative cold fluid:
 * nozzle, three compressor trains (256 RPM), direct contact cooler, molecular sieve, plate-fin main heat exchanger, eleven expansion turbines braked by compressors on one shaft network
 * and fractionating column; the LN2 draw and the N2 vent are level-controlled by smart control pipes. The plant cools itself down: the column passes warm air through to the
 * nitrogen return until the feed is cold, then separates.
 * {@code -Dkombinat.liquidNitrogenPlaytest} builds it, runs it while the rates are measured and saves the world;
 * add {@code -Dkombinat.liquidNitrogenPlaytestClose} to quit after that. {@code kombinat.liquidNitrogenShots} takes "x,y,z,yaw,pitch" views separated by ";",
 * saved to screenshots/liquid-nitrogen-N.png with the HUD hidden once the world is saved.
 */
public final class LiquidNitrogenPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(LiquidNitrogenPlaytestWorld.class);
    private static final String TAG = "LIQUID NITROGEN";
    private static final String WORLD = "kombinat-liquid-nitrogen-" + System.currentTimeMillis();
    private static final int Y = -60, LOG_TICKS = 200, COOLDOWN_LIMIT = 9000, CHECK_TICKS = 2400, WINDOW_TICKS = Integer.getInteger("kombinat.liquidNitrogenSeconds", 300) * 20;
    private static final String[] SHOTS = System.getProperty("kombinat.liquidNitrogenShots", "").isEmpty() ? new String[0] : System.getProperty("kombinat.liquidNitrogenShots").split(";");
    /** Where the plant stands: the player's world at the origin, a far corner of the test world for the probe. */
    public static BlockPos ORIGIN = BlockPos.ZERO;
    /** Three compressor trains at 220 RPM (11 mB/t each, still pressure ratio 16), eleven expanders and eleven brake compressors on one shaft at 60 RPM (3 mB/t each, near their best efficiency): the expanders take all the feed, so no cooled air piles up ahead of them. Then the vent and product levels in percent. */
    private static final int TRAINS = 3, TRAIN_RPM = 220, EXPANDERS = 11, BRAKES = 11, SHAFT_RPM = 60, LEVEL_PERCENT = 20, REGEN_PERCENT = 25;
    /** {@code kombinat.gunpowderPlaytest}: the air plant feeds a Haber-Bosch, Ostwald and gunpowder plant ({@link GunpowderPlant}), and the run lasts until gunpowder is made. */
    private static final boolean GUNPOWDER = Boolean.getBoolean("kombinat.gunpowderPlaytest");
    private static final int GUNPOWDER_LIMIT = Integer.getInteger("kombinat.gunpowderTicks", 72_000);
    private static String airVerdict, airSummary;
    private static PlaytestPlant plant;
    private static ServerLevel world;
    private static volatile String failure, verdict;
    private static volatile boolean done;
    private static int phase, ticks, shot, shotTicks;
    private static long serverTicks, leftCooldown = -1;
    private static BlockPos nitrogenTank = BlockPos.ZERO, coolerTop, sieve, columnPos, exchanger, draw, vent, oxygenTank, oxygenDraw;
    private static BlockPos[] trains, expanders, brakes;
    private static FluidStack lastCooler = FluidStack.EMPTY, lastDry = FluidStack.EMPTY;
    private static int startNitrogen, lastNitrogen, startOxygen;
    private static boolean steady = true;

    private LiquidNitrogenPlaytestWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Kombinat liquid nitrogen plant", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 2;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        build(server.overworld(), server.getPlayerList().getPlayers().getFirst());
                        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, LiquidNitrogenPlaytestWorld::serverTick);
                    } catch (RuntimeException error) {
                        LOG.error(TAG + " PLAYTEST build failed", error);
                        failure = error.toString();
                    }
                });
            } else if (phase == 2) {
                if (failure != null) throw new IllegalStateException(failure);
                if (!done) return;
                phase = 3;
                ticks = 0;
                var server = mc.getSingleplayerServer();
                server.execute(() -> server.saveEverything(false, true, true));
            } else if (phase == 3 && ++ticks > 40) {
                phase = 4;
                if (verdict.startsWith("VERIFIED")) LOG.info("{} PLAYTEST {}", TAG, verdict);
                else LOG.error("{} PLAYTEST {}", TAG, verdict);
                ticks = 0;
            } else if (phase == 4 && shot < SHOTS.length) {
                if (++shotTicks == 1) {
                    double[] v = Arrays.stream(SHOTS[shot].split(",")).mapToDouble(Double::parseDouble).toArray();
                    mc.options.hideGui = true;
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        var player = server.getPlayerList().getPlayers().getFirst();
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                        player.teleportTo(server.overworld(), v[0], v[1], v[2], (float) v[3], (float) v[4]);
                    });
                } else if (shotTicks > 100) {
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, "liquid-nitrogen-" + shot + ".png", mc.getMainRenderTarget(), message -> { });
                    shot++;
                    shotTicks = 0;
                }
            } else if (phase == 4) {
                phase = 5;
                if (Boolean.getBoolean("kombinat.liquidNitrogenPlaytestClose")) mc.stop();
            }
        } catch (RuntimeException error) {
            phase = -1;
            LOG.error(TAG + " PLAYTEST FAILED: {}", error.getMessage(), error);
            if (Boolean.getBoolean("kombinat.liquidNitrogenPlaytestClose")) mc.stop();
        }
    }

    private static net.minecraft.world.level.block.state.BlockState stainlessPump() { return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(CreateKombinat.location("stainless_steel_pump")).defaultBlockState(); }

    private static BlockPos at(int x, int dy, int z) { return ORIGIN.offset(x, Y + dy, z); }

    /** A tee: an existing line cell opens one more way (Create joins nothing by itself). */
    private static void tee(BlockPos cell, Direction side) {
        var state = world.getBlockState(cell);
        plant.put(cell, state.getBlock() instanceof EncasedPipeBlock ? state.setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side), true)
            : state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true));
    }

    /** A stainless manifold running east along x0..x1 at height dy and depth z: every 4th cell from {@code tapX} also opens toward {@code tap}, and a pump stands between two taps about every 10 cells. */
    private static void manifold(int x0, int x1, int dy, int z, Direction tap, int tapX, boolean openEnd) {
        int sincePump = 0;
        for (int x = x0; x <= x1; x++) {
            boolean isTap = x >= tapX && (x - tapX) % 4 == 0, end = x == x1 && !openEnd;
            BlockPos cell = at(x, dy, z);
            if (++sincePump >= 10 && !isTap && !end && (x - tapX) % 4 == 2) {
                plant.put(cell, stainlessPump().setValue(BlockStateProperties.FACING, Direction.EAST));
                plant.PUMPS.add(cell);
                sincePump = 0;
            } else {
                var state = CETransport.STAINLESS_PIPE.get().defaultBlockState();
                for (Direction side : Direction.values())
                    state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), side == Direction.WEST || side == Direction.EAST && !end || isTap && side == tap);
                plant.put(cell, state);
            }
            plant.LINES.add(cell);
        }
    }

    /** A compressor or expansion turbine facing north on a stone pillar; its shaft is laid by the caller. */
    private static void turbo(BlockPos centre, boolean expands) {
        CentrifugalTurbomachineBlock.place(world, centre, Direction.NORTH, expands);
    }

    private static void creative(BlockPos pos, FluidStack stack) {
        plant.put(pos, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        if (!stack.isEmpty()) plant.supply(pos, stack);
    }

    /** A stainless pump on the west face of a column outlet cell (liquid only), a smart control pipe that holds the level of the cryogenic tank (two high) behind it; returns the lower tank block. */
    private static BlockPos liquidTo(BlockPos cell, BlockPos sign, String name) {
        plant.put(cell, stainlessPump().setValue(BlockStateProperties.FACING, Direction.WEST));
        plant.PUMPS.add(cell);
        draw = cell.west();
        plant.put(draw, CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        BlockPos tank = draw.west();
        plant.put(tank, CETransport.CRYOGENIC_TANK.get().defaultBlockState().setValue(net.createkombinat.block.CryogenicTankBlock.RUN_AXIS, Direction.Axis.Y));
        plant.put(tank.above(), CETransport.CRYOGENIC_TANK.get().defaultBlockState().setValue(net.createkombinat.block.CryogenicTankBlock.RUN_AXIS, Direction.Axis.Y));
        var valve = (SmartControlPipeBlockEntity) world.getBlockEntity(draw);
        if (!ControlLinking.linkLocal(valve, tank)) throw new IllegalStateException("The LN2 draw valve cannot pair with the cryogenic tank");
        valve.setSetting(LEVEL_PERCENT);
        plant.sign(sign, name);
        return tank;
    }

    /** A pump on the north face of a column outlet cell into a voiding creative tank: the cold gas that is not wanted. */
    private static void gasToVoid(BlockPos cell) {
        plant.put(cell, stainlessPump().setValue(BlockStateProperties.FACING, Direction.NORTH));
        plant.PUMPS.add(cell);
        plant.route(Direction.NORTH, cell.north(), List.of(), Direction.NORTH);
        creative(cell.north(2), FluidStack.EMPTY);
    }

    /** Builds the whole plant; {@code player} may be null (tests). */
    public static void build(ServerLevel level, ServerPlayer player) {
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        plant = new PlaytestPlant(level, ORIGIN.getY() + Y);
        world = level;
        serverTicks = 0;
        leftCooldown = -1;
        var S = Direction.SOUTH;
        var N = Direction.NORTH;
        var E = Direction.EAST;
        var W = Direction.WEST;
        int last = 8 + 4 * (TRAINS - 1), xc = last + 8, xs = xc + 8, xp = xs + 12, xcol = xp + 4 * Math.max(EXPANDERS, 4) - 4;

        // 1. One nozzle, a suction header and TRAINS parallel compressors (256 RPM, x16: 1.6 MPa, 12.8 mB/t each); their discharges join in one header.
        plant.put(at(2, 2, -3), AllBlocks.NOZZLE.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
        plant.route(Direction.DOWN, at(2, 1, -3), List.of(at(last, 1, -3)), S);
        trains = new BlockPos[TRAINS];
        for (int i = 0; i < TRAINS; i++) {
            int x = 8 + 4 * i;
            trains[i] = at(x, 1, -1);
            plant.compressor(trains[i], TRAIN_RPM);
            if (i < TRAINS - 1) tee(at(x, 1, -3), S);
            plant.route(S, at(x, 1, -2), List.of(), S);
        }
        plant.route(Direction.UP, PlaytestPlant.discharge(trains[0]), List.of(at(9, 6, -1), at(xc - 4, 6, -1), at(xc - 4, 6, -4), at(xc - 4, 1, -4), at(xc, 1, -4), at(xc, 1, -1)), S, 2);
        for (int i = 1; i < TRAINS; i++) {
            int x = 9 + 4 * i;
            plant.route(Direction.UP, PlaytestPlant.discharge(trains[i]), List.of(at(x, 5, -1)), Direction.UP);
            tee(at(x, 6, -1), Direction.DOWN);
        }

        // 2. Direct contact cooler (six high): cooling water from a creative tank at ambient, the warm water into one that voids it.
        BlockPos cooler = at(xc, 0, 0);
        var sections = new DirectContactCoolerBlock.Section[] {DirectContactCoolerBlock.Section.BOTTOM, DirectContactCoolerBlock.Section.INLET, DirectContactCoolerBlock.Section.MIDDLE,
            DirectContactCoolerBlock.Section.MIDDLE, DirectContactCoolerBlock.Section.MIDDLE, DirectContactCoolerBlock.Section.TOP};
        for (int i = 0; i < sections.length; i++) plant.put(cooler.above(i), CEProcessBlocks.DIRECT_CONTACT_COOLER.get().defaultBlockState()
            .setValue(DirectContactCoolerBlock.FACING, N).setValue(DirectContactCoolerBlock.SECTION, sections[i]));
        plant.route(N, at(xc, 0, -1), List.of(at(xc, 0, -4)), N);
        creative(at(xc, 0, -5), FluidStack.EMPTY);
        plant.route(S, at(xc, 5, -4), List.of(at(xc, 5, -1)), S);
        creative(at(xc, 5, -5), FluidState.with(new FluidStack(Fluids.WATER, 1000), 293.15, 101325));
        coolerTop = cooler.above(5);

        // 3. Molecular sieve adsorber over a blaze burner (regeneration heat): wet air in at the top front, dry air out at the bottom front, the vent beside the top.
        sieve = at(xs, 3, 0);
        MolecularSieveAdsorberBlock.place(level, sieve, N);
        plant.burner(at(xs, 1, 0), BlazeBurnerBlock.HeatLevel.KINDLED);
        plant.put(at(xs, 0, 0), Blocks.SMOOTH_STONE.defaultBlockState());
        plant.route(Direction.UP, at(xc, 6, 0), List.of(at(xc, 8, 0), at(xs, 8, 0), at(xs, 8, -1), at(xs, 4, -1)), S);
        plant.route(Direction.UP, at(xs, 5, 0), List.of(at(xs + 4, 5, 0)), E);
        creative(at(xs + 5, 5, 0), FluidStack.EMPTY);

        // 4. The main heat exchanger (plate-fin, four high, feed on its south face) stands high on a pillar beside the column's nitrogen outlet so that the returns are short: the
        // dry air enters at the warm top and leaves at the cold bottom; the cold nitrogen returns on its west face and the cold oxygen on its east face, bottom to top.
        int yp = 10;
        exchanger = at(xp, yp + 3, -8);
        for (int y = 0; y < yp; y++) plant.put(at(xp, y, -8), Blocks.SMOOTH_STONE.defaultBlockState());
        for (int i = 0; i < 4; i++) plant.put(at(xp, yp + i, -8), CEAirSeparation.PLATE_FIN_HEAT_EXCHANGER.get().defaultBlockState().setValue(PlateFinHeatExchangerBlock.FACING, S)
            .setValue(PlateFinHeatExchangerBlock.SECTION, i == 0 ? PlateFinHeatExchangerBlock.Section.BOTTOM : i == 3 ? PlateFinHeatExchangerBlock.Section.TOP : PlateFinHeatExchangerBlock.Section.MIDDLE));
        plant.route(N, at(xs, 2, -1), List.of(at(xs, 2, -6), at(xs, yp + 3, -6), at(xp, yp + 3, -6), at(xp, yp + 3, -7)), N);

        // 5. The column and its products. Nitrogen (top) and oxygen (bottom) leave through the north face and return through the exchanger; argon is vented.
        var column = plant.column(at(xcol, 0, 0), "air");
        columnPos = column.getBlockPos();
        column.setColumnKelvin(293.15); // the test builder hands over a cold column: this one starts as warm as the air
        plant.put(at(xcol, 14, -1), stainlessPump().setValue(BlockStateProperties.FACING, N));
        plant.PUMPS.add(at(xcol, 14, -1));
        plant.route(N, at(xcol, 14, -2), List.of(at(xcol, 14, -4), at(xp - 3, 14, -4), at(xp - 3, yp, -4), at(xp - 3, yp, -8), at(xp - 1, yp, -8)), E);
        plant.put(at(xcol, 0, -1), stainlessPump().setValue(BlockStateProperties.FACING, N));
        plant.PUMPS.add(at(xcol, 0, -1));
        plant.route(N, at(xcol, 0, -2), List.of(at(xcol, 0, -5), at(xp + 3, 0, -5), at(xp + 3, yp, -5), at(xp + 3, yp, -8), at(xp + 1, yp, -8)), W);
        gasToVoid(at(xcol, 10, -1));
        oxygenTank = liquidTo(at(xcol - 1, 0, 0), at(xcol - 4, 1, 0), "液体酸素");
        oxygenDraw = draw;
        nitrogenTank = liquidTo(at(xcol - 1, 14, 0), at(xcol - 4, 0, 0), "液体窒素");
        for (int y = 2; y < 14; y++) plant.put(at(xcol - 3, y, 0), Blocks.SMOOTH_STONE.defaultBlockState());

        // 6. The warm returns: the nitrogen feeds the sieve's regeneration (and the rest vents), the oxygen vents.
        plant.route(W, at(xp - 1, yp + 3, -8), List.of(at(xp - 5, yp + 3, -8), at(xp - 5, 9, -8), at(xp - 5, 9, 3), at(xs, 9, 3), at(xs, 3, 3), at(xs, 3, 1)), N);
        tee(at(xp - 3, yp + 3, -8), N);
        vent = at(xp - 3, yp + 3, -9);
        plant.put(vent, CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        plant.route(N, at(xp - 3, yp + 3, -10), List.of(at(xp - 3, yp + 3, -12)), N);
        creative(at(xp - 3, yp + 3, -13), FluidStack.EMPTY);
        var ventValve = (SmartControlPipeBlockEntity) world.getBlockEntity(vent);
        if (!ControlLinking.linkLocal(ventValve, sieve)) throw new IllegalStateException("The regeneration vent valve cannot pair with the sieve");
        ventValve.setSetting(REGEN_PERCENT);
        plant.route(E, at(xp + 1, yp + 3, -8), List.of(at(xp + 4, yp + 3, -8)), E);
        creative(at(xp + 5, yp + 3, -8), FluidStack.EMPTY);

        // 7. Expansion: the cold air (0.8 MPa) goes through EXPANDERS turbines (64 RPM, near their best efficiency) to the column's atmospheric pressure. Their shaft is one network with
        // BRAKES compressors that take the shaft work (air from nozzles into voids): that work is what really cools the gas, so the plant makes its own cold.
        int xe = xcol + 2 - 4 * (EXPANDERS - 1), zr = 14, ze = zr - 2;
        plant.route(S, at(xp, yp, -7), List.of(at(xp, yp, 9), at(xp, 6, 9), at(xp, 6, zr - 1)), E, 5);
        manifold(xp + 1, xe + 4 * (EXPANDERS - 1) + 1, 6, zr - 1, Direction.DOWN, xe + 1, false);
        expanders = new BlockPos[EXPANDERS];
        brakes = new BlockPos[BRAKES];
        int xl = xe + 4 * (EXPANDERS + BRAKES) - 4;
        for (int i = 0; i < EXPANDERS + BRAKES; i++) {
            int x = xe + 4 * i;
            BlockPos c = at(x, 1, zr - 1);
            turbo(c, i < EXPANDERS);
            plant.put(at(x, 1, zr), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            plant.put(at(x, 1, zr + 1), AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
            if (i < EXPANDERS + BRAKES - 1) for (int k = 1; k <= 3; k++) plant.put(at(x + k, 1, zr + 1), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            if (i < EXPANDERS) {
                expanders[i] = c;
                plant.route(Direction.DOWN, at(x + 1, 5, zr - 1), List.of(at(x + 1, 3, zr - 1)), Direction.DOWN);
                if (i == EXPANDERS - 1) plant.route(N, at(x, 1, ze), List.of(at(x, 1, 0), at(x, 2, 0), plant.inlet(column, "air")), W, 2);
                else if (i == 0) plant.route(N, at(x, 1, ze), List.of(at(x, 1, 6)), E);
                else plant.route(N, at(x, 1, ze), List.of(at(x, 1, 7)), N);
            } else {
                brakes[i - EXPANDERS] = c;
                plant.put(at(x, 2, zr - 7), AllBlocks.NOZZLE.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
                plant.route(Direction.DOWN, at(x, 1, zr - 7), List.of(at(x, 1, ze)), S);
                plant.route(Direction.UP, at(x + 1, 3, zr - 1), List.of(at(x + 1, 5, zr - 1)), Direction.UP);
                creative(at(x + 1, 6, zr - 1), FluidStack.EMPTY);
            }
        }
        if (EXPANDERS > 1) { manifold(xe + 1, xe + 4 * (EXPANDERS - 1) - 1, 1, 6, S, xe + 4, true); tee(at(xe + 4 * (EXPANDERS - 1), 1, 6), Direction.WEST); }
        plant.motor(at(xl + 1, 1, zr + 1), W, SHAFT_RPM);

        if (GUNPOWDER) GunpowderPlant.build(plant, level, nitrogenTank);
        plant.driveAll();
        if (player != null) {
            player.teleportTo(level, xp + 20, Y, 30, 180, 0);
            player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
            player.setItemSlot(EquipmentSlot.MAINHAND, AllItems.WRENCH.asStack());
        }
    }

    private static String state(FluidStack f) {
        if (f.isEmpty()) return "-";
        String s = String.format("%d %s %.0fK %.2fMPa", f.getAmount(), net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f.getFluid()).getPath().replace("_gas", ""), FluidState.kelvin(f), FluidState.pascal(f) / 1e6);
        if (!FluidState.gas(f)) s += " LIQUID";
        if (TwoPhase.is(f)) s += String.format(" liquid %.0f%%", 100 * (1 - TwoPhase.share(f)));
        if (f.is(CEFluids.AIR_GAS.get())) s += " H2O " + AirImpurities.of(f).waterPpm() + "ppm CO2 " + AirImpurities.of(f).co2Ppm();
        return s;
    }

    private static FluidStack port(BlockPos pos, Direction side) {
        var handler = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        return handler == null || handler.getTanks() == 0 ? FluidStack.EMPTY : handler.getFluidInTank(0);
    }

    /** One line per stage of the chain. */
    public static String stages() {
        var ads = (MolecularSieveAdsorberBlockEntity) world.getBlockEntity(sieve);
        var col = (FractionatingColumnBlockEntity) world.getBlockEntity(columnPos);
        var sb = new StringBuilder();
        int flow = 0;
        for (BlockPos t : trains) flow += ((CentrifugalTurbomachineBlockEntity) world.getBlockEntity(t)).flow();
        var first = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(trains[0]);
        sb.append("\n  compressors  ").append(first.status()).append(" ratio ").append(String.format("%.2f", first.ratio())).append(" flow ").append(flow).append(" mB/t of ").append(trains.length).append(" | ").append(state(first.outlet().getFluid()));
        sb.append("\n  cooler out   ").append(state(lastCooler));
        sb.append("\n  adsorber     ").append(ads.status()).append(" bed ").append(ads.activeBed() == 0 ? "A" : "B").append(" load ").append(Math.round(ads.load(0))).append("/").append(Math.round(ads.load(1)))
            .append(" ").append(ads.bed(0)).append("/").append(ads.bed(1)).append(" regen tank ").append(state(ads.regenTank().getFluid())).append(" flow ").append(ads.regenFlow()).append(" | dry ").append(state(lastDry));
        var bottom = exchanger.below(3);
        var tip = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        ((net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity) world.getBlockEntity(exchanger)).addToGoggleTooltip(tip, false);
        sb.append("\n  exchanger    feed in ").append(state(port(exchanger, Direction.SOUTH))).append(" | feed out ").append(state(port(bottom, Direction.SOUTH)));
        sb.append("\n               N2 in ").append(state(port(bottom, Direction.WEST))).append(" | N2 out ").append(state(port(exchanger, Direction.WEST)));
        sb.append("\n               O2 in ").append(state(port(bottom, Direction.EAST))).append(" | O2 out ").append(state(port(exchanger, Direction.EAST)));
        sb.append("\n               ").append(tip.size() > 1 ? tip.get(1).getString() : "").append(" | ").append(tip.size() > 5 ? tip.get(5).getString() : "").append(" | ").append(tip.size() > 6 ? tip.get(6).getString() : "");
        int expanded = 0; double eta = 0, work = 0;
        for (BlockPos e : expanders) { var m = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(e); expanded += m.flow(); eta += m.efficiency() / expanders.length; work += m.work(); }
        sb.append("\n  expanders    ").append(expanded).append(" mB/t of ").append(expanders.length).append(", eta ").append(String.format("%.2f", eta)).append(", ").append(Math.round(work / 1000)).append(" kW | out ").append(state(port(expanders[0].north(2), Direction.SOUTH)));
        int braked = 0;
        for (BlockPos b : brakes) braked += ((CentrifugalTurbomachineBlockEntity) world.getBlockEntity(b)).flow();
        sb.append("\n  brakes       ").append(braked).append(" mB/t of ").append(brakes.length).append(", ").append(((CentrifugalTurbomachineBlockEntity) world.getBlockEntity(brakes[0])).rpm()).append(" RPM");
        var valve = (net.createkombinat.block.entity.SmartControlPipeBlockEntity) world.getBlockEntity(draw);
        sb.append("\n  column       ").append(col.status()).append(" ").append(String.format("%.0f", col.columnKelvin())).append("K air ").append(col.stock(DistillationProfile.AIR)).append(" O2 ").append(col.stock(DistillationProfile.OXYGEN))
            .append(" N2 ").append(col.stock(DistillationProfile.NITROGEN)).append(" Ar ").append(col.stock(DistillationProfile.ARGON));
        sb.append("\n  LN2 draw     level ").append(String.format("%.2f", valve.pv())).append("% opening ").append(String.format("%.2f", valve.opening())).append(" flow ").append(valve.flow()).append(" ").append(valve.status());
        var ventValve = (SmartControlPipeBlockEntity) world.getBlockEntity(vent);
        sb.append("\n  N2 vent      regen level ").append(String.format("%.2f", ventValve.pv())).append("% opening ").append(String.format("%.2f", ventValve.opening())).append(" flow ").append(ventValve.flow()).append(" ").append(ventValve.status());
        var loxValve = (SmartControlPipeBlockEntity) world.getBlockEntity(oxygenDraw);
        sb.append("\n  LOX draw     level ").append(String.format("%.2f", loxValve.pv())).append("% opening ").append(String.format("%.2f", loxValve.opening())).append(" flow ").append(loxValve.flow()).append(" ").append(loxValve.status());
        sb.append("\n  tank         LN2 ").append(plant.amount(nitrogenTank, null, null)).append(" mB, LOX ").append(plant.amount(oxygenTank, null, null)).append(" mB");
        return sb.toString();
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        try { step(); } catch (RuntimeException error) {
            LOG.error(TAG + " tick failed", error);
            failure = error.getMessage();
        }
    }

    /** One server tick of the plant: the chain is logged every LOG_TICKS and the liquid nitrogen is measured once the column has left its cooldown. */
    public static void step() {
        serverTicks++;
        if (GUNPOWDER) {
            GunpowderPlant.step(serverTicks, LOG, TAG);
            if (airVerdict != null) {
                int powder = GunpowderPlant.gunpowder();
                if (powder == 0 && serverTicks < GUNPOWDER_LIMIT) return;
                // The gunpowder plant draws the nitrogen tank, so the air plant's own steady-rise check no longer applies; its figures stay in the line.
                verdict = (powder > 0 ? "VERIFIED: " + powder + " gunpowder from air at t=" + serverTicks + " (" + serverTicks / 20 + " s); "
                    : "FAILED: " + powder + " gunpowder by t=" + serverTicks + "; ") + airSummary + GunpowderPlant.status();
                done = true;
                return;
            }
        }
        var coolerPort = world.getCapability(Capabilities.FluidHandler.BLOCK, coolerTop, Direction.UP);
        if (coolerPort != null && !coolerPort.getFluidInTank(0).isEmpty()) lastCooler = coolerPort.getFluidInTank(0).copy();
        if (world.getBlockEntity(sieve) instanceof MolecularSieveAdsorberBlockEntity ads && !ads.dryTank().isEmpty()) lastDry = ads.dryTank().getFluid().copy();
        if (serverTicks == 5 || serverTicks == 40) plant.correctDrives((pos, speed) -> speed < 0);
        var col = (FractionatingColumnBlockEntity) world.getBlockEntity(columnPos);
        if (leftCooldown < 0 && col.status().equals("running")) {
            leftCooldown = serverTicks;
            LOG.info("{} column left its cooldown at t={} ({} s){}", TAG, serverTicks, serverTicks / 20, stages());
        }
        if (serverTicks % LOG_TICKS == 0) LOG.info("{} t={}{}", TAG, serverTicks, stages());
        if (leftCooldown < 0) {
            if (serverTicks < COOLDOWN_LIMIT) return;
            verdict = "FAILED: the column never left its cooldown within " + serverTicks + " ticks" + stages();
            plant.requireNoWear();
            done = true;
            return;
        }
        long measured = serverTicks - leftCooldown;
        int stored = plant.amount(nitrogenTank, null, null);
        if (measured == 0) { startNitrogen = lastNitrogen = stored; startOxygen = plant.amount(oxygenTank, null, null); }
        if (measured > 0 && measured % CHECK_TICKS == 0) {
            steady &= stored > lastNitrogen;
            lastNitrogen = stored;
        }
        if (measured < WINDOW_TICKS) return;
        double seconds = WINDOW_TICKS / 20.0, made = stored - startNitrogen;
        int oxygen = plant.amount(oxygenTank, null, null);
        String summary = String.format("liquid nitrogen %.3f mB/s (%d mB in the tank), liquid oxygen %.3f mB/s (%d mB in the tank) over %.0f s after the column left its cooldown at t=%d (%d s)%s",
            made / seconds, stored, (oxygen - startOxygen) / seconds, oxygen, seconds, leftCooldown, leftCooldown / 20, stages());
        airSummary = summary;
        verdict = made > 0 && steady ? "VERIFIED: " + summary : "FAILED: no continuous liquid nitrogen from air: " + summary;
        plant.requireNoWear();
        if (GUNPOWDER) { airVerdict = verdict; verdict = null; return; }
        done = true;
    }

    public static boolean done() { return done; }
    public static String failure() { return failure; }
    public static String verdict() { return verdict; }
}
