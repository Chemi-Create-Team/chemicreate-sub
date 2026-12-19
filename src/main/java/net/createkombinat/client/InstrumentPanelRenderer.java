package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.InstrumentPanelBlock;
import net.createkombinat.block.InstrumentPanelBlock.Zone;
import net.createkombinat.block.entity.InstrumentPanelBlockEntity;
import net.createkombinat.control.ControlLoop.Status;
import net.createkombinat.control.ControlText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The needles, toggle lever, lamp and mode label of a panel. The partials are authored on the wall frame (pivot 8, 8, 8, face plane z = 8); each is
 * moved to its control's pixel on the upright face plane and turned with the facing.
 */
public class InstrumentPanelRenderer extends SafeBlockEntityRenderer<InstrumentPanelBlockEntity> {
    private static final PartialModel NEEDLE_BLACK = part("needle_black"), NEEDLE_RED = part("needle_red"), TOGGLE = part("toggle_lever"), LENS = part("lamp_lens");
    private static final float SWEEP = 240 * Mth.DEG_TO_RAD, TILT = 30 * Mth.DEG_TO_RAD, BLACK_LENGTH = 3.6f, RED_LENGTH = 3f;
    private static final float LABEL_HEIGHT = 1.6f, LABEL_WIDTH = 4.8f, LABEL_DROP = 2.4f;
    private static final int INK = 0x2a2018, BLINK_TICKS = 10, GREEN = 0x54c56a, YELLOW = 0xe8c446, RED = 0xdc3c32, OFF = 0x4a1b16;
    private static PartialModel part(String name) { return PartialModel.of(CreateKombinat.location("block/instrument/" + name)); }
    public static void init() { }
    public InstrumentPanelRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(InstrumentPanelBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        // The models face north; a blockstate turns them clockwise by (180 + facing yaw), the renderer turns the other way.
        float yaw = -Mth.DEG_TO_RAD * ((state.getValue(InstrumentPanelBlock.FACING).toYRot() + 180) % 360);
        var vertices = buffers.getBuffer(RenderType.solid());
        needle(NEEDLE_RED, state, yaw, be.svNeedle(partialTicks), RED_LENGTH, light, pose, vertices);
        needle(NEEDLE_BLACK, state, yaw, be.pvNeedle(partialTicks), BLACK_LENGTH, light, pose, vertices);
        draw(at(TOGGLE, state, yaw, Zone.AUTO.x, Zone.AUTO.y).rotateX(be.auto() ? TILT : -TILT), light, pose, vertices);
        var status = be.status();
        boolean lit = !status.alarming() || (be.getLevel().getGameTime() / BLINK_TICKS) % 2 == 0;
        int colour = status.alarming() ? lit ? RED : OFF : status == Status.ADJUSTING ? YELLOW : GREEN;
        draw(at(LENS, state, yaw, Zone.LAMP.x, Zone.LAMP.y).color(colour), lit ? LightTexture.FULL_BRIGHT : light, pose, vertices);
        label(ControlText.label(be.mode(), be.action()), state, yaw, light, pose, buffers);
    }

    /** The mode printed in the lower gap of the dial, on the face plane: dark ink on the cream dial, shrunk to fit the gap. */
    private static void label(String text, BlockState state, float yaw, int light, PoseStack pose, MultiBufferSource buffers) {
        var font = Minecraft.getInstance().font;
        float z = 16 - (state.getValue(InstrumentPanelBlock.ATTACH) == InstrumentPanelBlock.Attach.WALL ? InstrumentPanelBlock.PLATE : InstrumentPanelBlock.CABINET);
        float scale = Math.min(LABEL_HEIGHT / font.lineHeight, LABEL_WIDTH / font.width(text)) / 16;
        pose.pushPose();
        pose.translate(.5f, 0, .5f);
        pose.mulPose(Axis.YP.rotation(yaw));
        pose.translate(-.5f + (16 - Zone.METER.x) / 16, (Zone.METER.y - LABEL_DROP) / 16, z / 16 - .5f - .002f);
        // Font x runs to the viewer's right, who looks along +z of the model frame, so the text is turned half a turn.
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) / 2f, -font.lineHeight / 2f, INK, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }

    /** Dial needles sweep 240 degrees, the gap at the bottom; `fraction` is the value as a share of the mode's span. */
    private static void needle(PartialModel model, BlockState state, float yaw, float fraction, float length, int light, PoseStack pose, VertexConsumer vertices) {
        draw(at(model, state, yaw, Zone.METER.x, Zone.METER.y).rotateZ(SWEEP * (fraction - .5f)).scale(1, length, 1), light, pose, vertices);
    }

    /** A partial's pivot at face pixel (u, v) of the face plane, which lies 16 - depth pixels behind the block's front edge. */
    private static SuperByteBuffer at(PartialModel model, BlockState state, float yaw, float u, float v) {
        float z = 16 - (state.getValue(InstrumentPanelBlock.ATTACH) == InstrumentPanelBlock.Attach.WALL ? InstrumentPanelBlock.PLATE : InstrumentPanelBlock.CABINET);
        return CachedBuffers.partial(model, state).rotateCentered(yaw, Direction.UP).translate((16 - u) / 16, v / 16, z / 16);
    }

    private static void draw(SuperByteBuffer buffer, int light, PoseStack pose, VertexConsumer vertices) {
        buffer.translate(-.5f, -.5f, -.5f).light(light).renderInto(pose, vertices);
    }
}
