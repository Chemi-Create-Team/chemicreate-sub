package net.createplant.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import net.createplant.registry.CEFluids;
import net.createplant.thermal.FluidForm;
import net.createplant.thermal.FluidThermal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Showcase of the centrifugal gas compressor and the expansion turbine placed side by side in a flat world with Create pipes, motors and tanks around them; the gas tanks are filled so they run.
 *  -Dcreateplant.turbomachineShots "x,y,z,lookX,lookY,lookZ;..." (absolute eye position and look-at point) saves screenshots/turbomachine-N.png, then quits. */
public final class TurbomachineShowcaseWorld {
    private static final String DEFAULT_SHOTS = "6,-54,-9,0.5,-58.5,0.5;-7,-50,9,0.5,-58,0.5;-4,-57,-4,0.5,-58.5,0.5;20,-54,-9,14.5,-58.5,0.5;7,-50,9,14.5,-58,0.5;10,-57,-4,14.5,-58.5,0.5";
    private static final String[] SHOTS = System.getProperty("createplant.turbomachineShots", DEFAULT_SHOTS).split(";");
    private static final int G = -60;
    private static int phase, ticks, shot;

    private TurbomachineShowcaseWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
            phase = 1;
            ticks = 0;
            mc.options.pauseOnLostFocus = false;
            mc.createWorldOpenFlows().createFreshLevel("createplant-turbomachine-" + System.currentTimeMillis(),
                new LevelSettings("Turbomachine showcase", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                    .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
        } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
            phase = 2;
            var server = mc.getSingleplayerServer();
            server.execute(() -> build(server.overworld()));
        }
        if (phase == 2 && shot < SHOTS.length) {
            shotTick(mc);
        }
    }

    private static int shotTicks;

    private static void shotTick(Minecraft mc) {
        if (++shotTicks == 1) {
            double[] v = java.util.Arrays.stream(SHOTS[shot].split(",")).mapToDouble(Double::parseDouble).toArray();
            double dx = v[3] - v[0], dy = v[4] - v[1], dz = v[5] - v[2];
            float yaw = (float) Math.toDegrees(-Math.atan2(dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            mc.options.hideGui = true;
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(server.overworld(), v[0], v[1] - 1.62, v[2], yaw, pitch);
            });
        } else if (shotTicks > 100) {
            Screenshot.grab(mc.gameDirectory, "turbomachine-" + shot + ".png", mc.getMainRenderTarget(), message -> { });
            shot++;
            shotTicks = 0;
            if (shot == SHOTS.length) mc.stop();
        }
    }

    private static void build(ServerLevel level) {
        machine(level, 0, false);
        machine(level, 14, true);
    }

    /** A compressor or expansion turbine facing north at {@code x}: a tank on a pipe at the eye, a pipe up from the discharge (turbine: inlet) to a tank, a shaft and a motor behind it. */
    private static void machine(ServerLevel level, int x, boolean expands) {
        BlockPos c = new BlockPos(x, G + 1, 0);
        net.createplant.block.CentrifugalTurbomachineBlock.place(level, c, Direction.NORTH, expands);
        for (int y = G + 3; y <= G + 5; y++) pipe(level, new BlockPos(x + 1, y, -1), Direction.UP, Direction.DOWN);
        pipe(level, new BlockPos(x + 1, G + 6, -1), Direction.DOWN, Direction.EAST);
        pipe(level, new BlockPos(x + 2, G + 6, -1), Direction.WEST, Direction.EAST);
        BlockPos high = new BlockPos(x + 3, G + 6, -1);
        level.setBlock(high, AllBlocks.FLUID_TANK.getDefaultState(), 3);
        for (int i = 2; i <= 5; i++) {
            pipe(level, new BlockPos(x, G + 1, -i), Direction.NORTH, Direction.SOUTH);
            level.setBlock(new BlockPos(x, G + 1, i), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z), 3);
        }
        BlockPos tank = new BlockPos(x, G + 1, -6);
        level.setBlock(tank, AllBlocks.FLUID_TANK.getDefaultState(), 3);
        BlockPos full = expands ? high : tank;
        if (level.getBlockEntity(full) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity be)
            be.getTankInventory().fill(expands ? FluidThermal.at(FluidForm.COMPRESSED_AIR.stack(4000), 300) : FluidThermal.at(new FluidStack(CEFluids.AIR_GAS.get(), 4000), 300), IFluidHandler.FluidAction.EXECUTE);
        BlockPos motor = new BlockPos(x, G + 1, 6);
        level.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.NORTH), 3);
        if (level.getBlockEntity(motor) instanceof com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity creative) creative.generatedSpeed.setValue(64);
    }

    private static void pipe(ServerLevel level, BlockPos pos, Direction a, Direction b) {
        BlockState state = AllBlocks.FLUID_PIPE.getDefaultState();
        for (Direction d : Direction.values()) state = state.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(d), d == a || d == b);
        level.setBlock(pos, state, 3);
    }
}
