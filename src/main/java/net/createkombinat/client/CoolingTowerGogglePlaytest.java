package net.createkombinat.client;

import com.simibubi.create.AllItems;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.StirredTankBlock;
import net.createkombinat.registry.CETransport;
import net.createkombinat.block.entity.RadiatorBlockEntity;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Opt-in smoke test of the actual Create goggles HUD on newly placed cooling towers. */
@EventBusSubscriber(modid = CreateKombinat.MOD_ID, value = Dist.CLIENT)
public final class CoolingTowerGogglePlaytest {
    private static final boolean ENABLED = Boolean.getBoolean("kombinat.coolingTowerGogglePlaytest");
    private static final Logger LOG = LoggerFactory.getLogger(CoolingTowerGogglePlaytest.class);
    private static final ResourceLocation GOGGLE_LAYER = ResourceLocation.fromNamespaceAndPath("create", "goggle_info");
    private static final List<BlockPos> POSITIONS = List.of(new BlockPos(0, -60, 0), new BlockPos(8, -60, 0));
    private static final int FRAME_COUNT = 30, LOOK_TICKS = 20, TIMEOUT = 1200;
    private static int phase, ticks, target, frames, lookTicks;
    private static volatile boolean placed;
    private static volatile RuntimeException failure;

    private CoolingTowerGogglePlaytest() { }

    private static Block tower(int index) {
        return index == 0 ? CEProcessBlocks.COOLER_RADIATOR.get() : CEProcessBlocks.OPEN_COOLING_RADIATOR.get();
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED || phase < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (failure != null) throw failure;
        if (++ticks > TIMEOUT) throw new IllegalStateException("Cooling tower goggles timed out in phase " + phase + ", target " + target + ", HUD frames " + frames);
        if (phase == 0 && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            phase = 1;ticks = 0;
            mc.options.pauseOnLostFocus = false;
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.createWorldOpenFlows().createFreshLevel("cooling-tower-goggles-" + System.currentTimeMillis(),
                new LevelSettings("Cooling tower goggles", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                    .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
        } else if (phase == 1 && mc.level != null && mc.player != null && mc.getOverlay() == null && ticks > 80) {
            phase = 2;ticks = 0;
            mc.setScreen(null);
            mc.getTutorial().setStep(TutorialSteps.NONE);
            mc.getToasts().clear();
            var server = mc.getSingleplayerServer();
            var playerId = mc.player.getUUID();
            server.execute(() -> {
                try {
                    var level = server.overworld();
                    var player = server.getPlayerList().getPlayer(playerId);
                    level.setDayTime(6000);
                    player.connection.teleport(.5, POSITIONS.getFirst().getY(), -3.5, 0, 16);
                    player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
                    for (int i = 0; i < POSITIONS.size(); i++) {
                        BlockPos pos = POSITIONS.get(i);
                        if (!level.isEmptyBlock(pos) || level.isEmptyBlock(pos.below()))
                            throw new IllegalStateException("Expected empty ground at " + pos);
                        ItemStack stack = new ItemStack(tower(i), 3);
                        if (!(stack.getItem() instanceof BlockItem item))
                            throw new IllegalStateException("Missing tower BlockItem: " + stack);
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                        for (int layer = 0; layer < 3; layer++) {
                            var at = pos.above(layer);
                            var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
                            if (!item.place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit)).consumesAction()
                                || !level.getBlockState(at).is(tower(i)) || !(level.getBlockEntity(at) instanceof RadiatorBlockEntity))
                                throw new IllegalStateException("Cooling tower layer placement failed at " + at);
                        }
                    }
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    placed = true;
                } catch (RuntimeException error) {
                    failure = error;
                }
            });
        } else if (phase == 2 && placed) {
            lookAt(mc);
        } else if (phase == 3) {
            if (!correctHit(mc)) {
                lookTicks = 0;
                frames = 0;
                return;
            }
            if (++lookTicks < LOOK_TICKS || frames < FRAME_COUNT) return;
            LOG.info("COOLING TOWER GOGGLE PASSED: {} at {}, {} HUD frames", tower(target), POSITIONS.get(target), frames);
            if (++target == POSITIONS.size()) {
                for (int i = 0; i < POSITIONS.size(); i++) checkShell(mc, tower(i), POSITIONS.get(i).above(6));
                for (var tank : List.of(CETransport.STIRRED_TANK.get(), CETransport.COVERED_STIRRED_TANK.get())) {
                    var panel = tank.defaultBlockState().setValue(StirredTankBlock.DRIVE, true).setValue(StirredTankBlock.LADDER, false)
                        .setValue(StirredTankBlock.SOUTH, false).setValue(StirredTankBlock.EAST, false).setValue(StirredTankBlock.WEST, false);
                    var quads = mc.getBlockRenderer().getBlockModel(panel).getQuads(panel, Direction.NORTH,
                        net.minecraft.util.RandomSource.create(42), net.neoforged.neoforge.client.model.data.ModelData.builder().with(StirredTankWindowModel.WINDOWS,
                            new StirredTankWindowModel.Profile(new StirredTankWindowModel.Shape(panel, 3, 1, 1, 0, 0, false), List.of())).build(), null);
                    if (quads.isEmpty() || quads.stream().anyMatch(q -> Math.abs(Float.intBitsToFloat(q.getVertices()[2]) - 2f / 16) > 1e-5f))
                        throw new IllegalStateException("Expected 2 px inset on " + tank);
                }
                phase = -1;
                LOG.info("COOLING TOWER GOGGLE PLAYTEST PASSED");
                mc.stop();
            } else lookAt(mc);
        }
    }

