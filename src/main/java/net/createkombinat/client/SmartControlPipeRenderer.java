package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The actuator stem rises 0..2 px with the valve opening, its clamp carrying a pin. A link rod joins that pin to the pin of a crank on the positioner's
 * bearing; the crank angle is solved from the two pins' circles, so the stem's travel turns the crank. The positioner's -Z gauge shows the flow. */
public class SmartControlPipeRenderer extends SafeBlockEntityRenderer<SmartControlPipeBlockEntity> {
    private static final PartialModel STEM = part("valve_stem");
    private static final float STEM_TRAVEL = 2f / 16;
    private static final PartialModel NEEDLE = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/needle"));
    private static final PartialModel CRANK = part("positioner_crank"), ROD = part("feedback_lever");
    /** Pivots in the X-axis model frame, in pixels, as in tools/generate_instrument_assets.py. */
    private static final float SHAFT_X = 4.8f, SHAFT_Y = 15.6f, CRANK_Z = 6.35f, CRANK_LENGTH = 1.2f, PIN_X = 8f, PIN_Y = 16.85f, ROD_Z = 6.1f, ROD_LENGTH = 3.372f;
    private static final float FLOW_X = 1.25f, FLOW_Y = 18f, FLOW_Z = 5.3f;
    private static PartialModel part(String name) { return PartialModel.of(CreateKombinat.location("block/instrument/" + name)); }
    public static void init() { }
    public SmartControlPipeRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(SmartControlPipeBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        float opening = be.shownOpening(partialTicks);
        var solid = buffers.getBuffer(RenderType.solid());
        turned(STEM, state).translate(0, STEM_TRAVEL * opening, 0).light(light).renderInto(pose, solid);
        pose.pushPose();
        pose.translate(.5, .5, .5);
        switch (state.getValue(BlockStateProperties.AXIS)) {
            case Z -> pose.mulPose(Axis.YP.rotation(Mth.HALF_PI));
            case Y -> { pose.mulPose(Axis.YP.rotation(-Mth.HALF_PI));pose.mulPose(Axis.ZP.rotation(Mth.HALF_PI)); }
            default -> { }
        }
        pose.translate(-.5, -.5, -.5);
        float crank = crank(opening), pinY = PIN_Y + STEM_TRAVEL * 16 * opening;
        float px = SHAFT_X + CRANK_LENGTH * Mth.cos(crank), py = SHAFT_Y + CRANK_LENGTH * Mth.sin(crank);
        at(pose, SHAFT_X, SHAFT_Y, CRANK_Z, crank, CRANK, state, solid, light);
        at(pose, px, py, ROD_Z, (float) Math.atan2(pinY - py, PIN_X - px), ROD, state, solid, light);
        pose.pushPose();
        pose.translate(FLOW_X / 16, FLOW_Y / 16, FLOW_Z / 16);
        pose.mulPose(Axis.YP.rotation(Mth.PI));
        pose.mulPose(Axis.ZP.rotation(sweep(be.shownFlow(partialTicks))));
        pose.scale(.3f, .6f / 4, .3f);
        CachedBuffers.partial(NEEDLE, state).light(light).renderInto(pose, solid);
        pose.popPose();
        pose.popPose();
    }

    /** The crank angle (radians from +X) that puts its pin a rod's length from the clamp pin: the upper crossing of the two circles. */
    static float crank(float opening) {
        double dx = PIN_X - SHAFT_X, dy = PIN_Y + STEM_TRAVEL * 16 * opening - SHAFT_Y, d = Math.hypot(dx, dy);
        double a = (CRANK_LENGTH * CRANK_LENGTH - ROD_LENGTH * ROD_LENGTH + d * d) / (2 * d), h = Math.sqrt(Math.max(0, CRANK_LENGTH * CRANK_LENGTH - a * a));
        double x = a * dx / d - h * dy / d, y = a * dy / d + h * dx / d;
        return (float) Math.atan2(y, x);
    }

    /** A needle's turn about +Z: 50 degrees left of upright at 0, 50 right at 1, like the electrolysis meters. */
    private static float sweep(float value) { return (float) Math.toRadians(50 - 100 * Mth.clamp(value, 0, 1)); }

    /** A partial authored about its pivot at the origin, placed at (x, y, z) pixels and turned by `angle` about +Z. */
    private static void at(PoseStack pose, float x, float y, float z, float angle, PartialModel model, BlockState state, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        pose.mulPose(Axis.ZP.rotation(angle));
        CachedBuffers.partial(model, state).light(light).renderInto(pose, buffer);
        pose.popPose();
    }

    /** The partials are authored with the pipe along X and the actuator up; this turns them like the block models of the other axes. */
    private static SuperByteBuffer turned(PartialModel model, BlockState state) {
        var buffer = CachedBuffers.partial(model, state).center();
        switch (state.getValue(BlockStateProperties.AXIS)) {
            case Z -> buffer.rotateY(Mth.HALF_PI);
            case Y -> buffer.rotateY(-Mth.HALF_PI).rotateZ(Mth.HALF_PI);
            default -> { }
        }
        return buffer.uncenter();
    }
}
