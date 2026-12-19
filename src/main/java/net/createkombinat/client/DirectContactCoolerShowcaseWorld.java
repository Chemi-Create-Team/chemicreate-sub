package net.createkombinat.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import net.createkombinat.block.DirectContactCoolerBlock;
import net.createkombinat.registry.CEProcessBlocks;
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

/** Showcase of the decorative direct contact cooler tower with Create pipes and tanks; -Dkombinat.coolerShots "x,y,z,lookX,lookY,lookZ;..." saves screenshots/cooler-N.png, then quits. */
public final class DirectContactCoolerShowcaseWorld {
    private static final String DEFAULT_SHOTS = "8,-49,-11,0.5,-55,-1;0.5,-52,-8,0.5,-54,0;0.5,-57,-8,0.5,-58.5,0";
    private static final String[] SHOTS = System.getProperty("kombinat.coolerShots", DEFAULT_SHOTS).split(";");
    private static final int G = -60;
    private static int phase, ticks, shot;

    private DirectContactCoolerShowcaseWorld() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
            phase = 1;
            ticks = 0;
            mc.options.pauseOnLostFocus = false;
            mc.createWorldOpenFlows().createFreshLevel("kombinat-cooler-" + System.currentTimeMillis(),
                new LevelSettings("Cooler showcase", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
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
            Screenshot.grab(mc.gameDirectory, "cooler-" + shot + ".png", mc.getMainRenderTarget(), message -> { });
            shot++;
            shotTicks = 0;
            if (shot == SHOTS.length) mc.stop();
        }
    }

    private static void build(ServerLevel level) {
        DirectContactCoolerBlock.Section[] sections = {DirectContactCoolerBlock.Section.BOTTOM, DirectContactCoolerBlock.Section.INLET, DirectContactCoolerBlock.Section.MIDDLE,
            DirectContactCoolerBlock.Section.MIDDLE, DirectContactCoolerBlock.Section.MIDDLE, DirectContactCoolerBlock.Section.TOP};
        for (int i = 0; i < sections.length; i++)
            level.setBlock(new BlockPos(0, G + 1 + i, 0), CEProcessBlocks.DIRECT_CONTACT_COOLER.get().defaultBlockState()
                .setValue(DirectContactCoolerBlock.FACING, Direction.NORTH).setValue(DirectContactCoolerBlock.SECTION, sections[i]), 3);
        // ports on the north face (cell z -1): hot water out (bottom), gas in (inlet), cooling water in (top); pipes at z -2..-4, tank at z -5
        for (int y : new int[] {G + 1, G + 2, G + 6}) {
            for (int z = -2; z >= -4; z--) pipe(level, new BlockPos(0, y, z), Direction.NORTH, Direction.SOUTH);
            level.setBlock(new BlockPos(0, y, -5), AllBlocks.FLUID_TANK.getDefaultState(), 3);
        }
        // gas outlet: up from the top section, then north to a tank
        pipe(level, new BlockPos(0, G + 7, 0), Direction.UP, Direction.DOWN);
        pipe(level, new BlockPos(0, G + 8, 0), Direction.UP, Direction.DOWN);
        pipe(level, new BlockPos(0, G + 9, 0), Direction.DOWN, Direction.NORTH);
        pipe(level, new BlockPos(0, G + 9, -1), Direction.SOUTH, Direction.NORTH);
        pipe(level, new BlockPos(0, G + 9, -2), Direction.SOUTH, Direction.NORTH);
        level.setBlock(new BlockPos(0, G + 9, -3), AllBlocks.FLUID_TANK.getDefaultState(), 3);
        for (int i = 0; i < 4; i++) level.setBlock(new BlockPos(-12, G + 1 + i, 0), net.createkombinat.registry.CEAirSeparation.PLATE_FIN_HEAT_EXCHANGER.get().defaultBlockState()
            .setValue(net.createkombinat.block.PlateFinHeatExchangerBlock.FACING, Direction.NORTH), 3);
        net.createkombinat.block.MolecularSieveAdsorberBlock.place(level, new BlockPos(-6, G + 2, 0), Direction.NORTH);
        // A three-cell stainless boiler over burners at x 5..7 with smart boiler controllers on its roof and north side, steam piped up.
        var boiler = net.createkombinat.registry.CETransport.STAINLESS_BOILER.get().defaultBlockState().setValue(net.createkombinat.block.HorizontalFluidTankBlock.AXIS, Direction.Axis.X);
        for (int x = 5; x <= 7; x++) {
            level.setBlock(new BlockPos(x, G + 1, 0), AllBlocks.BLAZE_BURNER.getDefaultState(), 3);
            level.setBlock(new BlockPos(x, G + 2, 0), boiler, 3);
        }
        var controller = net.createkombinat.registry.CEPressure.BOILER_CONTROLLER.get().defaultBlockState();
        level.setBlock(new BlockPos(6, G + 3, 0), controller.setValue(net.createkombinat.block.SmartBoilerControllerBlock.FACING, Direction.UP), 3);
        level.setBlock(new BlockPos(5, G + 2, -1), controller.setValue(net.createkombinat.block.SmartBoilerControllerBlock.FACING, Direction.NORTH), 3);
        pipe(level, new BlockPos(6, G + 4, 0), Direction.UP, Direction.DOWN);
        pipe(level, new BlockPos(5, G + 2, -2), Direction.NORTH, Direction.SOUTH);
    }

    private static void pipe(ServerLevel level, BlockPos pos, Direction a, Direction b) {
        BlockState state = AllBlocks.FLUID_PIPE.getDefaultState();
        for (Direction d : Direction.values()) state = state.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(d), d == a || d == b);
        level.setBlock(pos, state, 3);
    }
}
