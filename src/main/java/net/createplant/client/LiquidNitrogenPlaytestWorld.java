package net.createplant.client;

import java.util.Arrays;
import java.util.List;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createplant.block.CentrifugalTurbomachineBlock;
import net.createplant.block.DirectContactCoolerBlock;
import net.createplant.block.ExchangerStructure;
import net.createplant.block.MolecularSieveAdsorberBlock;
import net.createplant.block.entity.MolecularSieveAdsorberBlockEntity;
import net.createplant.block.entity.ReactorMachineBlockEntity;
import net.createplant.gametest.ThermalControlGameTests;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CEProcessBlocks;
import net.createplant.thermal.AirImpurities;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.TwoPhase;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import com.jesz.createdieselgenerators.CDGBlocks;
import com.jesz.createdieselgenerators.content.tools.FueledToolItem;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.createplant.CreatePlant;
import net.createplant.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createplant.block.entity.FractionatingColumnBlockEntity;
import net.createplant.chemistry.DistillationProfile;
import net.createplant.registry.CETransport;
import net.createplant.thermal.FluidForm;
import net.createplant.thermal.FluidThermal;
import net.createplant.thermal.PhaseChange;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with a liquid nitrogen plant: two nozzles draw air, two centrifugal turbomachines (128 RPM) compress it into one line,
 * a fractionating column (air mode) separates it and liquefies its nitrogen in its own cold box, and the liquid nitrogen is taken from the nitrogen outlet
 * through a smart pipe filtered to liquid nitrogen and a pump into a cryogenic tank; liquid oxygen and crude argon go to their own tanks.
 * {@code -Dcreateplant.liquidNitrogenPlaytest} builds it, runs it for a few minutes while the rates are measured and saves the world;
 * add {@code -Dcreateplant.liquidNitrogenPlaytestClose} to quit after that. {@code createplant.liquidNitrogenShots} takes "x,y,z,yaw,pitch" views separated by ";",
 * saved to screenshots/liquid-nitrogen-N.png with the HUD hidden once the world is saved.
 */
