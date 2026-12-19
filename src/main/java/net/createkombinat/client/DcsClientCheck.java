package net.createkombinat.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.block.DcsTerminalBlock;
import net.createkombinat.block.InstrumentLinkBlock;
import net.createkombinat.block.entity.DcsTerminalBlockEntity;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.dcs.PlantNetworkSavedData;
import net.createkombinat.registry.CEHeating;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Opt-in (-Dkombinat.dcsClientCheck=true) screenshots of the DCS: a flat world with a water tank, pipes, a smart control pipe at 50 %, a pump and a second tank,
 * a transmitter on each, and a terminal; then the terminal face, the open P&amp;ID screen, and the screen with the valve selected.
 */
public final class DcsClientCheck {
    private static final BlockPos TERMINAL = new BlockPos(6, 0, 0);
    private static int phase, ticks;
    private static BlockPos origin;
    private static volatile boolean prepared;
    private static PidControlScreen screen;

    private DcsClientCheck() { }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (phase == 0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && mc.getOverlay() == null && ++ticks > 80) {
            phase = 1;
            ticks = 0;
            mc.createWorldOpenFlows().createFreshLevel("dcs-check-" + System.currentTimeMillis(),
                new net.minecraft.world.level.LevelSettings("DCS check", net.minecraft.world.level.GameType.CREATIVE, false,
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
            if (!prepared || ++ticks < 100) return;
            mc.getSingleplayerServer().execute(() -> faces(mc));
            phase = 3;
            ticks = 0;
        } else if (phase == 3) {
            // The terminal face, from above and the south.
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            float yaw = 180, pitch = 62;
            if (ticks == 0) mc.getSingleplayerServer().execute(() -> {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.connection.teleport(origin.getX() + 6.5, origin.getY() + 1.45 - 1.62, origin.getZ() + 1.2, yaw, pitch);
            });
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yRotO = yaw;
            mc.player.xRotO = pitch;
            if (++ticks > 60) { grab(mc, "dcs_terminal_face.png"); phase = 4; ticks = 0; }
        } else if (phase == 4) {
            if (screen == null) { screen = new PidControlScreen(origin.offset(TERMINAL.getX(), 0, 0), 0); mc.setScreen(screen); }
            if (screen.hasSnapshot() && ++ticks > 80) { grab(mc, "dcs_pid_screen.png"); screen.select("CV-101"); phase = 5; ticks = 0; }
        } else if (phase == 5 && ++ticks > 40) {
            grab(mc, "dcs_pid_selected.png");
            // Save a preset on the server, so the top bar has one to arm.
            mc.getSingleplayerServer().execute(() -> {
                var level = mc.getSingleplayerServer().overworld();
                if (level.getBlockEntity(origin.offset(TERMINAL.getX(), 0, 0)) instanceof DcsTerminalBlockEntity be)
                    net.createkombinat.dcs.ValveCommands.save(level.getServer(), PlantNetworkSavedData.get(level.getServer()).network(be.slots[0].network), 0, "Startup");
            });
            phase = 6;
            ticks = 0;
        } else if (phase == 6 && ++ticks > 40) {
            screen.presetClicked(0);
            phase = 7;
            ticks = 0;
        } else if (phase == 7 && ++ticks > 20) {
            grab(mc, "dcs_pid_valve_popup.png");
            phase = 8;
            ticks = 0;
        } else if (phase == 8 && ++ticks > 40) {
            // An interlock on the first tank (25 % full) that closes the valve above 10 %.
            mc.getSingleplayerServer().execute(() -> {
                var level = mc.getSingleplayerServer().overworld();
                if (level.getBlockEntity(origin.offset(TERMINAL.getX(), 0, 0)) instanceof DcsTerminalBlockEntity be)
                    net.createkombinat.dcs.Interlocks.update(level.getServer(), PlantNetworkSavedData.get(level.getServer()).network(be.slots[0].network),
                        new net.createkombinat.dcs.Interlocks.Rule(-1, "TK-101", net.createkombinat.dcs.Interlocks.Metric.LEVEL, "", true, 10, "CV-101", 0, true, false));
            });
            phase = 9;
            ticks = 0;
        } else if (phase == 9 && ++ticks > 100) {
            screen.editRule(1);
            phase = 10;
            ticks = 0;
        } else if (phase == 10 && ++ticks > 40) {
            grab(mc, "dcs_pid_interlock.png");
            phase = 11;
            ticks = 0;
        } else if (phase == 11 && ++ticks > 40) mc.stop();
    }

    private static void grab(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), message -> { }); }

    private static void prepare(Minecraft mc) {
        var level = mc.getSingleplayerServer().overworld();
        level.setDayTime(6000);
        for (int x = -4; x <= 12; x++) for (int z = -4; z <= 12; z++) {
            level.setBlock(origin.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 0; y < 5; y++) level.setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var FREQ_A = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LIME_DYE);
        var FREQ_B = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COPPER_INGOT);
        var network = net.createkombinat.block.entity.InstrumentLinkBlockEntity.networkOf(net.createmod.catnip.data.Couple.create(
            com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency.of(FREQ_A), com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency.of(FREQ_B)));
        // Tank A (water), pipes, valve at 50 %, pipe, pump, pipe, tank B, along +Z.
        level.setBlockAndUpdate(origin, AllBlocks.FLUID_TANK.get().defaultBlockState());
        level.setBlockAndUpdate(origin.offset(0, 0, 8), AllBlocks.FLUID_TANK.get().defaultBlockState());
        for (int z : new int[] {1, 2, 3, 5, 7}) level.setBlockAndUpdate(origin.offset(0, 0, z), AllBlocks.FLUID_PIPE.get().defaultBlockState());
        level.setBlockAndUpdate(origin.offset(0, 0, 4), CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        level.setBlockAndUpdate(origin.offset(0, 0, 6), AllBlocks.MECHANICAL_PUMP.get().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
        for (int z : new int[] {1, 2, 3, 5, 7}) {
            var pos = origin.offset(0, 0, z);
            level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), 3);
        }
        if (level.getBlockEntity(origin.offset(0, 0, 4)) instanceof SmartControlPipeBlockEntity valve) valve.setSetting(50);
        if (level.getBlockEntity(origin) instanceof FluidTankBlockEntity tank) tank.getControllerBE().getTankInventory().fill(new FluidStack(Fluids.WATER, 2000), IFluidHandler.FluidAction.EXECUTE);
        for (int z : new int[] {0, 4, 6, 8}) {
            var pos = origin.offset(1, 0, z);
            level.setBlockAndUpdate(pos, CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(InstrumentLinkBlock.FACING, Direction.EAST));
            ((net.createkombinat.block.entity.InstrumentLinkBlockEntity) level.getBlockEntity(pos)).frequency(FREQ_A, FREQ_B);
        }
        var terminal = origin.offset(TERMINAL.getX(), 0, 0);
        level.setBlockAndUpdate(terminal, CEHeating.DCS_TERMINAL.get().defaultBlockState().setValue(DcsTerminalBlock.FACE, AttachFace.FLOOR).setValue(DcsTerminalBlock.FACING, Direction.SOUTH));
        if (level.getBlockEntity(terminal) instanceof DcsTerminalBlockEntity be) for (int i = 0; i < 4; i++) be.addSlot(i, network);
        prepared = true;
    }

    /** Points the four terminal slots at the nodes; by now the transmitters have resolved their devices and tags. */
    private static void faces(Minecraft mc) {
        ServerLevel level = mc.getSingleplayerServer().overworld();
        var terminal = origin.offset(TERMINAL.getX(), 0, 0);
        if (!(level.getBlockEntity(terminal) instanceof DcsTerminalBlockEntity be)) return;
        var group = PlantNetworkSavedData.get(level.getServer()).network(be.slots[0].network);
        var tags = new java.util.ArrayList<String>();
        for (var node : group.nodes.values()) if (node.tag != null) tags.add(node.tag);
        System.out.println("DCS-CHECK tags " + tags);
        for (var node : group.nodes.values()) System.out.println("DCS-CHECK node " + node.tag + " " + node.device);
        System.out.println("DCS-CHECK edges " + group.edges);
        for (int i = 0; i < 4 && i < tags.size(); i++) be.show(i, tags.get(i));
    }
}
