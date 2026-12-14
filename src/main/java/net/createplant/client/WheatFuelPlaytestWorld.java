package net.createplant.client;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.GsonBuilder;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.contraptions.IControlContraption;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.contraptions.piston.LinearActuatorBlockEntity;
import com.simibubi.create.content.contraptions.piston.MechanicalPistonBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltHelper;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.transmission.sequencer.Instruction;
import com.simibubi.create.content.kinetics.transmission.sequencer.InstructionSpeedModifiers;
import com.simibubi.create.content.kinetics.transmission.sequencer.SequencedGearshiftBlock;
import com.simibubi.create.content.kinetics.transmission.sequencer.SequencedGearshiftBlockEntity;
import com.simibubi.create.content.kinetics.transmission.sequencer.SequencerInstructions;
import com.simibubi.create.content.logistics.funnel.FunnelBlock;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.contraptions.actors.psi.PortableStorageInterfaceBlock;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.createplant.block.ReciprocatingCompressorBlock;
import net.createplant.block.entity.GasifierBlockEntity;
import net.createplant.block.entity.ReactionTowerBlockEntity;
import net.createplant.gametest.AbsorptionTowerGameTests;
import net.createplant.gametest.ReactionTowerGameTests;
import net.createplant.gametest.ThermalControlGameTests;
import net.createplant.registry.CEChlorAlkali;
import net.createplant.registry.CEGasifier;
import net.createplant.registry.CEItems;
import net.createplant.registry.CEProcessFluids;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with a wheat-fuelled synthetic fuel plant: a 48 x 64 field of wheat on three by four chunks is cut by a row of Create harvesters
 * under a barrel beam that a sticky mechanical piston carries the length of the field and back (a sequenced gearshift turns the piston by its distance and
 * reverses it, a pulse timer starts each round); the barrels collect the drops, and at home a portable storage interface pair hands them over: wheat through a
 * smart chute to a basin under a mechanical press, which packs it into hay bales, seeds through a funnel to a chest. The bales go on a belt through the blast of
 * fans past blaze burners (charcoal by the smelting recipe) and up a ramp into the gasifier roof; from there the plant is the synthetic fuel line: boiler steam,
 * water-cooled exchanger, absorption tower, a fractionating column that splits carbon monoxide from hydrogen, two reciprocating compressors, an iron
 * Fischer-Tropsch tower, a second column and a Create Diesel Generators engine on the diesel. Every structure stands on the floor.
 * {@code -Dcreateplant.wheatFuelPlaytest} builds it, runs it until the engine turns on the plant's own diesel, checks it and saves the world for play.
 */
public final class WheatFuelPlaytestWorld {
    private static final Logger LOG = LoggerFactory.getLogger(WheatFuelPlaytestWorld.class);
    private static final String WORLD = "createplant-wheat-fuel-" + System.currentTimeMillis();
    private static final int TIMEOUT = Integer.getInteger("createplant.wheatFuelTicks", 150_000), ENGINE_TICKS = 600, Y = -60, PLAYTEST_TICK_RATE = 100, RANDOM_TICK_SPEED = 30;
    /** The field is three chunks wide and four long, from the chunk border at x = 0, z = 0; the contraption's home row lies just south of it. */
    private static final int FIELD_X = 48, FIELD_Z = 64, STROKE = FIELD_Z, BELT_RPM = 8, RAMP_RPM = 16, ROUND_TICKS = Integer.getInteger("createplant.wheatFuelRound", 500);
    /** Water channels every nine blocks keep every farmland block within four of water. */
    private static final int[] CHANNELS = {4, 13, 22, 31, 40, 47};
    private static final int PSI_X = 1;
    private static final BlockPos PISTON = at(-1, 0, 0), GEARSHIFT = at(-3, 0, 0), TIMER = at(-3, 0, -1);
    private static final BlockPos STATIC_PSI = at(PSI_X, 3, FIELD_Z + 3), BASIN = at(PSI_X, 1, FIELD_Z + 4), PRESS = at(PSI_X, 3, FIELD_Z + 4), SEED_CHEST = at(PSI_X + 1, 1, FIELD_Z + 3);
    private static final BlockPos BELT = at(PSI_X + 1, 0, FIELD_Z + 4), BELT_END = at(9, 0, FIELD_Z + 4), RAMP_START = at(10, 0, FIELD_Z + 4), RAMP_END = at(17, 7, FIELD_Z + 4);
    private static final BlockPos GASIFIER = at(19, 1, FIELD_Z + 4), BOILER = at(19, 1, 73), WATER = at(24, 0, 73), COOLER = at(27, 0, 68), WASHER = at(37, 0, 68);
    private static final BlockPos SPLITTER = at(34, 0, 80), H2_CYLINDER = at(24, 1, 76), CO_CYLINDER = at(24, 1, 82), FT = at(10, 2, 76), CRUDE = at(4, 0, 90);
    private static final Map<String, Object> REPORT = new LinkedHashMap<>();
    private static final Map<String, Integer> PEAK = new LinkedHashMap<>();
    /** Where to stand and what to look at for each screenshot; y counts from the floor. */
    private static final String[] SHOTS = {"overview", "harvester", "baling", "fuel-line", "engine"};
    private static final double[][] VIEWS = {{-20, 30, 122, 22, 0, 66}, {16, 6, 55, 4, 1, 65}, {-5, 9, 79, 6, 2, 68}, {58, 20, 108, 18, 0, 82}, {-20, 12, 104, -2, 1, 86}};
    private static PlaytestPlant plant;
    private static ServerLevel level;
    private static final List<BlockPos> BELTS = new ArrayList<>();
    private static volatile String failure;
    private static volatile boolean done;
    private static int phase, ticks, matureAtStart;
    private static long serverTicks, engineTicks;
    private static float lowestOffset = Float.MAX_VALUE, highestOffset;
    private static boolean wentNorth, backHome;
    private static volatile boolean atHome;

