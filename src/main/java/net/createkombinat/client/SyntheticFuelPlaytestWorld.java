package net.createkombinat.client;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.GsonBuilder;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.tank.CreativeFluidTankBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.createkombinat.block.entity.GasifierBlockEntity;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.gametest.AbsorptionTowerGameTests;
import net.createkombinat.gametest.DistillationGameTests;
import net.createkombinat.gametest.ReactionTowerGameTests;
import net.createkombinat.gametest.ThermalControlGameTests;
import net.createkombinat.mixture.GasPassThrough;
import net.createkombinat.registry.CEGasifier;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CETransport;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with the synthetic fuel line built from felled wood to a running diesel engine: logs from a chest are baked to
 * charcoal on a belt in a fan's blast past a blaze burner and drop through a chute into the gasifier roof; a Create boiler sends steam to the
 * gasifier; its washed water gas is compressed as it is in a reciprocating compressor and turned to synthetic crude over an iron
 * Fischer-Tropsch catalyst, the surplus carbon monoxide leaving with the tail gas, which fuels the gasifier's burner; a second column cuts the crude, and its diesel runs a Create Diesel
 * Generators engine. Every transfer is a Create belt, chute or pump on a stainless line. {@code -Dkombinat.syntheticFuelPlaytest} builds it,
 * runs it until the engine turns on the plant's own diesel, checks the line and saves the world for play.
 */
