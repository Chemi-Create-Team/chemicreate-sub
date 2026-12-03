package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.createplant.CreatePlant;
import net.createplant.block.InstrumentPanelBlock;
import net.createplant.block.InstrumentPanelBlock.Zone;
import net.createplant.block.entity.InstrumentPanelBlockEntity;
import net.createplant.control.ControlLoop.Status;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The needles, knob, levers and lamp of a panel. The partials are authored on the wall frame (pivot 8, 8, 8, face plane z = 8); each is
 * moved to its control's pixel on the upright face plane and turned with the facing.
 */
public class InstrumentPanelRenderer extends SafeBlockEntityRenderer<InstrumentPanelBlockEntity> {
    private static final PartialModel NEEDLE_BLACK = part("needle_black"), NEEDLE_RED = part("needle_red"), KNOB = part("knob_pointer"),
        TOGGLE = part("toggle_lever"), SWITCH = part("switch_lever"), LENS = part("lamp_lens");
    private static final float SWEEP = 240 * Mth.DEG_TO_RAD, TILT = 30 * Mth.DEG_TO_RAD, BLACK_LENGTH = 3.6f, RED_LENGTH = 3f;
    private static final int BLINK_TICKS = 10, GREEN = 0x54c56a, YELLOW = 0xe8c446, RED = 0xdc3c32, OFF = 0x4a1b16;
    private static PartialModel part(String name) { return PartialModel.of(CreatePlant.location("block/instrument/" + name)); }
    public static void init() { }
    public InstrumentPanelRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(InstrumentPanelBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        // The models face north; a blockstate turns them clockwise by (180 + facing yaw), the renderer turns the other way.
        float yaw = -Mth.DEG_TO_RAD * ((state.getValue(InstrumentPanelBlock.FACING).toYRot() + 180) % 360);
        var vertices = buffers.getBuffer(RenderType.solid());
        needle(NEEDLE_RED, state, yaw, be.svNeedle(partialTicks), RED_LENGTH, light, pose, vertices);
        needle(NEEDLE_BLACK, state, yaw, be.pvNeedle(partialTicks), BLACK_LENGTH, light, pose, vertices);
        draw(at(KNOB, state, yaw, Zone.MODE.x, Zone.MODE.y).rotateZ(Mth.HALF_PI * (be.mode().ordinal() - .5f)), light, pose, vertices);
        draw(at(TOGGLE, state, yaw, Zone.AUTO.x, Zone.AUTO.y).rotateX(be.auto() ? TILT : -TILT), light, pose, vertices);
        draw(at(SWITCH, state, yaw, Zone.ACTION.x, Zone.ACTION.y).rotateY(TILT * (be.action().ordinal() - 1)), light, pose, vertices);
        var status = be.status();
        boolean lit = !status.alarming() || (be.getLevel().getGameTime() / BLINK_TICKS) % 2 == 0;
        int colour = status.alarming() ? lit ? RED : OFF : status == Status.ADJUSTING ? YELLOW : GREEN;
        draw(at(LENS, state, yaw, Zone.LAMP.x, Zone.LAMP.y).color(colour), lit ? LightTexture.FULL_BRIGHT : light, pose, vertices);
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