    private static void checkShell(Minecraft mc, Block tower, BlockPos pos) {
        var wall = tower.defaultBlockState().setValue(CoolerRadiatorBlock.SECTION, CoolerRadiatorBlock.Section.MIDDLE)
            .setValue(CoolerRadiatorBlock.CELL_X, 2).setValue(CoolerRadiatorBlock.FACING, Direction.NORTH);
        var model = mc.getBlockRenderer().getBlockModel(wall);
        var original = mc.level.getBlockState(pos.east());
        try {
            for (boolean joined : new boolean[]{false, true, false}) {
                mc.level.setBlock(pos.east(), joined ? wall.setValue(CoolerRadiatorBlock.CELL_X, 0) : original, Block.UPDATE_CLIENTS);
                var data = model.getModelData(mc.level, pos, wall, net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
                var quads = model.getQuads(wall, null, net.minecraft.util.RandomSource.create(42), data, null);
                if (joined && !quads.isEmpty()) throw new IllegalStateException("Shared louvers still rendered");
                if (joined) continue;
                float max = 0;
                for (var quad : quads) {
                    var vertices = quad.getVertices();
                    for (int i = 0; i < vertices.length; i += vertices.length / 4)
                        max = Math.max(max, Float.intBitsToFloat(vertices[i]) * 16);
                }
                if (max < 14.9f || max > 15.01f) throw new IllegalStateException("Unexpected outer louver extent " + max);
            }
        } finally {
            mc.level.setBlock(pos.east(), original, Block.UPDATE_CLIENTS);
        }
    }

    private static void lookAt(Minecraft mc) {
        phase = 3;ticks = 0;frames = 0;lookTicks = 0;
        BlockPos pos = POSITIONS.get(target);
        var server = mc.getSingleplayerServer();
        var playerId = mc.player.getUUID();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(playerId);
            player.connection.teleport(pos.getX() + .5, pos.getY(), pos.getZ() - 3.5, 0, 16);
        });
    }

    private static boolean correctHit(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.screen == null && mc.getOverlay() == null && !mc.options.hideGui
            && mc.player.getItemBySlot(EquipmentSlot.HEAD).is(AllItems.GOGGLES.get())
            && mc.hitResult instanceof BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
            && hit.getBlockPos().equals(POSITIONS.get(target).north()) && mc.level.getBlockState(hit.getBlockPos()).is(tower(target))
            && mc.level.getBlockEntity(hit.getBlockPos()) instanceof RadiatorBlockEntity;
    }

    @SubscribeEvent public static void render(RenderGuiLayerEvent.Post event) {
        if (ENABLED && phase == 3 && event.getName().equals(GOGGLE_LAYER) && correctHit(Minecraft.getInstance())) frames++;
    }
}
