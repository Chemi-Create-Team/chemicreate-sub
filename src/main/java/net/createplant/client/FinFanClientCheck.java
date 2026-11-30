package net.createplant.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createplant.block.CoolingFanShroudBlock;
import net.createplant.block.entity.RadiatorBlockEntity;
import net.createplant.registry.CEProcessBlocks;
import net.createplant.thermal.FluidForm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** Integrated-world exterior, sight-glass and interior views of a working four-fan bank. */
final class FinFanClientCheck {
    // Eye position relative to the west end, yaw, pitch and vertical field of view.
    private static final float[][] VIEWS = {{-7,7,-9,-54,20,43}, {6,12,12,180,42,42}, {-3,3.3f,-5,-53,12,54},
        {15.3f,6.4f,10.5f,137,18.5f,42}, {4.4f,1.54f,-1.27f,-14.3f,5.6f,70}, {.29f,1.78f,.5f,-90,-14.7f,86},
        {1.5f,-1.15f,-3.5f,0,-10,50}};
    private static BlockPos origin;
    private static int view;
    private static int ticks;
    private static int fov;

    private FinFanClientCheck() { }

    static void start(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        mc.setScreen(null);
        fov = mc.options.fov().get();
        origin = new BlockPos(0, mc.player.blockPosition().getY() + 2, 6);
        mc.getSingleplayerServer().execute(() -> {
            var level = mc.getSingleplayerServer().overworld();
            mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()).setGameMode(GameType.SPECTATOR);
            for (int x = 0; x < 12; x++) {
                for (int z = -1; z <= 1; z++) {
                    for (int y = 0; y < 3; y++)
                        level.setBlock(origin.offset(x, y, z), CEProcessBlocks.COOLER_RADIATOR.get().defaultBlockState(), 3);
                }
            }
            for (int hub = 1; hub < 12; hub += 3) {
                level.setBlock(origin.offset(hub, 3, 0), CEProcessBlocks.COOLING_FAN.get().defaultBlockState(), 3);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx != 0 || dz != 0)
                            level.setBlock(origin.offset(hub + dx, 3, dz), CoolingFanShroudBlock.around(CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState(), -dx, -dz), 3);
                    }
                }
            }
            var bank = (RadiatorBlockEntity) level.getBlockEntity(origin.east());
            bank.lazyTick();
            var sump = ((RadiatorBlockEntity) level.getBlockEntity(origin)).port(Direction.WEST);
            var process = ((RadiatorBlockEntity) level.getBlockEntity(origin.above())).port(Direction.WEST);
            if (bank.owner() == null || bank.owner().fanCount() != 4 || sump == null || process == null
                || sump.fill(new FluidStack(Fluids.WATER, 22000), FluidAction.EXECUTE) != 22000
                || process.fill(FluidForm.WARM_WATER.stack(16000), FluidAction.EXECUTE) != 16000)
                throw new IllegalStateException("Four wet radiator cells must form and accept water at their separate ports");
            for (int hub = 1; hub < 12; hub += 3) {
                var shaft = origin.east(hub).below();
                var motor = shaft.below();
                level.setBlockAndUpdate(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
                ((CreativeMotorBlockEntity) level.getBlockEntity(motor)).generatedSpeed.setValue(64);
                level.setBlockAndUpdate(shaft, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
            }
        });
        view = -1;
        ticks = 0;
    }

    /** Returns true once every view is captured. */
    static boolean tick(Minecraft mc) {
        ticks++;
        if (mc.screen != null)
            mc.setScreen(null);
        if (view < 0 && ticks >= 20 || view >= 0 && ticks == 45) {
            if (view >= 0)
                Screenshot.grab(mc.gameDirectory, "quality-fin-fan-" + view + ".png", mc.getMainRenderTarget(), message -> { });
            if (++view == VIEWS.length) {
                mc.options.hideGui = false;
                mc.options.fov().set(fov);
                return true;
            }
            float[] v = VIEWS[view];
            mc.options.hideGui = true;
            mc.options.fov().set((int) v[5]);
            mc.getSingleplayerServer().execute(() -> {
                var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                player.connection.teleport(origin.getX() + v[0], origin.getY() + v[1] - player.getEyeHeight(), origin.getZ() + v[2], v[3], v[4]);
            });
            ticks = 0;
        }
        if (view >= 0 && ticks >= 35) {
            float[] v = VIEWS[view];
            mc.player.setYRot(v[3]);
            mc.player.setXRot(v[4]);
            mc.player.yRotO = v[3];
            mc.player.xRotO = v[4];
        }
        return false;
    }
}