    private WheatFuelPlaytestWorld() { }

    /** A cell of the world, counted from the floor. */
    private static BlockPos at(int x, int y, int z) { return new BlockPos(x, Y + y, z); }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Create-Plant wheat fuel", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 2;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        build(server.overworld(), server.getPlayerList().getPlayers().getFirst());
                        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, WheatFuelPlaytestWorld::serverTick);
                    } catch (RuntimeException error) {
                        LOG.error("WHEAT FUEL build failed", error);
                        failure = error.toString();
                    }
                });
            } else if (phase == 2) {
                if (failure != null) throw new IllegalStateException(failure);
                if (!done) return;
                phase = 3;
                ticks = 0;
                mc.options.hideGui = true;
            } else if (phase == 3 && !atHome) {
                // The beam is back at home with the harvesters in line before the pictures are taken; the world then stands still for them.
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var piston = (LinearActuatorBlockEntity) server.overworld().getBlockEntity(PISTON);
                    if (piston.offset < STROKE - 1.5 || piston.getSpeed() != 0) return;
                    server.tickRateManager().setFrozen(true);
                    server.overworld().setDayTime(6000);
                    atHome = true;
                });
            } else if (phase == 3 && ticks == 0 && ++ticks > 0) {
                look(mc, VIEWS[0]);
            } else if (phase == 3 && ++ticks % 100 == 0 && ticks / 100 <= SHOTS.length) {
                int shot = ticks / 100 - 1;
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "wheat-fuel-" + SHOTS[shot] + ".png", mc.getMainRenderTarget(), message -> { });
                if (shot + 1 < SHOTS.length) look(mc, VIEWS[shot + 1]);
                else {
                    mc.options.hideGui = false;
                    view(mc, 24.5, Y, 66.5, 180, 12);
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        server.tickRateManager().setFrozen(false);
                        server.saveEverything(false, true, true);
                    });
                }
            } else if (phase == 3 && ticks > 100 * SHOTS.length + 40) {
                phase = -2;
                Files.writeString(mc.gameDirectory.toPath().resolve("wheat-fuel-playtest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
                LOG.info("WHEAT FUEL PLAYTEST VERIFIED: {}", REPORT);
                mc.stop();
            }
        } catch (Exception error) {
            phase = -1;
            LOG.error("WHEAT FUEL PLAYTEST FAILED: {}", REPORT, error);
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

    private static void build(ServerLevel lvl, ServerPlayer player) {
        level = lvl;
        plant = new PlaytestPlant(level, Y);
        plant.straightRuns = true;
        plant.deferPumps = true;
        var server = level.getServer();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(RANDOM_TICK_SPEED, server);
        level.setDayTime(6000);
        server.tickRateManager().setTickRate(PLAYTEST_TICK_RATE);
        BlockPos spawn = at(24, 0, 66);
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 180, 12);
        player.setRespawnPosition(Level.OVERWORLD, spawn, 180, true, false);
        level.setDefaultSpawnPos(spawn, 180);
        field();
        harvester();
        unloading();
        fuelLine();
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        REPORT.put("world", WORLD);
        check();
    }

    // ---- the field ----

    /** Farmland of mature wheat on the flat ground with a water channel every nine blocks. */
    private static void field() {
        var farmland = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
        var wheat = Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7);
        var channels = java.util.Arrays.stream(CHANNELS).boxed().toList();
        for (int x = 0; x < FIELD_X; x++) for (int z = 0; z < FIELD_Z; z++) {
            if (channels.contains(x)) {
                level.setBlock(at(x, -1, z), Blocks.WATER.defaultBlockState(), 2);
                continue;
            }
            level.setBlock(at(x, -1, z), farmland, 2);
            level.setBlock(at(x, 0, z), wheat, 2);
        }
        matureAtStart = wheat(7);
        REPORT.put("fieldSize", FIELD_X + "x" + FIELD_Z + " blocks (" + FIELD_X / 16 + "x" + FIELD_Z / 16 + " chunks)");
        REPORT.put("matureWheatAtStart", matureAtStart);
        REPORT.put("randomTickSpeed", RANDOM_TICK_SPEED);
    }

    /** How many wheat blocks of the field stand at the age, or from age 1 up when {@code age} is -1. */
    private static int wheat(int age) {
        int count = 0;
        for (int x = 0; x < FIELD_X; x++) for (int z = 0; z < FIELD_Z; z++) {
            var state = level.getBlockState(at(x, 0, z));
            if (!state.is(Blocks.WHEAT)) continue;
            int grown = state.getValue(BlockStateProperties.AGE_7);
            if (age < 0 ? grown > 0 : grown == age) count++;
        }
        return count;
    }

    // ---- the harvesting contraption ----

    /**
     * A sticky piston at the north end of a lane west of the field with 64 extension poles in front of it stands extended with its head at the home row south
     * of the field; a barrel beam in front of the head carries a row of harvesters facing north, glued to it. Retracting the piston draws the beam up the whole
     * field (64 blocks, the longest stroke 64 poles allow), and the harvesters cut the wheat on the way and replant it. A sequenced gearshift turns the piston by
     * its distance, waits, reverses it and waits; a pulse timer starts the sequence again each round. The piston never places the contraption back: it stays
     * a moving contraption, so its storage interface meets the one at home each time it returns.
     */
    private static void harvester() {
        plant.put(PISTON, AllBlocks.STICKY_MECHANICAL_PISTON.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH)
            .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true).setValue(MechanicalPistonBlock.STATE, MechanicalPistonBlock.PistonState.EXTENDED));
        for (int z = 1; z < STROKE; z++) plant.put(at(-1, 0, z), AllBlocks.PISTON_EXTENSION_POLE.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
        plant.put(at(-1, 0, STROKE), AllBlocks.MECHANICAL_PISTON_HEAD.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH)
            .setValue(BlockStateProperties.PISTON_TYPE, PistonType.STICKY));
        ((SmartBlockEntity) level.getBlockEntity(PISTON)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(IControlContraption.MovementMode.MOVE_NEVER_PLACE.ordinal());
        // The piston knows it stands extended, as one that has just extended itself does.
        var piston = level.getBlockEntity(PISTON);
        var saved = piston.saveWithoutMetadata(level.registryAccess());
        saved.putFloat("Offset", STROKE);
        saved.putInt("ExtensionLength", STROKE);
        piston.loadWithComponents(saved, level.registryAccess());
        // The drive: a creative motor, a sequenced gearshift and a shaft into the piston's side.
        plant.put(at(-2, 0, 0), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        plant.put(GEARSHIFT, AllBlocks.SEQUENCED_GEARSHIFT.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X)
            .setValue(SequencedGearshiftBlock.VERTICAL, false));
        plant.motor(at(-4, 0, 0), Direction.EAST, 256);
        var instructions = ((SequencedGearshiftBlockEntity) level.getBlockEntity(GEARSHIFT)).getInstructions();
        instructions.clear();
        instructions.add(new Instruction(SequencerInstructions.TURN_DISTANCE, InstructionSpeedModifiers.BACK, STROKE));
        instructions.add(new Instruction(SequencerInstructions.DELAY, 40));
        instructions.add(new Instruction(SequencerInstructions.TURN_DISTANCE, InstructionSpeedModifiers.FORWARD, STROKE));
        instructions.add(new Instruction(SequencerInstructions.DELAY, 40));
        instructions.add(new Instruction(SequencerInstructions.END));
        // The beam: harvesters on the home row, barrels behind them, the storage interface on a barrel tower.
        for (int x = 0; x < FIELD_X; x++) plant.put(at(x, 0, STROKE), AllBlocks.MECHANICAL_HARVESTER.getDefaultState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        for (int x = -1; x < FIELD_X; x++) plant.put(at(x, 0, STROKE + 1), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        for (int y = 1; y <= 2; y++) plant.put(at(PSI_X, y, STROKE + 1), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        plant.put(at(PSI_X, 3, STROKE + 1), AllBlocks.PORTABLE_STORAGE_INTERFACE.getDefaultState().setValue(PortableStorageInterfaceBlock.FACING, Direction.SOUTH));
        // Super glue in boxes that overlap, as a player glues a long beam in pieces.
        glue(at(0, 0, STROKE), at(23, 0, STROKE + 1));
        glue(at(23, 0, STROKE), at(FIELD_X - 1, 0, STROKE + 1));
        glue(at(-1, 0, STROKE + 1), at(0, 0, STROKE + 1));
        glue(at(PSI_X, 0, STROKE + 1), at(PSI_X, 3, STROKE + 1));
    }

    private static void glue(BlockPos from, BlockPos to) {
        var entity = new SuperGlueEntity(level, SuperGlueEntity.span(from, to));
        level.addFreshEntity(entity);
    }

    // ---- handing over and baling ----

    /**
     * At home the beam's storage interface meets the static one two blocks from it. A smart chute under the static interface takes only wheat from it into a
     * hopper that fills a basin; a mechanical press over the basin packs nine wheat into a hay bale, which the basin puts on the belt. A brass funnel on the
     * interface's side takes only seeds, into a hopper over a chest, so nothing but wheat and seeds is ever taken and nothing is voided.
     */
    private static void unloading() {
        plant.put(STATIC_PSI, AllBlocks.PORTABLE_STORAGE_INTERFACE.getDefaultState().setValue(PortableStorageInterfaceBlock.FACING, Direction.NORTH));
        BlockPos chute = STATIC_PSI.below();
        plant.put(chute, AllBlocks.SMART_CHUTE.getDefaultState());
        filter(chute, Items.WHEAT);
        plant.put(chute.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.SOUTH));
        plant.put(BASIN, AllBlocks.BASIN.getDefaultState().setValue(BasinBlock.FACING, Direction.EAST));
        BlockPos funnel = STATIC_PSI.east();
        plant.put(funnel, AllBlocks.BRASS_FUNNEL.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST).setValue(FunnelBlock.EXTRACTING, true));
        filter(funnel, Items.WHEAT_SEEDS);
        plant.put(funnel.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        plant.put(SEED_CHEST, Blocks.CHEST.defaultBlockState());
        plant.support(SEED_CHEST);
        plant.support(BASIN);
        // The press turns on its own axis from a motor on a pedestal at its end.
        for (var facing : new Direction[] {Direction.EAST, Direction.NORTH}) {
            var state = AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            if (((KineticBlock) state.getBlock()).getRotationAxis(state) != Direction.Axis.X) continue;
            plant.put(PRESS, state);
            break;
        }
        PlaytestPlant.require(level.getBlockState(PRESS).is(AllBlocks.MECHANICAL_PRESS.get()), "The press turns on the X axis");
        plant.motor(PRESS.west(), Direction.EAST, PlaytestPlant.RPM);
        plant.support(PRESS.west());
        // The belt carries the bales east through the fans' blast, then up a ramp on an embankment to the chute over the gasifier roof.
        plant.put(BELT, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        plant.put(BELT_END, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        BeltConnectorItem.createBelts(level, BELT, BELT_END);
        plant.motor(BELT_END.north(), Direction.SOUTH, BELT_RPM);
        plant.DRIVES.add(new BlockPos[] {BELT_END, BELT_END.north()});
        BELTS.add(BELT);
        for (int x = BELT.getX() + 1; x < BELT_END.getX(); x++) {
            BlockPos fan = BELT.atY(Y).offset(x - BELT.getX(), 0, 2);
            plant.put(fan, AllBlocks.ENCASED_FAN.getDefaultState().setValue(BlockStateProperties.FACING, Direction.NORTH));
            plant.burner(fan.north(), BlazeBurnerBlock.HeatLevel.KINDLED);
            plant.motor(fan.south(), Direction.NORTH);
        }
        plant.put(RAMP_START, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        plant.put(RAMP_END, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        BeltConnectorItem.createBelts(level, RAMP_START, RAMP_END);
        plant.motor(RAMP_START.south(), Direction.NORTH, RAMP_RPM);
        plant.DRIVES.add(new BlockPos[] {RAMP_START, RAMP_START.south()});
        BELTS.add(RAMP_START);
        for (int k = 1; k <= 7; k++) plant.support(RAMP_START.offset(k, k, 0));
        plant.put(RAMP_END.east(), AllBlocks.CHUTE.getDefaultState());
        plant.sign(at(PSI_X, 0, FIELD_Z + 7), "穀物の受け渡し・梱包（干し草）");
        plant.sign(at(5, 0, FIELD_Z + 8), "干し草→木炭（ファン）");
    }

    private static void filter(BlockPos pos, Item item) {
        ((SmartBlockEntity) level.getBlockEntity(pos)).getBehaviour(FilteringBehaviour.TYPE).setFilter(new ItemStack(item));
    }

    // ---- the fuel line ----

    private static void fuelLine() {
        gasifier();
        steam();
        gasTrain();
        syngasSplit();
        synthesis();
        crude();
        plant.pumpRoutes(List.of());
        plant.requireIsolated();
        plant.sign(at(PSI_X + 3, 0, FIELD_Z + 7), "原木の代わりに干し草");
        plant.sign(GASIFIER.offset(-2, -1, 4), "ガス化炉");
        plant.sign(BOILER.offset(-2, -1, 3), "ボイラー（蒸気）");
        plant.sign(COOLER.offset(0, 0, 8), "冷却器");
        plant.sign(WASHER.offset(-3, 0, 6), "洗浄塔（苛性ソーダ）");
        plant.sign(SPLITTER.offset(1, 0, 3), "合成ガス（CO・H2混合気体）の分留");
        plant.sign(CO_CYLINDER.offset(0, -1, 3), "CO圧縮機");
        plant.sign(H2_CYLINDER.offset(0, -1, 3), "H2圧縮機");
        plant.sign(FT.offset(-2, -2, 6), "FT反応塔");
        plant.sign(CRUDE.offset(-1, 0, 6), "合成原油分留");
        plant.sign(at(-7, 0, 87), "ディーゼルエンジン");
    }

    private static GasifierBlockEntity gasifierEntity() { return (GasifierBlockEntity) level.getBlockEntity(GASIFIER); }

    private static void gasifier() {
        for (int y = 0; y < 6; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            plant.put(GASIFIER.offset(x, y, z), CEGasifier.GASIFIER.get().defaultBlockState());
        plant.burner(GASIFIER.below(), BlazeBurnerBlock.HeatLevel.KINDLED);
        PlaytestPlant.require(gasifierEntity().rebuild(), "The gasifier forms");
    }

    /** A 2x2 Create tank on four burners is the boiler; its roof gives steam to the gasifier's south inlet. */
    private static void steam() {
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            plant.put(BOILER.offset(x, 0, z), AllBlocks.FLUID_TANK.getDefaultState());
            plant.burner(BOILER.offset(x, -1, z), BlazeBurnerBlock.HeatLevel.KINDLED);
        }
        com.simibubi.create.api.connectivity.ConnectivityHandler.formMulti((FluidTankBlockEntity) level.getBlockEntity(BOILER));
        plant.put(WATER, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        line(Direction.WEST, WATER.west(), List.of(at(21, 0, 73), at(21, 1, 73)), Direction.WEST);
        line(Direction.UP, BOILER.above(), List.of(at(19, 2, 72), at(19, 0, 72), at(19, 0, 70), at(19, 1, 70)), Direction.NORTH);
    }

    /** The wet syngas leaves the gasifier roof, is cooled in a water-cooled exchanger, and washed with caustic soda in an absorption tower. */
    private static void gasTrain() {
        BlockPos outlet = GASIFIER.offset(0, 5, -1).above();
        line(Direction.UP, outlet, List.of(at(23, 7, 67), at(23, 0, 67), at(23, 0, 68), COOLER.west()), Direction.EAST);
        var cooler = ThermalControlGameTests.build(level, COOLER, Direction.NORTH, 3);
        PlaytestPlant.require(cooler.members().size() == 3 && cooler.members().contains(COOLER.east(2)), "The cooler's tubes run east: " + cooler.members());
        BlockPos coolant = COOLER.offset(2, 0, 4), drain = COOLER.offset(0, 0, 4);
        plant.put(coolant, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        line(Direction.NORTH, coolant.north(), List.of(at(29, 0, 69), at(29, 1, 69), at(29, 1, 68)), Direction.DOWN);
        plant.put(drain, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        line(Direction.UP, COOLER.above(), List.of(at(27, 1, 69), at(27, 0, 69), drain.north()), Direction.SOUTH);
        AbsorptionTowerGameTests.tower(level, WASHER, 4, Direction.SOUTH);
        BlockPos in = WASHER.offset(0, 1, 2), top = WASHER.offset(0, 3, 2), wash = WASHER.offset(0, 0, 2);
        line(Direction.EAST, COOLER.east(3), List.of(at(33, 0, 68), at(33, 0, 70), at(36, 0, 70), at(36, 1, 70), in), Direction.NORTH);
        var water = line(Direction.SOUTH, wash, List.of(wash.east(2)), Direction.EAST);
        plant.store(water.getLast(), Direction.EAST, "洗浄塔の排水", PlaytestPlant.Kind.ANY);
        // The caustic soda comes from a creative tank and runs over the tower's roof into its top storey.
        plant.put(CAUSTIC, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        line(Direction.WEST, CAUSTIC.west(), List.of(at(41, 5, 68), at(37, 5, 68), at(37, 4, 68)), Direction.DOWN);
    }

    private static final BlockPos CAUSTIC = at(42, 0, 68);
    private static List<BlockPos> upperLine, lowerLine;

    /** The washed gas to the splitter column; its two cuts each to a reciprocating compressor. */
    private static void syngasSplit() {
        var column = plant.column(SPLITTER, SyngasTrain.SPLIT);
        BlockPos top = WASHER.offset(0, 3, 2), inlet = plant.inlet(column, SyngasTrain.SPLIT);
        line(Direction.SOUTH, top, List.of(at(37, 3, 72), at(37, 0, 72), at(37, 0, 80), at(inlet.getX(), 0, 80), inlet), Direction.WEST);
        var cuts = new ArrayList<>(plant.cuts(column, SyngasTrain.SPLIT));
        cuts.sort((a, b) -> b.pipe().getY() - a.pipe().getY());
        PlaytestPlant.require(cuts.getFirst().fluid().isSame(net.createplant.registry.CEFluids.HYDROGEN_GAS.get()), "The upper cut is the hydrogen: " + cuts);
        plant.reciprocating(CO_CYLINDER);
        plant.reciprocating(H2_CYLINDER);
        for (var cylinder : List.of(CO_CYLINDER, H2_CYLINDER)) {
            var engine = level.getBlockState(cylinder.east());
            BlockPos shaft = ReciprocatingCompressorBlock.shaftPos(engine, cylinder.east());
            plant.support(shaft);
            plant.support(shaft.north());
        }
        line(Direction.NORTH, cuts.get(0).pipe(), List.of(at(34, 1, 74), at(34, 0, 74), at(24, 0, 74), at(24, 2, 74), H2_CYLINDER.above()), Direction.DOWN);
        line(Direction.NORTH, cuts.get(1).pipe(), List.of(at(24, 0, 79), at(24, 0, 80), at(24, 2, 80), CO_CYLINDER.above()), Direction.DOWN);
    }

    /** The compressed gases into the iron Fischer-Tropsch tower, which stands on a plinth over its burners and gives its crude from under its centre. */
    private static void synthesis() {
        var ft = ReactionTowerGameTests.tower(level, FT, 3, ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) ft.insert(CEItems.IRON_FT_CATALYST_CORE.toStack());
        BlockPos centre = ft.getBlockPos();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (x == 0 && z == 0) continue;
            if (x != -1 || z != 0) plant.put(centre.offset(x, -2, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
            plant.put(centre.offset(x, -1, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
        }
        plant.burner(centre.offset(-1, -1, -1), BlazeBurnerBlock.HeatLevel.KINDLED);
        plant.burner(centre.offset(1, -1, 1), BlazeBurnerBlock.HeatLevel.KINDLED);
        BlockPos coInlet = centre.west(2), h2Inlet = centre.south(2);
        line(Direction.DOWN, H2_CYLINDER.below(), List.of(at(13, 0, 76), at(13, 0, 80), at(11, 0, 80), at(11, 0, 79), h2Inlet), Direction.NORTH);
        line(Direction.DOWN, CO_CYLINDER.below(), List.of(at(9, 0, 82), at(9, 0, 79), at(9, 2, 79), coInlet), Direction.EAST);
        BlockPos offgas = centre.offset(2, 2, 0);
        var off = line(Direction.EAST, offgas, List.of(at(17, 4, 77), at(17, 0, 77)), Direction.SOUTH);
        plant.store(off.getLast(), Direction.SOUTH, "FTオフガス", true);
        BlockPos under = centre.below();
        line(Direction.DOWN, under, List.of(at(11, 0, 77), at(8, 0, 77), at(8, 0, 92), at(5, 0, 92), at(5, 0, 90), at(5, 2, 90)), Direction.WEST);
    }

    /** The second column cuts the crude; the diesel goes on to the engine and the other cuts to stores, each on its own lane from the column's north face. */
    private static void crude() {
        var column = plant.column(CRUDE, "distill_synthetic_crude");
        PlaytestPlant.require(plant.inlet(column, "distill_synthetic_crude").equals(at(5, 2, 90)), "The crude enters the column's east face");
        var cuts = new ArrayList<>(plant.cuts(column, "distill_synthetic_crude"));
        cuts.sort((a, b) -> b.pipe().getY() - a.pipe().getY());
        for (var cut : cuts) {
            BlockPos at = cut.pipe();
            int layer = at.getY() - Y;
            String id = BuiltInRegistries.FLUID.getKey(cut.fluid()).getPath();
            if (cut.fluid().isSame(CEProcessFluids.LOW_SULFUR_DIESEL.get())) {
                BlockPos fuel = ENGINE.below();
                line(Direction.NORTH, at, List.of(at(4, layer, 84), at(-2, layer, 84), at(-2, 0, 84), fuel), Direction.UP);
                REPORT.put("dieselCut", at.toShortString());
                continue;
            }
            List<BlockPos> lane = switch (layer) {
                case 4 -> List.of(at(0, 4, 89), at(0, 0, 89), at(0, 0, 86));
                case 3 -> List.of(at(2, 3, 89), at(2, 0, 89), at(2, 0, 86));
                case 2 -> List.of(at(6, 2, 89), at(6, 0, 89), at(6, 0, 86));
                default -> List.of(at(4, 0, 80));
            };
            var cells = line(Direction.NORTH, at, lane, layer == 0 ? Direction.EAST : Direction.NORTH);
            plant.store(cells.getLast(), layer == 0 ? Direction.EAST : Direction.NORTH, label(id), cut.fluid().isSame(CEProcessFluids.FT_OFFGAS.get()));
        }
        engine();
    }

    private static final BlockPos ENGINE = at(-8, 1, 84);

    private static void engine() {
        plant.put(ENGINE, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("createdieselgenerators", "diesel_engine")).defaultBlockState()
            .setValue(BlockStateProperties.FACING, Direction.WEST));
        plant.put(ENGINE.west(), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        plant.put(ENGINE.west(2), AllBlocks.SPEEDOMETER.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)
            .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
        plant.put(ENGINE.west(3), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        plant.put(ENGINE.west(4), AllBlocks.ENCASED_FAN.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST));
        for (int i = 1; i <= 4; i++) plant.support(ENGINE.west(i));
    }

    private static String label(String id) {
        return switch (id) {
            case "ft_offgas" -> "軽質ガス";
            case "synthetic_naphtha" -> "合成ナフサ";
            case "kerosene" -> "ケロシン";
            case "molten_paraffin" -> "溶融パラフィン";
            default -> id;
        };
    }

    private static List<BlockPos> line(Direction from, BlockPos first, List<BlockPos> waypoints, Direction into) {
        var cells = plant.route(from, first, waypoints, into);
        REPORT.put("line " + first.toShortString(), cells.size() + " pipes");
        return cells;
    }

    // ---- running and checking ----

    /** Whether the drive at {@code pos} turns backwards: the belts must carry east, every fan and pump toward its front. */
    private static boolean wrongWay(BlockPos pos, float speed) {
        if (level.getBlockState(pos).getBlock() instanceof com.simibubi.create.content.kinetics.belt.BeltBlock)
            return BeltHelper.getSegmentBE(level, pos) instanceof BeltBlockEntity belt && belt.getMovementFacing() != Direction.EAST;
        return speed < 0;
    }

    /** The water on, the gasifier lit, as a player starting the plant would. */
    private static void start() {
        plant.supply(WATER, new FluidStack(Fluids.WATER, 1_000));
        plant.supply(COOLER.offset(2, 0, 4), new FluidStack(Fluids.WATER, 1_000));
        plant.supply(CAUSTIC, new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 1_000));
        gasifierEntity().rebuild();
    }

    /** The pulse timer starts a round of the piston every {@link #ROUND_TICKS} ticks once the drive is up to speed. */
    private static void startRounds() {
        plant.put(TIMER, AllBlocks.PULSE_TIMER.getDefaultState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        ((SmartBlockEntity) level.getBlockEntity(TIMER)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(ROUND_TICKS);
    }

    private static int items(BlockPos pos, Item item) {
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        int total = 0;
        if (handler != null) for (int slot = 0; slot < handler.getSlots(); slot++) if (handler.getStackInSlot(slot).is(item)) total += handler.getStackInSlot(slot).getCount();
        return total;
    }

    private static String beltState() {
        var state = new ArrayList<String>();
        for (BlockPos start : BELTS) if (BeltHelper.getSegmentBE(level, start) instanceof BeltBlockEntity segment) state.add(segment.getSpeed() + " " + segment.getMovementFacing());
        return state.toString();
    }

    private static int onBelts(Item item) {
        int total = 0;
        for (BlockPos start : BELTS) {
            if (!(BeltHelper.getSegmentBE(level, start) instanceof BeltBlockEntity segment) || segment.getControllerBE() == null) continue;
            for (var carried : segment.getControllerBE().getInventory().getTransportedItems()) if (carried.stack.is(item)) total += carried.stack.getCount();
        }
        return total;
    }

    private static void farm() {
        var piston = (LinearActuatorBlockEntity) level.getBlockEntity(PISTON);
        float offset = piston.offset;
        if (piston.running) mark("pistonRunning", true);
        if (piston.running) {
            lowestOffset = Math.min(lowestOffset, offset);
            highestOffset = Math.max(highestOffset, offset);
        }
        if (!wentNorth && piston.running && offset <= 1) {
            wentNorth = true;
            REPORT.put("harvestStrokeBlocks", Math.round(STROKE - lowestOffset));
            REPORT.put("matureWheatAfterStroke", wheat(7));
            REPORT.put("wheatHarvested", matureAtStart - wheat(7));
            mark("harvesterAtNorthEnd", true);
        }
        if (wentNorth && !backHome && offset >= STROKE - 1) {
            backHome = true;
            mark("harvesterBackHome", true);
        }
        int seeds = items(SEED_CHEST, Items.WHEAT_SEEDS), wheat = items(BASIN, Items.WHEAT), hay = items(BASIN, Items.HAY_BLOCK) + onBelts(Items.HAY_BLOCK);
        PEAK.merge("wheatInBasin", wheat, Math::max);
        PEAK.merge("hayBales", hay, Math::max);
        PEAK.merge("charcoalOnBelt", onBelts(Items.CHARCOAL), Math::max);
        PEAK.merge("seedsInChest", seeds, Math::max);
        mark("wheatInBasin", wheat > 0);
        mark("seedsInChest", seeds > 0);
        mark("hayBale", hay > 0);
        mark("charcoalOnBelt", onBelts(Items.CHARCOAL) > 0);
        if (serverTicks % 200 == 0) LOG.info("WHEAT FUEL tick {} piston offset {} running {} speed {} problem {} gearshift {} {} timer {} mature {} young {} seeds {} wheat {} hay {} charcoal {} belts {}", serverTicks, offset,
            piston.running, piston.getSpeed(), ((com.simibubi.create.content.contraptions.IDisplayAssemblyExceptions) piston).getLastAssemblyException(), level.getBlockState(GEARSHIFT),
            ((KineticBlockEntity) level.getBlockEntity(GEARSHIFT)).getSpeed(), level.getBlockState(TIMER), wheat(7), wheat(0), seeds, wheat, hay, onBelts(Items.CHARCOAL), beltState());
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        try {
            serverTicks++;
            if (serverTicks == 5 || serverTicks == 40 || serverTicks == 100) plant.correctDrives(WheatFuelPlaytestWorld::wrongWay);
            if (serverTicks == 20) start();
            if (serverTicks == 60) startRounds();
            if (serverTicks < 20) return;
            farm();
            PlaytestPlant.require(serverTicks < TIMEOUT, "The line stalled: " + REPORT + " " + PEAK);
            var gasifier = gasifierEntity();
            var ft = (ReactionTowerBlockEntity) level.getBlockEntity(FT.offset(1, 0, 1));
            PlaytestPlant.require(gasifier != null && ft != null, "The generated world was left before the checks finished");
            mark("charcoalInGasifier", gasifier.itemCount(0) > 0);
            mark("steamInGasifier", !gasifier.fluid(1).isEmpty());
            mark("waterGasMade", !gasifier.fluid(2).isEmpty());
            int co = plant.amount(CO_CYLINDER, Direction.DOWN, null), h2 = plant.amount(H2_CYLINDER, Direction.DOWN, null);
            mark("monoxideCompressed", co > 0);
            mark("hydrogenCompressed", h2 > 0);
            int crude = 0;
            for (int i = 0; i < 4; i++) if (ft.tank(i).getFluid().isSame(CEProcessFluids.SYNTHETIC_CRUDE_OIL.get())) crude += ft.tank(i).getAmount();
            mark("crudeMade", crude > 0 || REPORT.containsKey("dieselAtEngine"));
            float speed = level.getBlockEntity(ENGINE.west()) instanceof KineticBlockEntity shaft ? Math.abs(shaft.getSpeed()) : 0;
            int fuel = plant.amount(ENGINE, Direction.DOWN, null);
            mark("dieselAtEngine", fuel > 0);
            if (speed > 0) {
                mark("engineTurning", true);
                engineTicks++;
            }
            if (serverTicks % 400 == 0) {
                plant.logLines(LOG, "WHEAT FUEL");
                LOG.info("WHEAT FUEL tick {} gasifier={} coal={} steam={} gas={} ft={} crude={} CO'={} H2'={} engineFuel={} rpm={}", serverTicks, gasifier.status(),
                    gasifier.itemCount(0), gasifier.fluid(1).getAmount(), gasifier.fluid(2).getAmount(), ft.status(), crude, co, h2, fuel, speed);
            }
            // The gasifier works in batches, so the diesel and the engine come in runs: count the ticks the plant's diesel has turned the engine.
            if (engineTicks < ENGINE_TICKS) return;
            plant.requireNoWear();
            plant.requireIsolated();
            level.getServer().tickRateManager().setTickRate(20);
            REPORT.put("ticks", serverTicks);
            REPORT.put("engineTurningTicks", engineTicks);
            REPORT.put("engineRpm", speed);
            REPORT.put("engineFuelMb", fuel);
            REPORT.put("gasifierStatus", gasifier.status());
            REPORT.put("towerStatus", ft.status());
            REPORT.put("matureWheatNow", wheat(7));
            REPORT.put("growingWheatNow", wheat(-1));
            REPORT.put("peaks", new LinkedHashMap<>(PEAK));
            REPORT.put("linesChecked", plant.LINES.size());
            REPORT.put("pumps", plant.PUMPS.size());
            done = true;
        } catch (RuntimeException error) {
            LOG.error("WHEAT FUEL tick failed", error);
            failure = error.getMessage();
        }
    }

    private static void mark(String key, boolean reached) {
        if (reached && !REPORT.containsKey(key + "At")) {
            REPORT.put(key + "At", serverTicks);
            LOG.info("WHEAT FUEL {} at tick {}", key, serverTicks);
        }
    }

    /** Fails if a block of the plant is not joined to the floor, and reports what the plant covers on the floor. */
    private static void check() {
        var box = new net.minecraft.world.phys.AABB(-16, Y, -4, 52, Y + 32, 110);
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
        while (!queue.isEmpty()) {
            BlockPos here = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = here.relative(side);
                if (box.contains(next.getX() + .5, next.getY() + .5, next.getZ() + .5) && !level.getBlockState(next).isAir() && seen.add(next)) queue.add(next);
            }
        }
        var loose = new ArrayList<String>();
        for (int x = (int) box.minX; x < box.maxX; x++) for (int y = (int) box.minY; y < box.maxY; y++) for (int z = (int) box.minZ; z < box.maxZ; z++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getBlockState(pos).isAir() && !seen.contains(pos) && loose.size() < 12) loose.add(pos.toShortString() + " " + level.getBlockState(pos).getBlock());
        }
        int unsupported = total - seen.size();
        REPORT.put("blocks", total);
        REPORT.put("unsupportedBlocks", unsupported);
        REPORT.put("footprint", (maxX - minX + 1) + "x" + (maxZ - minZ + 1) + " (x " + minX + ".." + maxX + ", z " + minZ + ".." + maxZ + ")");
        REPORT.put("height", top - Y + 1);
        PlaytestPlant.require(unsupported == 0, unsupported + " blocks of the plant are not joined to the floor, such as " + loose);
    }
}