public final class SyntheticFuelPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(SyntheticFuelPlaytestWorld.class);
    private static final String WORLD = "kombinat-synthetic-fuel-" + System.currentTimeMillis();
    private static final int TIMEOUT = 48_000, ENGINE_TICKS = 600, Y = -60;
    private static final BlockPos GASIFIER = new BlockPos(0, Y + 1, 0), GASIFIER_ROOF = GASIFIER.above(5);
    private static final BlockPos CYLINDER = new BlockPos(1, Y + 3, -14);
    private static final BlockPos FT = new BlockPos(6, Y + 2, -20), CRUDE = new BlockPos(16, Y, -20), ENGINE = new BlockPos(26, Y + 1, -34);
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static PlaytestPlant plant;
    private static int peak;
    private static SyngasTrain syngas;
    private static volatile String failure;
    private static volatile boolean done;
    private static int phase, ticks;
    private static long serverTicks, engineTicks;

    private SyntheticFuelPlaytestWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Kombinat synthetic fuel test", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 2;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        build(server.overworld(), server.getPlayerList().getPlayers().getFirst());
                        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, SyntheticFuelPlaytestWorld::serverTick);
                    } catch (RuntimeException error) {
                        LOG.error("SYNTHETIC FUEL build failed", error);
                        failure = error.toString();
                    }
                });
            } else if (phase == 2) {
                if (failure != null) throw new IllegalStateException(failure);
                if (!done) return;
                phase = 3;
                ticks = 0;
                view(mc, 26, -44, 18, 150, 30);
            } else if (phase == 3 && ++ticks == 60) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "synthetic-fuel-overview.png", mc.getMainRenderTarget(), message -> { });
                view(mc, 30, -54, -24, 120, 25);
            } else if (phase == 3 && ticks == 120) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "synthetic-fuel-engine.png", mc.getMainRenderTarget(), message -> { });
                BlockPos spawn = new BlockPos(12, Y, 8);
                view(mc, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 150, 15);
                var server = mc.getSingleplayerServer();
                server.execute(() -> server.saveEverything(false, true, true));
            } else if (phase == 3 && ticks > 160) {
                phase = -2;
                Files.writeString(mc.gameDirectory.toPath().resolve("synthetic-fuel-playtest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
                LOG.info("SYNTHETIC FUEL PLAYTEST VERIFIED: {}", REPORT);
                mc.stop();
            }
        } catch (Exception error) {
            phase = -1;
            LOG.error("SYNTHETIC FUEL PLAYTEST FAILED: {}", REPORT, error);
            mc.stop();
        }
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

    private static void build(ServerLevel level, ServerPlayer player) {
        plant = new PlaytestPlant(level, Y);
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        server.tickRateManager().setTickRate(Integer.getInteger("kombinat.syntheticFuelTickRate", 20));

        syngas = new SyngasTrain(plant, level, GASIFIER);
        plant.reciprocating(CYLINDER);
        syngas.build(CYLINDER);
        var ft = ReactionTowerGameTests.tower(level, FT, 3, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) ft.insert(CEItems.IRON_FT_CATALYST_CORE.toStack());
        plant.burner(ft.getBlockPos().offset(-1, -1, -1), BlazeBurnerBlock.HeatLevel.KINDLED);

        // The compressed syngas, still a mixture, into the west side of the tower's bottom layer.
        BlockPos inlet = ft.getBlockPos().west(2);
        plant.route(Direction.DOWN, CYLINDER.below(), List.of(CYLINDER.below(2), new BlockPos(CYLINDER.getX(), Y + 1, inlet.getZ()),
            new BlockPos(inlet.getX(), Y + 1, inlet.getZ()), inlet), Direction.EAST);
        // The tail gas, the FT off-gas with the surplus carbon monoxide the catalyst cannot use, round the tower's north side, down to the floor and through a
        // pressure-reducing valve to the burner under the gasifier, which burns it as fuel.
        BlockPos offgas = ft.getBlockPos().offset(2, 2, 0), burner = syngas.gasifier.below(), round = offgas.north(3), side = burner.west(2);
        plant.route(Direction.EAST, offgas, List.of(round, new BlockPos(side.getX(), round.getY(), round.getZ()), new BlockPos(side.getX(), Y, round.getZ()), side.north(5)), Direction.SOUTH);
        plant.reducer(side.north(4), Direction.SOUTH);
        plant.route(Direction.SOUTH, side.north(3), List.of(side.north(), side.north().east(), burner.west()), Direction.EAST);

        // The crude from under the tower to the second column, whose cuts go to stores and the diesel to the engine.
        var crude = plant.column(CRUDE, "distill_synthetic_crude");
        BlockPos crudeInlet = plant.inlet(crude, "distill_synthetic_crude");
        BlockPos under = ft.getBlockPos().below();
        int crudeZ = ft.getBlockPos().getZ() + 2;
        plant.route(Direction.DOWN, under, List.of(under.below(), new BlockPos(under.getX(), Y, crudeZ),
            new BlockPos(crudeInlet.getX(), Y, crudeZ), new BlockPos(crudeInlet.getX(), Y, crudeInlet.getZ()), crudeInlet), Direction.WEST);
        engine(level);
        int store = 0, index = 0;
        for (var cut : plant.cuts(crude, "distill_synthetic_crude")) {
            // The cuts leave the same face one above another, so their pumps stand at different distances to keep their cogs apart.
            int pumpAt = 1 + 2 * index++;
            String id = BuiltInRegistries.FLUID.getKey(cut.fluid()).getPath();
            if (cut.fluid().isSame(CEProcessFluids.LOW_SULFUR_DIESEL.get())) {
                // A horizontal engine takes its fuel from below.
                BlockPos fuel = ENGINE.below(), turn = cut.pipe().north(9);
                plant.route(Direction.NORTH, cut.pipe(), List.of(turn, turn.atY(fuel.getY()), new BlockPos(turn.getX(), fuel.getY(), fuel.getZ()), fuel), Direction.UP, pumpAt);
                REPORT.put("dieselCut", cut.pipe().toShortString());
            } else {
                BlockPos end = cut.pipe().north(8).west(2 + 2 * store++);
                var line = plant.route(Direction.NORTH, cut.pipe(), List.of(cut.pipe().north(8), new BlockPos(end.getX(), cut.pipe().getY(), end.getZ())), Direction.WEST, pumpAt);
                plant.store(line.getLast(), Direction.WEST, label(id), cut.fluid().isSame(CEProcessFluids.FT_OFFGAS.get()));
            }
        }

        plant.driveAll();
        plant.sign(CYLINDER.offset(0, -3, 2), "合成ガス圧縮機");
        plant.sign(FT.offset(-1, -2, 4), "FT反応塔");
        plant.sign(CRUDE.offset(-1, 0, 2), "合成原油分留");
        plant.sign(ENGINE.offset(0, -1, 2), "ディーゼルエンジン");
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        BlockPos spawn = new BlockPos(12, Y, 8);
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 150, 15);
        player.setRespawnPosition(Level.OVERWORLD, spawn, 150, true, false);
        level.setDefaultSpawnPos(spawn, 150);
        REPORT.put("world", WORLD);
    }

    private static String label(String id) {
        return switch (id) {
            case "ft_offgas" -> "軽質ガス";
            case "synthetic_naphtha" -> "合成ナフサ";
            case "molten_paraffin" -> "溶融パラフィン";
            default -> id;
        };
    }

    private static void engine(ServerLevel level) {
        plant.put(ENGINE, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("createdieselgenerators", "diesel_engine")).defaultBlockState()
            .setValue(BlockStateProperties.FACING, Direction.EAST));
        plant.put(ENGINE.east(), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        plant.put(ENGINE.east(2), AllBlocks.SPEEDOMETER.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)
            .setValue(com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
        plant.put(ENGINE.east(3), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        plant.put(ENGINE.east(4), AllBlocks.ENCASED_FAN.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        ServerLevel level = event.getServer().overworld();
        try {
            serverTicks++;
            // A cog or belt train sets each drive's turning direction; flip any that runs backwards.
            if (serverTicks == 5 || serverTicks == 40) plant.correctDrives(syngas::wrongWay);
            if (serverTicks == 20) {
                syngas.start();
            }
            if (serverTicks < 20) return;
            var gasifier = (GasifierBlockEntity) level.getBlockEntity(GASIFIER);
            plant.meterBurner(GASIFIER.below());
            var ft = (ReactionTowerBlockEntity) level.getBlockEntity(FT.offset(1, 0, 1));
            PlaytestPlant.require(gasifier != null && ft != null, "The generated world was left before the checks finished");
            mark("charcoalInGasifier", gasifier.itemCount(0) > 0);
            mark("steamInGasifier", !gasifier.fluid(1).isEmpty());
            mark("waterGasMade", !gasifier.fluid(2).isEmpty());
            int compressed = plant.amount(CYLINDER, Direction.DOWN, null);
            mark("syngasCompressed", compressed > 0);
            int crude = 0;
            for (int i = 0; i < 4; i++) if (ft.tank(i).getFluid().isSame(CEProcessFluids.SYNTHETIC_CRUDE_OIL.get())) crude += ft.tank(i).getAmount();
            mark("crudeMade", crude > 0 || REPORT.containsKey("dieselAtEngine"));
            var engine = level.getBlockEntity(ENGINE);
            float speed = level.getBlockEntity(ENGINE.east()) instanceof KineticBlockEntity shaft ? Math.abs(shaft.getSpeed()) : 0;
            int fuel = plant.amount(ENGINE, Direction.DOWN, null);
            mark("dieselAtEngine", fuel > 0);
            var passThrough = GasPassThrough.of(ft);
            peak = Math.max(peak, passThrough == null ? 0 : passThrough.gas().getAmount());
            if (speed > 0) { mark("engineTurning", true); engineTicks++; }
            if (serverTicks % 400 == 0) plant.logLines(LOG, "SYNTHETIC FUEL");
            if (serverTicks % 400 == 0)
                LOG.info("SYNTHETIC FUEL tick {} gasifier={} coal={} steam={} gas={} ft={} crude={} compressed={} engineFuel={} rpm={}", serverTicks, gasifier.status(),
                    gasifier.itemCount(0), gasifier.fluid(1).getAmount(), gasifier.fluid(2).getAmount(), ft.status(), crude, compressed, fuel, speed);
            PlaytestPlant.require(serverTicks < TIMEOUT, "The line stalled: " + REPORT + ", gasifier " + gasifier.status() + ", tower " + ft.status());
            // The gasifier works in batches, so the diesel and the engine come in runs: count the ticks the plant's diesel has turned the engine.
            if (engineTicks < ENGINE_TICKS) return;
            plant.requireNoWear();
            REPORT.put("ticks", serverTicks);
            REPORT.put("engineRpm", speed);
            REPORT.put("engineFuelMb", fuel);
            REPORT.put("tailGasBurnedMb", plant.burnerTakenMb());
            REPORT.put("gasifierBurnerHeat", level.getBlockState(GASIFIER.below()).getValue(BlazeBurnerBlock.HEAT_LEVEL).name());
                        REPORT.put("towerPassThroughPeakMb", peak);
            REPORT.put("towerPassThroughNowMb", passThrough == null ? 0 : passThrough.gas().getAmount());
            REPORT.put("gasifierStatus", gasifier.status());
            REPORT.put("towerStatus", ft.status());
            REPORT.put("linesChecked", plant.LINES.size());
            done = true;
        } catch (RuntimeException error) {
            LOG.error("SYNTHETIC FUEL tick failed", error);
            failure = error.getMessage();
        }
    }

    private static void mark(String key, boolean reached) {
        if (reached && !REPORT.containsKey(key)) {
            REPORT.put(key, serverTicks);
            LOG.info("SYNTHETIC FUEL {} at tick {}", key, serverTicks);
        }
    }
}
