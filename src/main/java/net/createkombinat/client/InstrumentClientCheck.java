package net.createkombinat.client;

import com.simibubi.create.AllBlocks;
import net.createkombinat.block.InstrumentPanelBlock;
import net.createkombinat.block.entity.InstrumentPanelBlockEntity;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.registry.CEHeating;
import net.createkombinat.registry.CETransport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in screenshots of the smart control pipes and instrument panels in a flat test world: valves on every axis at 0, 50 and 100 %, a row of joined floor panels and a wall panel. */
public final class InstrumentClientCheck {
    private static final int SETTLE_TICKS = 100, SHOT_TICKS = 30;
    private static final int[] OPENINGS = {0, 50, 100};
    private static final Direction.Axis[] AXES = {Direction.Axis.X, Direction.Axis.Z, Direction.Axis.Y};
    /** A camera: position relative to the origin, yaw and pitch, and whether the pilot lamps must be lit. */
    private record Shot(String name, double x, double y, double z, float yaw, float pitch, boolean lamps) {
        /** A camera at (x, y, z) looking at the point (tx, ty, tz). */
        static Shot look(String name, double x, double y, double z, double tx, double ty, double tz, boolean lamps) {
            double dx = tx - x, dz = tz - z;
            return new Shot(name, x, y, z, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) Math.toDegrees(-Math.atan2(ty - y, Math.hypot(dx, dz))), lamps);
        }
    }
    private static final Shot[] SHOTS = {
        new Shot("valves_x", 3.5, 1.8, -2.6, 0, 20, false), new Shot("valves_z", 3.5, 2.4, 1.3, 0, 25, false),
        new Shot("valves_y", 3.5, 2.4, 5.3, 0, 25, false), new Shot("valves_overview", 9, 5, -5, 150, 30, false),
        Shot.look("valve_x_front", 5, 1.7, -1.5, 3.5, .8, .5, false), Shot.look("valve_x_axis", -1.2, 1.4, .5, 3, .8, .5, false),
        Shot.look("valve_z_close", 5.2, 1.7, 2.3, 3.5, .8, 4.5, false), Shot.look("valve_y_close", 5.2, 1.7, 6.3, 3.5, .8, 8.5, false),
        Shot.look("valve_x_low", 3.5, 1.1, -1.4, 3.5, .8, .5, false),
        Shot.look("valve_compare", -6.5, 1.4, -4.8, -6.8, .9, -2.6, false), Shot.look("valve_compare_top", -6.5, 2.6, -4.3, -6.8, 1, -2.6, false),
        new Shot("panels_front", 13.5, 1.7, -1.6, 0, 6, true), Shot.look("panel_dial", 13.5, 1.5, 1.4, 13.5, 1, 4.2, true),
        new Shot("panels_side", 9.8, 1.4, 4.5, -90, 12, true), new Shot("panels_row", 16, 2.4, 0.4, 20, 25, true),
        Shot.look("wall_panel", 17.5, 1.55, 2.7, 17.5, 1.5, 4.5, true), Shot.look("wall_panel_side", 19.4, 1.5, 4.55, 17.5, 1.5, 4.88, true),
        Shot.look("wall_panel_oblique", 19.4, 1.9, 2.8, 17.6, 1.5, 4.8, true), Shot.look("panel_value_box", 13.5, 1.5, 1.8, 13.5, 1.5, 4.25, true),
        Shot.look("valve_value_box", 3.5, 2.2, -.9, 3.5, 1, .5, false),
        Shot.look("seam_front", -6, 1.6, -10.5, -6.5, .8, -6.5, false), Shot.look("seam_oblique", -9.8, 2.1, -9.6, -6.6, .8, -6.5, false),
        Shot.look("seam_top", -6.5, 3.4, -8.6, -6.5, .8, -6.5, false), Shot.look("seam_back", -7.8, 1.6, -3.2, -6.5, .8, -6.5, false),
        Shot.look("seam_z", 1.2, 1.9, -9.6, -1.5, .8, -6.5, false),
        Shot.look("valve_close", -5.9, 1.35, -8.4, -6.5, .85, -6.5, false), Shot.look("valve_close_side", -8.3, 1.5, -8.4, -6.5, .85, -6.5, false),
        Shot.look("valve_close_level", -6.9, .95, -8.2, -6.5, .95, -6.5, false), Shot.look("valve_gauges", -6.5, 1.25, -5.7, -6.86, 1.1, -6.4, false),
        Shot.look("valve_open_0", .4, 1.15, -1.1, .4, 1.05, .4, false), Shot.look("valve_open_50", 3.4, 1.15, -1.1, 3.4, 1.05, .4, false), Shot.look("valve_open_100", 6.4, 1.15, -1.1, 6.4, 1.05, .4, false),
        Shot.look("seam_level_left", -6.0, .5, -7.7, -6.0, .5, -6.5, false), Shot.look("seam_level_right", -7.0, .5, -7.7, -7.0, .5, -6.5, false),
        Shot.look("seam_down", -6.0, 2.0, -7.2, -6.0, .75, -6.5, false), Shot.look("seam_zoom_left", -6.3, 1.1, -8.3, -7, .6, -6.5, false), Shot.look("seam_zoom_right", -6.7, 1.1, -8.3, -6, .6, -6.5, false),
        Shot.look("transmitter_warmup", 20.5, 1.1, 6.5, 20.5, .6, 8.5, true), Shot.look("transmitter_warmup2", 20.5, 1.1, 6.5, 20.5, .6, 8.5, true), Shot.look("transmitter_warmup3", 20.5, 1.1, 6.5, 20.5, .6, 8.5, true), Shot.look("transmitter_front", 21.2, 1.4, 6.4, 20.5, 1.2, 8.5, true), Shot.look("transmitter_oblique", 22.2, 1.6, 6.2, 20.7, 1.2, 8.4, true),
        Shot.look("transmitter_close", 22.6, 1.3, 6.9, 22.5, 1.1, 8.5, true), Shot.look("transmitter_mounts", 22.5, 1.5, 5.6, 22.5, 1.1, 8.6, true)
    };

    private static int phase, ticks, shot, waiting;
    private static BlockPos origin;
    private static volatile boolean prepared;
    private static volatile String failure;

    private InstrumentClientCheck() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (failure != null) throw new IllegalStateException(failure);
        if (phase == 0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && mc.getOverlay() == null && ++ticks > 80) {
            phase = 1;
            ticks = 0;
            mc.createWorldOpenFlows().createFreshLevel("instrument-check-" + System.currentTimeMillis(),
                new net.minecraft.world.level.LevelSettings("Instrument check", net.minecraft.world.level.GameType.CREATIVE, false,
                    net.minecraft.world.Difficulty.PEACEFUL, true, new net.minecraft.world.level.GameRules(), net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                new net.minecraft.world.level.levelgen.WorldOptions(42L, false, false),
                access -> access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                    .getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
        }
        if (phase == 1 && mc.level != null && mc.player != null && mc.getOverlay() == null && ++ticks > 100) {
            phase = 2;
            ticks = 0;
            mc.options.pauseOnLostFocus = false;
            mc.options.hideGui = true;
            origin = new BlockPos(0, mc.player.blockPosition().getY() + 1, 0);
            mc.getSingleplayerServer().execute(() -> prepare(mc));
        }
        if (phase != 2 || !prepared || mc.level == null || mc.player == null) return;
        if (mc.screen != null) mc.setScreen(null);
        if (shot >= SHOTS.length) {
            if (++ticks > 40) mc.stop();
            return;
        }
        var view = SHOTS[shot];
        if (waiting == 0) {
            mc.getSingleplayerServer().execute(() -> {
                var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.connection.teleport(origin.getX() + view.x, origin.getY() + view.y - 1.62, origin.getZ() + view.z, view.yaw, view.pitch);
            });
        }
        mc.player.setYRot(view.yaw);
        mc.player.setXRot(view.pitch);
        mc.player.yRotO = view.yaw;
        mc.player.xRotO = view.pitch;
        if (++waiting < (shot == 0 ? SETTLE_TICKS : SHOT_TICKS)) return;
        if (view.lamps && mc.level.getGameTime() / 10 % 2 != 0) return;
        Screenshot.grab(mc.gameDirectory, "ingame_" + view.name + ".png", mc.getMainRenderTarget(), message -> { });
        shot++;
        waiting = 0;
        ticks = 0;
    }

    private static void prepare(Minecraft mc) {
        try {
            var level = mc.getSingleplayerServer().overworld();
            level.setDayTime(6000);
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, mc.getSingleplayerServer());
            for (int x = -8; x <= 24; x++) for (int z = -10; z <= 14; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int y = 0; y < 7; y++) level.setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (int row = 0; row < AXES.length; row++) for (int column = 0; column < OPENINGS.length; column++) {
                var pos = origin.offset(column * 3, 0, row * 4);
                level.setBlockAndUpdate(pos, CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, AXES[row]));
                if (level.getBlockEntity(pos) instanceof SmartControlPipeBlockEntity valve) valve.setSetting(OPENINGS[column]);
            }
            // Floor panels: LEVEL stable, TEMP adjusting, PRESS alarm; sv is stored in the mode's steps, pv in its units.
            panel(level, origin.offset(12, 0, 4), InstrumentPanelBlock.Attach.FLOOR, "LEVEL", 35, 62, 80, "STABLE");
            panel(level, origin.offset(13, 0, 4), InstrumentPanelBlock.Attach.FLOOR, "TEMP", 600, 410, 45, "ADJUSTING");
            panel(level, origin.offset(14, 0, 4), InstrumentPanelBlock.Attach.FLOOR, "PRESS", 100, 22, 0, "ALARM");
            for (int x = 15; x <= 19; x++) for (int y = 0; y <= 3; y++) level.setBlock(origin.offset(x, y, 5), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
            // Comparison: Create's fluid pipe, the valve and Create's smart fluid pipe in one line.
            level.setBlockAndUpdate(origin.offset(-8, 0, -3), AllBlocks.FLUID_PIPE.get().defaultBlockState());
            var compared = origin.offset(-7, 0, -3);
            level.setBlockAndUpdate(compared, CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            if (level.getBlockEntity(compared) instanceof SmartControlPipeBlockEntity valve) valve.setSetting(50);
            level.setBlockAndUpdate(origin.offset(-6, 0, -3), AllBlocks.SMART_FLUID_PIPE.get().defaultBlockState()
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR).setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
            // Seams: stainless pipes on both sides of a valve and Create's smart fluid pipe beside the run, and a valve on the Z axis between stainless pipes.
            for (int x = -8; x <= -5; x++) level.setBlockAndUpdate(origin.offset(x, 0, -7), x == -7 ? CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X) : stainless(Direction.Axis.X));
            level.setBlockAndUpdate(origin.offset(-4, 0, -7), AllBlocks.SMART_FLUID_PIPE.get().defaultBlockState()
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR).setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
            for (int z = -8; z <= -6; z++) level.setBlockAndUpdate(origin.offset(-2, 0, z), z == -7 ? CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z) : stainless(Direction.Axis.Z));
            if (level.getBlockEntity(origin.offset(-7, 0, -7)) instanceof SmartControlPipeBlockEntity valve) valve.setSetting(50);
            if (level.getBlockEntity(origin.offset(-2, 0, -7)) instanceof SmartControlPipeBlockEntity valve) valve.setSetting(100);
            panel(level, origin.offset(17, 1, 4), InstrumentPanelBlock.Attach.WALL, "RATIO", 70, 30, 100, "STABLE");
            // Field transmitters: a two-high tank with one on its wall (linked) and one on its top, a ceiling one under stone, a floor one and a wall one on stone (unlinked).
            level.setBlockAndUpdate(origin.offset(20, 0, 9), AllBlocks.FLUID_TANK.get().defaultBlockState());
            level.setBlockAndUpdate(origin.offset(20, 1, 9), AllBlocks.FLUID_TANK.get().defaultBlockState());
            level.setBlockAndUpdate(origin.offset(22, 0, 9), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(23, 1, 9), Blocks.STONE.defaultBlockState());
            transmitter(level, origin.offset(20, 0, 8), AttachFace.WALL, Direction.NORTH, true);
            transmitter(level, origin.offset(20, 2, 9), AttachFace.FLOOR, Direction.SOUTH, true);
            transmitter(level, origin.offset(22, 0, 8), AttachFace.WALL, Direction.NORTH, false);
            transmitter(level, origin.offset(23, 0, 9), AttachFace.CEILING, Direction.SOUTH, true);
            transmitter(level, origin.offset(24, 0, 9), AttachFace.FLOOR, Direction.SOUTH, false);
            prepared = true;
        } catch (RuntimeException exception) {
            failure = "Instrument check setup failed: " + exception;
        }
    }

    private static void transmitter(net.minecraft.server.level.ServerLevel level, BlockPos pos, AttachFace face, Direction facing, boolean linked) {
        level.setBlockAndUpdate(pos, CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, face)
            .setValue(HorizontalDirectionalBlock.FACING, facing).setValue(net.createkombinat.block.InstrumentLinkBlock.LINKED, linked));
    }

    private static BlockState stainless(Direction.Axis axis) {
        var state = CETransport.STAINLESS_PIPE.get().defaultBlockState();
        for (var side : Direction.values()) if (side.getAxis() == axis) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true);
        return state;
    }

    private static void panel(net.minecraft.server.level.ServerLevel level, BlockPos pos, InstrumentPanelBlock.Attach attach, String mode, int sv, float pv, int opening, String status) {
        level.setBlockAndUpdate(pos, CEHeating.INSTRUMENT_PANEL.get().defaultBlockState().setValue(InstrumentPanelBlock.ATTACH, attach).setValue(InstrumentPanelBlock.FACING, Direction.NORTH));
        if (!(level.getBlockEntity(pos) instanceof InstrumentPanelBlockEntity panel)) throw new IllegalStateException("No panel entity at " + pos);
        var tag = new CompoundTag();
        tag.putString("mode", mode);
        tag.putIntArray("sv", new int[] {sv, sv, sv, sv});
        tag.putFloat("pv", pv);
        tag.putFloat("opening", opening / 100f);
        tag.putString("status", status);
        panel.loadWithComponents(tag, level.registryAccess());
        panel.setChanged();
        panel.sendData();
    }
}
