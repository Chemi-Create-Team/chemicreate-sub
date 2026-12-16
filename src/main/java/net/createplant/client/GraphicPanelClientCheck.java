package net.createplant.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createplant.block.ProcessGraphicPanelBlock;
import net.createplant.block.entity.ProcessGraphicPanelBlockEntity;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.createplant.registry.CEHeating;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Opt-in (-Dcreateplant.graphicPanelCheck=true) screenshot of the process graphic panel: a driven plant (water tank, valve, pump, a raised second tank) along +X
 * and a 3x2 panel on a wall to its north, linked to it and photographed straight on.
 */
public final class GraphicPanelClientCheck {
    private static final BlockPos PANEL = new BlockPos(2, 1, -5);
    private static int phase, ticks;
    private static BlockPos origin;
    private static volatile boolean prepared;

    private GraphicPanelClientCheck() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (phase == 0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && mc.getOverlay() == null && ++ticks > 80) {
            phase = 1;
            ticks = 0;
            mc.createWorldOpenFlows().createFreshLevel("gp-check-" + System.currentTimeMillis(),
                new net.minecraft.world.level.LevelSettings("GP check", net.minecraft.world.level.GameType.CREATIVE, false,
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
        if (phase < 2 || mc.level == null || mc.player == null) return;
        if (phase == 2) {
            if (prepared && ++ticks > 60) {
                mc.getSingleplayerServer().execute(() -> {
                    var level = mc.getSingleplayerServer().overworld();
                    var controller = (ProcessGraphicPanelBlockEntity) level.getBlockEntity(origin.offset(PANEL));
                    int placed = controller.link(level, GlobalPos.of(level.dimension(), origin));
                    System.out.println("GP-CHECK placed " + placed + " w=" + controller.w + " h=" + controller.h + " edges=" + controller.edges.size());
                });
                phase = 3;
                ticks = 0;
            }
        } else if (phase == 3) {
            // Straight on, at the screen's height, facing north at the south-facing panel.
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            float yaw = 180, pitch = 0;
            if (ticks == 0) mc.getSingleplayerServer().execute(() -> {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.connection.teleport(origin.getX() + 3.5, origin.getY() + 2.0 - 1.62, origin.getZ() - 0.9, yaw, pitch);
            });
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yRotO = yaw;
            mc.player.xRotO = pitch;
            if (++ticks > 110) { grab(mc, "graphic_panel_front.png"); phase = 4; ticks = 0; }
        } else if (phase == 4 && ++ticks > 40) mc.stop();
    }

    private static void grab(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), message -> { }); }

    private static void prepare(Minecraft mc) {
        var level = mc.getSingleplayerServer().overworld();
        level.setDayTime(6000);
        for (int x = -4; x <= 14; x++) for (int z = -8; z <= 4; z++) {
            level.setBlock(origin.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 0; y < 6; y++) level.setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int x = 0; x <= 6; x++) for (int y = 0; y < 5; y++) level.setBlock(origin.offset(x, y, PANEL.getZ() - 1), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        // Tank A (water), pipes, valve, pipe, pump (driven from a cogwheel and a motor), pipe, a riser, tank B two blocks up.
        for (int y = 0; y < 3; y++) {
            level.setBlockAndUpdate(origin.offset(0, y, 0), AllBlocks.FLUID_TANK.get().defaultBlockState());
            level.setBlockAndUpdate(origin.offset(9, 2 + y, 0), AllBlocks.FLUID_TANK.get().defaultBlockState());
        }
        int[][] pipes = {{1, 0}, {2, 0}, {4, 0}, {6, 0}, {7, 0}, {7, 1}, {7, 2}, {8, 2}};
        for (int[] p : pipes) level.setBlockAndUpdate(origin.offset(p[0], p[1], 0), AllBlocks.FLUID_PIPE.get().defaultBlockState());
        level.setBlockAndUpdate(origin.offset(3, 0, 0), CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(origin.offset(5, 0, 0), AllBlocks.MECHANICAL_PUMP.get().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(origin.offset(5, 0, 1), AllBlocks.COGWHEEL.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        var motor = origin.offset(4, 0, 1);
        level.setBlockAndUpdate(motor, AllBlocks.CREATIVE_MOTOR.get().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        for (int[] p : pipes) {
            var pos = origin.offset(p[0], p[1], 0);
            level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), 3);
        }
        if (level.getBlockEntity(motor) instanceof CreativeMotorBlockEntity be) be.generatedSpeed.setValue(32);
        if (level.getBlockEntity(origin.offset(3, 0, 0)) instanceof SmartControlPipeBlockEntity valve) valve.setSetting(100);
        if (level.getBlockEntity(origin) instanceof FluidTankBlockEntity tank) tank.getControllerBE().getTankInventory().fill(new FluidStack(Fluids.WATER, 20000), IFluidHandler.FluidAction.EXECUTE);
        for (int x = 0; x < 3; x++) for (int y = 0; y < 2; y++)
            level.setBlockAndUpdate(origin.offset(PANEL).offset(x, y, 0), CEHeating.GRAPHIC_PANEL.get().defaultBlockState().setValue(ProcessGraphicPanelBlock.FACING, Direction.SOUTH));
        prepared = true;
    }
}
