package net.createkombinat.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.block.ReciprocatingCompressorBlock;
import net.createkombinat.block.entity.ReciprocatingCompressorBlockEntity;
import net.createkombinat.block.entity.ReciprocatingShaftBlockEntity;
import net.createkombinat.registry.CEReciprocating;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.createkombinat.CreateKombinat;

final class ReciprocatingClientCheck {
    private static BlockPos origin;
    private static int ticks;
    private static int fov;
    private static boolean pauseOnLostFocus;
    private static boolean hideGui;

    private ReciprocatingClientCheck() { }

    static void start(Minecraft mc) {
        ticks = 0;
        fov = mc.options.fov().get();
        pauseOnLostFocus = mc.options.pauseOnLostFocus;
        hideGui = mc.options.hideGui;
        mc.options.pauseOnLostFocus = false;
        mc.setScreen(null);
        mc.options.fov().set(38);
        origin = mc.player.blockPosition().above(4);
        mc.getSingleplayerServer().execute(() -> {
            var level = mc.getSingleplayerServer().overworld();
            for (int x = -5; x <= 5; x++) for (int z = -6; z <= 4; z++)
                level.setBlock(origin.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
            var state = CEReciprocating.COMPRESSOR.get().defaultBlockState()
                .setValue(ReciprocatingCompressorBlock.OPPOSED, true).setValue(ReciprocatingCompressorBlock.WINDOW, false);
            level.setBlock(origin, state, 3);
            ReciprocatingCompressorBlock.setParts(level, origin, state, true);
            level.setBlock(origin.south(), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Z), 3);
            level.setBlock(origin.south(2), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.NORTH), 3);
            ((CreativeMotorBlockEntity) level.getBlockEntity(origin.south(2))).generatedSpeed.setValue(32);
            level.setDayTime(6000);
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(origin.getX()+2.2, origin.getY()+1.25, origin.getZ()-5, 17, 23);
        });
        mc.options.hideGui = true;
    }

    static boolean tick(Minecraft mc) {
        ticks++;
        if (ticks == 90) {
            if (!(mc.level.getBlockEntity(origin.south()) instanceof ReciprocatingShaftBlockEntity shaft) || shaft.getSpeed() == 0
                || !(mc.level.getBlockEntity(origin) instanceof ReciprocatingCompressorBlockEntity drive)
                || drive.connectedSides() != 3 || drive.driveShaft() != shaft) {
                restoreOptions(mc);
                throw new IllegalStateException("Missing powered opposed compressor");
            }
            Screenshot.grab(mc.gameDirectory, "compressor80.png", mc.getMainRenderTarget(), message -> { });
        }
        if (ticks == 95) mc.getSingleplayerServer().execute(() -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            level.setBlock(origin, level.getBlockState(origin).setValue(ReciprocatingCompressorBlock.WINDOW, true), 3);
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            player.connection.teleport(origin.getX()+.95, origin.getY()+2.2, origin.getZ()-3, 7, 43);
        });
        if (ticks == 130) Screenshot.grab(mc.gameDirectory, "crank80.png", mc.getMainRenderTarget(), message -> { });
        if (ticks == 139) Screenshot.grab(mc.gameDirectory, "crank80-motion-a.png", mc.getMainRenderTarget(), message -> { });
        if (ticks == 156) Screenshot.grab(mc.gameDirectory, "crank80-motion-b.png", mc.getMainRenderTarget(), message -> { });
        if (ticks == 165) mc.setScreen(new Screen(Component.empty()) {
            @Override public boolean isPauseScreen() { return false; }
            @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
                graphics.fill(0, 0, width, height, 0xff252930);
                graphics.pose().pushPose();
                graphics.pose().translate(width / 2f, height / 2f, 0);
                graphics.pose().scale(3, 3, 1);
                graphics.fill(-9, -9, 9, 9, 0xff8b8b8b);
                graphics.renderItem(BuiltInRegistries.ITEM.get(CreateKombinat.location("reciprocating_compressor")).getDefaultInstance(), -8, -8);
                graphics.pose().popPose();
            }
        });
        if (ticks == 185) Screenshot.grab(mc.gameDirectory, "icons80.png", mc.getMainRenderTarget(), message -> { });
        if (ticks < 200) return false;
        restoreOptions(mc);
        return true;
    }

    private static void restoreOptions(Minecraft mc) {
        mc.options.fov().set(fov);
        mc.options.pauseOnLostFocus = pauseOnLostFocus;
        mc.options.hideGui = hideGui;
    }
}
