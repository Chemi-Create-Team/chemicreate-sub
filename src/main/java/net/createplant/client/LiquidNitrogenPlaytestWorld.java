package net.createplant.client;

import java.util.Arrays;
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
    private static final int Y = -60, RPM = 128, LOG_TICKS = 200;
    private static final int WARMUP_TICKS = Integer.getInteger("createplant.liquidNitrogenWarmup", 1200), WINDOW_TICKS = Integer.getInteger("createplant.liquidNitrogenSeconds", 180) * 20;
    private static final String[] SHOTS = System.getProperty("createplant.liquidNitrogenShots", "").isEmpty() ? new String[0] : System.getProperty("createplant.liquidNitrogenShots").split(";");
    // Two intakes and two compressors side by side, and the column east of them.
    private static final BlockPos[] NOZZLES = {new BlockPos(4, Y + 2, 0), new BlockPos(12, Y + 2, 0)};
    private static final BlockPos[] COMPRESSORS = {new BlockPos(8, Y + 3, 0), new BlockPos(16, Y + 3, 0)};
    private static final BlockPos COLUMN = new BlockPos(26, Y, -12);
    private static PlaytestPlant plant;
    private static ServerLevel world;
    private static volatile String failure, verdict;
    private static volatile boolean done;
    private static int phase, ticks, shot, shotTicks;
    private static long serverTicks;
    private static BlockPos nitrogenTank, oxygenTank, argonTank;
    private static long airSum, airTicks;
    private static double workSum, startNitrogen, startOxygen, startArgon;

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

    private static void build(ServerLevel level, ServerPlayer player) {
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        plant = new PlaytestPlant(level, Y);
        world = level;

        // Air: each nozzle feeds a line that rises over its compressor and drops into the turbomachine's north eye.
        for (int i = 0; i < 2; i++) {
            BlockPos nozzle = NOZZLES[i], compressor = COMPRESSORS[i], intake = nozzle.below();
            plant.put(nozzle, AllBlocks.NOZZLE.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
            plant.compressor(compressor, RPM);
            plant.route(Direction.DOWN, intake, java.util.List.of(intake.below(), intake.below().south(2), intake.below().south(2).atY(Y + 9),
                new BlockPos(compressor.getX(), Y + 9, intake.getZ() + 2), new BlockPos(compressor.getX(), Y + 9, PlaytestPlant.suction(compressor).getZ()),
                PlaytestPlant.suction(compressor)), Direction.SOUTH);
        }

        // The first compressor's discharge line runs to the column's inlet; the second one's joins it from below at a tee.
        var column = plant.column(COLUMN, "air");
        BlockPos airInlet = column.getBlockPos().offset(2, 2, 0), dischargeA = PlaytestPlant.discharge(COMPRESSORS[0]), dischargeB = PlaytestPlant.discharge(COMPRESSORS[1]);
        plant.route(Direction.UP, dischargeA, java.util.List.of(dischargeA.atY(Y + 11), new BlockPos(airInlet.getX(), Y + 11, dischargeA.getZ()),
            new BlockPos(airInlet.getX(), Y + 11, airInlet.getZ()), airInlet), Direction.WEST);
        plant.route(Direction.UP, dischargeB, java.util.List.of(dischargeB.atY(Y + 10)), Direction.UP);
        BlockPos tee = dischargeB.atY(Y + 11);
        var teeState = level.getBlockState(tee);
        plant.put(tee, teeState.getBlock() instanceof EncasedPipeBlock ? teeState.setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.DOWN), true)
            : teeState.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.DOWN), true));

        // Products: liquid oxygen and crude argon on the outlets as in the fertilizer plant; liquid nitrogen from the top outlet through a smart pipe filtered to it.
        BlockPos oxygenCut = column.getBlockPos().offset(0, 0, -1), argonCut = column.getBlockPos().offset(0, 9, -1), nitrogenCut = column.getBlockPos().offset(0, 13, -1);
        var liquidOxygen = plant.route(Direction.NORTH, oxygenCut, java.util.List.of(oxygenCut.north(2), oxygenCut.north(2).west(2)), Direction.WEST);
        oxygenTank = cryogenicStore(liquidOxygen.getLast(), Direction.WEST, "液体酸素");
        var argon = plant.route(Direction.NORTH, argonCut, java.util.List.of(argonCut.north(2), argonCut.north(2).east(3)), Direction.EAST);
        plant.store(argon.getLast(), Direction.EAST, "粗アルゴン", true);
        argonTank = argon.getLast().east();
        BlockPos pump = nitrogenCut.north();
        plant.put(nitrogenCut, AllBlocks.SMART_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        plant.put(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        plant.PUMPS.add(pump);
        var sample = new ItemStack(CDGBlocks.CANISTER.asItem());
        ((FueledToolItem) sample.getItem()).getFluidHandler(sample).fill(FluidThermal.at(FluidForm.LIQUID_NITROGEN.stack(1000), 77.36), IFluidHandler.FluidAction.EXECUTE);
        PlaytestPlant.require(BlockEntityBehaviour.get(level.getBlockEntity(nitrogenCut), FilteringBehaviour.TYPE).setFilter(sample), "The smart pipe takes the liquid nitrogen filter");
        nitrogenTank = pump.north();
        plant.put(nitrogenTank, CETransport.CRYOGENIC_TANK.get().defaultBlockState());
        plant.put(nitrogenTank.above(), CETransport.CRYOGENIC_TANK.get().defaultBlockState());
        plant.sign(nitrogenTank.north(), "液体窒素");

        plant.driveAll();
        plant.sign(NOZZLES[0].offset(-1, -2, 1), "空気取入口");
        plant.sign(NOZZLES[1].offset(-1, -2, 1), "空気取入口");
        plant.sign(COMPRESSORS[0].offset(0, -3, 2), "遠心ターボ圧縮機 1");
        plant.sign(COMPRESSORS[1].offset(0, -3, 2), "遠心ターボ圧縮機 2");
        plant.sign(COLUMN.offset(-1, 0, 2), "空気分離塔");

        player.teleportTo(level, 20, Y, 12, 180, 0);
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.setItemSlot(EquipmentSlot.MAINHAND, AllItems.WRENCH.asStack());
    }

    /** A cryogenic tank (two high) beside a line end that opens into it, with its sign; returns the lower tank block. */
    private static BlockPos cryogenicStore(BlockPos pipe, Direction side, String name) {
        BlockPos at = pipe.relative(side);
        plant.put(pipe, world.getBlockState(pipe).setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true));
        plant.put(at, CETransport.CRYOGENIC_TANK.get().defaultBlockState());
        plant.put(at.above(), CETransport.CRYOGENIC_TANK.get().defaultBlockState());
        plant.sign(at.north(), name);
        return at;
    }

    private static double nitrogenMade(FractionatingColumnBlockEntity column) {
        return plant.amount(nitrogenTank, null, null) + column.stock(DistillationProfile.NITROGEN) / (double) PhaseChange.ratio(new FluidStack(net.createplant.registry.CEFluids.NITROGEN_GAS.get(), 1));
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        try {
            serverTicks++;
            if (serverTicks == 5 || serverTicks == 40) plant.correctDrives((pos, speed) -> speed < 0);
            var column = (FractionatingColumnBlockEntity) world.getBlockEntity(COLUMN);
            var a = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(COMPRESSORS[0]);
            var b = (CentrifugalTurbomachineBlockEntity) world.getBlockEntity(COMPRESSORS[1]);
            long measured = serverTicks - WARMUP_TICKS;
            if (measured == 0) {
                startNitrogen = nitrogenMade(column);
                startOxygen = plant.amount(oxygenTank, null, null);
                startArgon = plant.amount(argonTank, null, null);
            }
            if (measured > 0) {
                airSum += a.flow() + b.flow();
                workSum += a.work() + b.work();
                airTicks++;
            }
            if (serverTicks % LOG_TICKS == 0) LOG.info("{} t={} compressors {}/{} ratio {}/{} flow {}/{} mB/t power {}/{} SU | column {} air {} N2 gas {} | liquid N2 {} mB, liquid O2 {} mB, argon {} mB",
                TAG, serverTicks, a.status(), b.status(), String.format("%.2f", a.ratio()), String.format("%.2f", b.ratio()), a.flow(), b.flow(),
                Math.round(a.work() / CentrifugalTurbomachineBlockEntity.WATTS_PER_SU), Math.round(b.work() / CentrifugalTurbomachineBlockEntity.WATTS_PER_SU), column.status(),
                column.stock(DistillationProfile.AIR), column.stock(DistillationProfile.NITROGEN), plant.amount(nitrogenTank, null, null), plant.amount(oxygenTank, null, null), plant.amount(argonTank, null, null));
            if (measured < WINDOW_TICKS) return;
            double seconds = airTicks / 20.0, made = nitrogenMade(column) - startNitrogen, lox = plant.amount(oxygenTank, null, null) - startOxygen, argon = plant.amount(argonTank, null, null) - startArgon;
            double air = airSum / seconds, power = workSum / airTicks / CentrifugalTurbomachineBlockEntity.WATTS_PER_SU;
            int stored = plant.amount(nitrogenTank, null, null);
            String summary = String.format("compressed air %.1f mB/s (%.1f mB/t), liquid nitrogen %.3f mB/s (%d mB in the tank), liquid oxygen %.2f mB/s, crude argon %.2f mB/s, compressors draw %.0f SU, column %s over %.0f s",
                air, air / 20, made / seconds, stored, lox / seconds, argon / seconds, power, column.status(), seconds);
            verdict = stored > 0 && made > 0 ? "VERIFIED: " + summary : "FAILED: no liquid nitrogen reached the tank: " + summary;
            plant.requireNoWear();
            done = true;
        } catch (RuntimeException error) {
            LOG.error(TAG + " tick failed", error);
            failure = error.getMessage();
        }
    }
}