public final class LiquidNitrogenPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(LiquidNitrogenPlaytestWorld.class);
    private static final String TAG = "LIQUID NITROGEN";
    private static final String WORLD = "createplant-liquid-nitrogen-" + System.currentTimeMillis();
    private static final int Y = -60, RPM = 128, LOG_TICKS = Integer.getInteger("createplant.liquidNitrogenLog", 200);
    private static final int WARMUP_TICKS = Integer.getInteger("createplant.liquidNitrogenWarmup", 3600), WINDOW_TICKS = Integer.getInteger("createplant.liquidNitrogenSeconds", 180) * 20;
    private static final String[] SHOTS = System.getProperty("createplant.liquidNitrogenShots", "").isEmpty() ? new String[0] : System.getProperty("createplant.liquidNitrogenShots").split(";");
    /** Where the plant stands: the player's world at the origin, a far corner of the test world for the probe. */
    public static BlockPos ORIGIN = BlockPos.ZERO;
    private static final int BOOSTER_RPM = Integer.getInteger("createplant.liquidNitrogenBooster", 50), COLD_KELVIN = Integer.getInteger("createplant.liquidNitrogenColdKelvin", 125), SECOND_RPM = Integer.getInteger("createplant.liquidNitrogenSecond", 128), COLD_PUMP_RPM = Integer.getInteger("createplant.liquidNitrogenColdPump", 2), BOOT_TICKS = Integer.getInteger("createplant.liquidNitrogenBoot", 2400);
    private static final boolean DEBUG = Boolean.getBoolean("createplant.liquidNitrogenDebug");
    private static PlaytestPlant plant;
    private static ServerLevel world;
    private static volatile String failure, verdict;
    private static volatile boolean done;
    private static int phase, ticks, shot, shotTicks;
    private static long serverTicks;
    private static BlockPos nitrogenTank = BlockPos.ZERO, oxygenTank, stage1, stage2, boost, expander, coolerTop, sieve, columnPos, bootTank;
    private static ReactorMachineBlockEntity[] exchangers;
    private static FluidStack lastCooler = FluidStack.EMPTY, lastDry = FluidStack.EMPTY, lastExp = FluidStack.EMPTY;
    private static double startNitrogen, startOxygen;

    private LiquidNitrogenPlaytestWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Create-Plant liquid nitrogen plant", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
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
                if (Boolean.getBoolean("createplant.liquidNitrogenPlaytestClose")) mc.stop();
            }
        } catch (RuntimeException error) {
            phase = -1;
            LOG.error(TAG + " PLAYTEST FAILED: {}", error.getMessage(), error);
            if (Boolean.getBoolean("createplant.liquidNitrogenPlaytestClose")) mc.stop();
        }
    }

    private static net.minecraft.world.level.block.state.BlockState stainlessPump() { return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(CreatePlant.location("stainless_steel_pump")).defaultBlockState(); }

    private static BlockPos at(int x, int dy, int z) { return ORIGIN.offset(x, Y + dy, z); }

    /** A tee: an existing line cell opens one more way (Create joins nothing by itself). */
    private static void tee(BlockPos cell, Direction side) {
        var state = world.getBlockState(cell);
        plant.put(cell, state.getBlock() instanceof EncasedPipeBlock ? state.setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side), true)
            : state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true));
    }

    private static void pillar(BlockPos centre) {
        for (int y = ORIGIN.getY() + Y; y < centre.getY() - 1; y++) if (world.getBlockState(new BlockPos(centre.getX(), y, centre.getZ())).isAir())
            plant.put(new BlockPos(centre.getX(), y, centre.getZ()), Blocks.SMOOTH_STONE.defaultBlockState());
    }

    private static void creative(BlockPos pos, FluidStack stack) {
        plant.put(pos, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        if (!stack.isEmpty()) plant.supply(pos, stack);
    }

    /** A pump on the west face of a column outlet cell (liquid only) and a cryogenic tank (two high) after it; returns the lower tank block. */
    private static BlockPos liquidTo(BlockPos cell, BlockPos sign, String name) {
        plant.put(cell, stainlessPump().setValue(BlockStateProperties.FACING, Direction.WEST));
        plant.PUMPS.add(cell);
        BlockPos tank = cell.west();
        plant.put(tank, CETransport.CRYOGENIC_TANK.get().defaultBlockState());
        plant.put(tank.above(), CETransport.CRYOGENIC_TANK.get().defaultBlockState());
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
        var S = Direction.SOUTH;
        var N = Direction.NORTH;

        // 1. Air intake and the two main-air compressor stages (128 RPM, x8 each: 0.8 MPa, then 6.5 MPa).
        BlockPos nozzle = at(4, 2, 0), c1 = at(8, 3, 0), c2 = at(16, 3, 0);
        plant.put(nozzle, AllBlocks.NOZZLE.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
        plant.compressor(c1, RPM);
        plant.compressor(c2, SECOND_RPM);
        plant.route(Direction.DOWN, at(4, 1, 0), List.of(at(4, 0, 0), at(4, 0, 2), at(4, 9, 2), at(8, 9, 2), at(8, 9, -2), at(8, 3, -2)), S);
        plant.route(Direction.UP, PlaytestPlant.discharge(c1), List.of(at(9, 11, -1), at(16, 11, -1), at(16, 11, -2), at(16, 3, -2)), S);

        // 2. Direct contact cooler (six high): cooling water from a creative tank at ambient, the warm water into one that voids it.
        BlockPos cooler = at(26, 0, 0);
        var sections = new DirectContactCoolerBlock.Section[] {DirectContactCoolerBlock.Section.BOTTOM, DirectContactCoolerBlock.Section.INLET, DirectContactCoolerBlock.Section.MIDDLE,
            DirectContactCoolerBlock.Section.MIDDLE, DirectContactCoolerBlock.Section.MIDDLE, DirectContactCoolerBlock.Section.TOP};
        for (int i = 0; i < sections.length; i++) plant.put(cooler.above(i), CEProcessBlocks.DIRECT_CONTACT_COOLER.get().defaultBlockState()
            .setValue(DirectContactCoolerBlock.FACING, N).setValue(DirectContactCoolerBlock.SECTION, sections[i]));
        plant.route(N, at(26, 0, -1), List.of(at(26, 0, -4)), N);
        creative(at(26, 0, -5), FluidStack.EMPTY);
        plant.route(S, at(26, 5, -4), List.of(at(26, 5, -1)), S);
        creative(at(26, 5, -5), FluidState.with(new FluidStack(Fluids.WATER, 1000), 293.15, 101325));
        plant.route(Direction.UP, PlaytestPlant.discharge(c2), List.of(at(17, 5, -3), at(17, 1, -3), at(26, 1, -3), at(26, 1, -1)), S);
        coolerTop = cooler.above(5);

        // 3. Molecular sieve adsorber over a blaze burner (regeneration heat): wet air in at the top front, dry air out at the bottom front.
        sieve = at(40, 3, 0);
        MolecularSieveAdsorberBlock.place(level, sieve, N);
        plant.burner(at(40, 1, 0), BlazeBurnerBlock.HeatLevel.KINDLED);
        plant.put(at(40, 0, 0), Blocks.SMOOTH_STONE.defaultBlockState());
        plant.route(Direction.UP, at(26, 6, 0), List.of(at(26, 8, 0), at(40, 8, 0), at(40, 8, -1), at(40, 4, -1)), S);

        // 4. Booster compressor (64 RPM) and expansion turbine on one shaft network: a gearbox between them, one creative motor.
        BlockPos c3 = at(50, 3, -12), exp = at(50, 3, -8);
        CentrifugalTurbomachineBlock.place(level, c3, N);
        CentrifugalTurbomachineBlock.place(level, exp, N);
        pillar(c3);
        pillar(exp);
        plant.put(at(50, 3, -10), AllBlocks.GEARBOX.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Y));
        plant.motor(at(51, 3, -10), Direction.WEST, BOOSTER_RPM);
        plant.route(N, at(40, 2, -1), List.of(at(40, 2, -14), at(40, 3, -14), at(50, 3, -14)), S);
        boost = c3;
        expander = exp;
        stage1 = c1;
        stage2 = c2;

        // 5. The main exchanger (12 long): the air enters at its east end and leaves at the west end next to the turbine; the cold vapour flows the other way.
        BlockPos e1 = at(56, 3, -10);
        exchangers = new ReactorMachineBlockEntity[] {ThermalControlGameTests.exchanger(level, e1, Direction.EAST, 12, ExchangerStructure.Kind.SHELL)};
        for (BlockPos end : new BlockPos[] {e1, e1.east(11)}) for (int y = ORIGIN.getY() + Y; y < end.getY(); y++) plant.put(new BlockPos(end.getX(), y, end.getZ()), Blocks.SMOOTH_STONE.defaultBlockState());
        plant.route(Direction.UP, PlaytestPlant.discharge(c3), List.of(at(68, 5, -13), at(68, 5, -10), at(68, 3, -10)), Direction.WEST);
        plant.route(Direction.WEST, at(55, 3, -10), List.of(at(55, 6, -10), at(51, 6, -10), at(51, 6, -9), at(51, 5, -9)), Direction.DOWN);

        // 6. The expander's two-phase outlet (a few percent liquid air) feeds the column directly; the column's liquid credit adds the small parcels up.
        var column = plant.column(at(52, 0, 0), "air");
        columnPos = column.getBlockPos();
        plant.route(S, at(50, 3, -6), List.of(at(50, 3, -4), at(55, 3, -4), at(55, 3, 0), at(55, 2, 0), at(54, 2, 0)), Direction.WEST, 1);
        // Products: the north face of an outlet cell gives cold gas, its west face only the liquid. Liquid oxygen and nitrogen go into cryogenic tanks west of the column.
        oxygenTank = liquidTo(at(51, 0, 0), at(49, 0, 0), "液体酸素");
        nitrogenTank = liquidTo(at(51, 13, 0), at(49, 0, -1), "液体窒素");
        for (int y = 2; y < 13; y++) plant.put(at(50, y, 0), Blocks.SMOOTH_STONE.defaultBlockState());
        gasToVoid(at(52, 0, -1));
        gasToVoid(at(52, 9, -1));
        plant.put(at(52, 13, -1), stainlessPump().setValue(BlockStateProperties.FACING, N));
        plant.PUMPS.add(at(52, 13, -1));

        // 7. The column's cold nitrogen is the cold stream of the main exchanger (counter-current to the air); the warm gas regenerates the adsorber, the rest vents.
        plant.route(N, at(52, 13, -2), List.of(at(52, 13, -11), at(56, 13, -11), at(56, 7, -11), at(56, 7, -10), at(56, 4, -10)), Direction.DOWN);
        plant.route(Direction.UP, at(67, 4, -10), List.of(at(67, 8, -10), at(44, 8, -10), at(44, 8, -3)), S);
        creative(at(44, 8, -2), FluidStack.EMPTY);
        tee(at(44, 8, -10), Direction.DOWN);
        plant.route(Direction.DOWN, at(44, 7, -10), List.of(at(44, 3, -10), at(44, 3, 3), at(40, 3, 3), at(40, 3, 1)), N);

        // Cooldown: a creative tank of cold dry air joins the return line at the cold end of the exchanger until the cycle has cooled itself down; then it is emptied.
        bootTank = at(62, 7, -10);
        var cold = FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1000), COLD_KELVIN, 3.7e5);
        plant.route(Direction.WEST, at(61, 7, -10), List.of(at(57, 7, -10)), Direction.WEST);
        tee(at(56, 7, -10), Direction.EAST);
        creative(bootTank, cold);

        plant.driveAll();
        // A pump moves rpm/2 mB per tick: the nitrogen outlet's pump is turned slowly so that it draws less cold gas than the column makes. The column then keeps a stock of cold nitrogen,
        // which is what its liquid credit is counted against, and the cold stream through the exchanger stays steady.
        for (BlockPos[] drive : plant.DRIVES) if (drive[0].equals(at(52, 13, -1))) ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity) world.getBlockEntity(drive[1])).generatedSpeed.setValue(COLD_PUMP_RPM);
        if (player != null) {
            player.teleportTo(level, 30, Y, 12, 180, 0);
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

    /** One line per stage of the chain. */
    public static String stages() {
        var a = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(stage1);
        var b = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(stage2);
        var c = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(boost);
        var x = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(expander);
        var cooler = world.getCapability(Capabilities.FluidHandler.BLOCK, coolerTop, Direction.UP);
        var ads = (MolecularSieveAdsorberBlockEntity) world.getBlockEntity(sieve);
        var col = (FractionatingColumnBlockEntity) world.getBlockEntity(columnPos);
        var sb = new StringBuilder();
        sb.append("\n  compressor 1 ").append(a.status()).append(" ratio ").append(String.format("%.2f", a.ratio())).append(" flow ").append(a.flow()).append(" | ").append(state(a.outlet().getFluid()));
        sb.append("\n  compressor 2 ").append(b.status()).append(" ratio ").append(String.format("%.2f", b.ratio())).append(" flow ").append(b.flow()).append(" | ").append(state(b.outlet().getFluid()));
        sb.append("\n  cooler out   ").append(state(lastCooler));
        sb.append("\n  adsorber     ").append(ads.status()).append(" bed ").append(ads.activeBed() == 0 ? "A" : "B").append(" load ").append(Math.round(ads.load(0))).append("/").append(Math.round(ads.load(1)))
            .append(" ").append(ads.bed(0)).append("/").append(ads.bed(1)).append(" regen flow ").append(ads.regenFlow()).append(" | dry ").append(state(lastDry));
        sb.append("\n  booster      ").append(c.status()).append(" ratio ").append(String.format("%.2f", c.ratio())).append(" flow ").append(c.flow()).append(String.format(" work %.0f W", c.work())).append(" | ").append(state(c.outlet().getFluid()));
        for (int i = 0; i < exchangers.length; i++) sb.append("\n  exchanger ").append(i + 1).append("  ").append(exchangers[i].status()).append(" frost ").append(String.format("%.1f", exchangers[i].thermal().frost())).append(" moved ").append(exchangers[i].thermal().coldFlow()).append("/").append(exchangers[i].thermal().hotFlow())
            .append(" | air in ").append(state(exchangers[i].thermal().tank(0).getFluid())).append(" | N2 in ").append(state(exchangers[i].thermal().tank(2).getFluid())).append(" | air out ").append(state(exchangers[i].thermal().tank(1).getFluid())).append(" | N2 out ").append(state(exchangers[i].thermal().tank(3).getFluid()));
        sb.append("\n  expander     ").append(x.status()).append(" eff ").append(String.format("%.2f", x.efficiency())).append(" flow ").append(x.flow()).append(String.format(" work %.0f W of %.0f W", x.work(), x.available())).append(" | ").append(state(x.inlet().getFluid())).append(" | last out ").append(state(lastExp));
        sb.append("\n  column       ").append(col.status()).append(" air ").append(col.stock(DistillationProfile.AIR)).append(" O2 ").append(col.stock(DistillationProfile.OXYGEN)).append(" N2 ").append(col.stock(DistillationProfile.NITROGEN)).append(" Ar ").append(col.stock(DistillationProfile.ARGON));
        sb.append("\n  cold-start N2 tanks ").append(plant.amount(bootTank, null, null)).append(" mB");
        if (DEBUG) {
            var idle = new StringBuilder();
            for (BlockPos pump : plant.PUMPS) if (world.getBlockEntity(pump) instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity k && k.getSpeed() == 0) idle.append(' ').append(pump.subtract(ORIGIN).toShortString());
            sb.append("\n  pumps standing still:").append(idle);
            var port = world.getCapability(Capabilities.FluidHandler.BLOCK, columnPos.offset(0, 13, 0), Direction.NORTH);
            sb.append("\n  N2 outlet port: ").append(port == null ? "none" : port.getTanks() + " tanks, drain(100) = " + state(port.drain(100, IFluidHandler.FluidAction.SIMULATE)) + ", tank0 " + state(port.getFluidInTank(0)) + ", tank1 " + state(port.getFluidInTank(1)));
            BlockPos[] watch = {at(61, 7, -10), at(60, 7, -10), at(57, 7, -10), at(56, 7, -10), at(56, 6, -10), at(56, 4, -10), at(56, 7, -11), at(52, 13, -2), at(50, 3, -6), at(50, 3, -5), at(55, 2, 0), at(54, 2, 0)};
            for (int k = 0; k < watch.length; k++) {
                BlockPos cell = watch[k];
                sb.append("\n    line ").append(cell.subtract(ORIGIN).toShortString()).append(' ').append(world.getBlockState(cell).getBlock().getDescriptionId().replace("block.create_refinery_n_reactors.", ""));
                if (world.getBlockEntity(cell) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity smart && smart.getBehaviour(com.simibubi.create.content.fluids.FluidTransportBehaviour.TYPE) instanceof com.simibubi.create.content.fluids.FluidTransportBehaviour fb) for (Direction d : Direction.values()) {
                    var conn = fb.getConnection(d);
                    if (conn != null) sb.append(" ").append(d.getName()).append(conn.hasFlow() ? "(flow " + state(conn.getProvidedFluid()) + ")" : "(-)");
                }
            }
            for (BlockPos cell : plant.LINES) {
                var f = world.getCapability(Capabilities.FluidHandler.BLOCK, cell, null);
                if (f != null && f.getTanks() > 0 && !f.getFluidInTank(0).isEmpty() && cell.getX() - ORIGIN.getX() >= 44) sb.append("\n    ").append(cell.subtract(ORIGIN).toShortString()).append(' ').append(state(f.getFluidInTank(0)));
            }
        }
        if (world.getBlockEntity(at(52, 13, -1)) instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity pump) sb.append("\n  cold pump    ").append(pump.getSpeed()).append(" RPM");
        var broken = new StringBuilder();
        for (BlockPos cell : plant.LINES) if (world.getBlockState(cell).isAir()) broken.append(' ').append(cell.subtract(ORIGIN).toShortString());
        if (!broken.isEmpty()) sb.append("\n  BROKEN LINES").append(broken);
        sb.append("\n  tanks        LN2 ").append(plant.amount(nitrogenTank, null, null)).append(" mB, LOX ").append(plant.amount(oxygenTank, null, null)).append(" mB");
        return sb.toString();
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        try { step(); } catch (RuntimeException error) {
            LOG.error(TAG + " tick failed", error);
            failure = error.getMessage();
        }
    }

    /** One server tick of the plant: the cooldown tank is emptied after BOOT_TICKS, the chain is logged and measured. */
    public static void step() {
        serverTicks++;
        var coolerPort = world.getCapability(Capabilities.FluidHandler.BLOCK, coolerTop, Direction.UP);
        if (coolerPort != null && !coolerPort.getFluidInTank(0).isEmpty()) lastCooler = coolerPort.getFluidInTank(0).copy();
        if (world.getBlockEntity(sieve) instanceof MolecularSieveAdsorberBlockEntity ads && !ads.dryTank().isEmpty()) lastDry = ads.dryTank().getFluid().copy();
        if (world.getBlockEntity(expander) instanceof CentrifugalTurbomachineBlockEntity xe && !xe.inlet().isEmpty()) lastExp = xe.inlet().getFluidInTank(0).copy();
        if (serverTicks == 5 || serverTicks == 40) plant.correctDrives((pos, speed) -> speed < 0);
        if (serverTicks == BOOT_TICKS) {
            plant.supply(bootTank, FluidStack.EMPTY);
            LOG.info("{} cooldown nitrogen switched off at t={}{}", TAG, serverTicks, stages());
        }
        long measured = serverTicks - WARMUP_TICKS;
        if (measured == 0) {
            startNitrogen = plant.amount(nitrogenTank, null, null);
            startOxygen = plant.amount(oxygenTank, null, null);
        }
        if (serverTicks % LOG_TICKS == 0) LOG.info("{} t={}{}", TAG, serverTicks, stages());
        if (measured < WINDOW_TICKS) return;
        double seconds = WINDOW_TICKS / 20.0;
        int stored = plant.amount(nitrogenTank, null, null);
        double made = stored - startNitrogen, lox = plant.amount(oxygenTank, null, null) - startOxygen;
        String summary = String.format("liquid nitrogen %.3f mB/s (%d mB in the tank), liquid oxygen %.3f mB/s over %.0f s after the cooldown nitrogen was switched off at t=%d%s",
            made / seconds, stored, lox / seconds, seconds, BOOT_TICKS, stages());
        verdict = serverTicks > BOOT_TICKS && made > 0 ? "VERIFIED: " + summary : "FAILED: no liquid nitrogen was made from air: " + summary;
        plant.requireNoWear();
        done = true;
    }

    public static boolean done() { return done; }
    public static String failure() { return failure; }
    public static String verdict() { return verdict; }
}
