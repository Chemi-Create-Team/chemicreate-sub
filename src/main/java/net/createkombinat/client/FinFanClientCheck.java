package net.createkombinat.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.block.CoolingFanShroudBlock;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.entity.RadiatorBlockEntity;
import net.createkombinat.registry.CEProcessBlocks;
import net.createkombinat.thermal.FluidForm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** Integrated-world views of adjacent wet towers: side by side they stay independent; steel wall to steel wall they form one row. */
final class FinFanClientCheck {
    // Eye position relative to the west end, yaw, pitch and vertical field of view.
    private static final float[][] VIEWS = {{-3.6f,5.7f,-7.8f,-36,22,43}, {5.7f,3.4f,6.7f,155,14,46},
        {3,12,.5f,0,90,38}, {.30f,1.6f,.4f,-88,-4,88}, {3.30f,1.6f,.4f,-88,-4,88},
        // Two closed towers steel wall to steel wall (one row) at x=8: front, east side, back.
        {5.5f,6,-9,-18,21,50}, {13,4,-1.5f,90,12,50}, {10.5f,6,5,157,20,50}};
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
            for (int[] at : new int[][]{{1, 0}, {4, 0}, {8, 3}, {8, 0}}) {
                int hub = at[0];
                boolean second = hub == 8 && at[1] == 0;
                var base = origin.east(hub).north(at[1]);
                var body = (hub != 4 ? CEProcessBlocks.COOLER_RADIATOR : CEProcessBlocks.OPEN_COOLING_RADIATOR)
                    .get().defaultBlockState().setValue(CoolerRadiatorBlock.FACING, Direction.NORTH);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int y = 0; y < 3; y++)
                            level.setBlockAndUpdate(base.offset(dx, y, dz), body);
                        var roof = dx == 0 && dz == 0 ? CEProcessBlocks.COOLING_FAN.get().defaultBlockState()
                            : CoolingFanShroudBlock.around(CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState(), -dx, -dz);
                        level.setBlockAndUpdate(base.offset(dx, 3, dz), roof);
                    }
                }
                var cell = (RadiatorBlockEntity) level.getBlockEntity(base);
                cell.lazyTick();
                var sump = ((RadiatorBlockEntity) level.getBlockEntity(base.north())).port(Direction.NORTH);
                var process = ((RadiatorBlockEntity) level.getBlockEntity(base.above(2).north())).port(Direction.NORTH);
                var outlet = ((RadiatorBlockEntity) level.getBlockEntity(base.south())).port(Direction.SOUTH);
                if (second) {
                    if (cell.owner() != cell || sump != null || process != null || outlet == null || cell.sumpCapacity() != 2 * RadiatorBlockEntity.SUMP_CAPACITY)
                        throw new IllegalStateException("The second tower of a row has no front ports and shares the sump");
                } else if (cell.owner() != cell || cell.fanCount() != 1 || (hub != 4) != (sump != null) || process == null || outlet == null
                    || sump != null && sump.fill(new FluidStack(Fluids.WATER, 22000), FluidAction.EXECUTE) != 22000
                    || process.fill(FluidForm.WARM_WATER.stack(16000), FluidAction.EXECUTE) != 16000)
                    throw new IllegalStateException("Each complete wet tower must accept its own makeup water and process fluid");
                var shaft = base.below();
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
        if (view >= VIEWS.length) return true; // the client may tick once more before it stops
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
