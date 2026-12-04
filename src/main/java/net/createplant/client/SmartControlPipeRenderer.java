package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.createplant.CreatePlant;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The actuator stem rises 0..2 px with the valve opening. The feedback lever rides the stem's connector from its pivot by the yoke, the positioner's two
 * cogs turn with the lever (the small one the other way, by the tooth ratio) and its indicator needle shows the opening; the -Z gauge shows the flow. */
public class SmartControlPipeRenderer extends SafeBlockEntityRenderer<SmartControlPipeBlockEntity> {
    private static final PartialModel STEM = part("valve_stem");
    private static final float STEM_TRAVEL = 2f / 16;
    private static final PartialModel NEEDLE = PartialModel.of(CreatePlant.location("block/electrolysis_cell/needle"));
    private static final PartialModel LEVER = part("feedback_lever"), INDICATOR = part("indicator_needle"), GEAR_1 = part("positioner_gear_1"), GEAR_2 = part("positioner_gear_2");
    /** Pivots in the X-axis model frame, in pixels, as in tools/generate_instrument_assets.py. */
    private static final float LEVER_X = 4.2f, LEVER_Y = 16.875f, LEVER_Z = 7f, LEVER_LENGTH = 3.8f;
    private static final float GEAR_Z = 8.85f, GEAR_1_X = .45f, GEAR_1_Y = 16.8f, GEAR_2_X = 2.05f, GEAR_2_Y = 16.75f, GEAR_RATIO = .9f / .65f;
    private static final float DIAL_X = 1.25f, DIAL_Y = 19f, DIAL_Z = 8.65f, FLOW_X = 1.25f, FLOW_Y = 18f, FLOW_Z = 5.3f;
    private static PartialModel part(String name) { return PartialModel.of(CreatePlant.location("block/instrument/" + name)); }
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
        float lever = (float) Math.atan2(STEM_TRAVEL * 16 * opening, LEVER_LENGTH);
        at(pose, LEVER_X, LEVER_Y, LEVER_Z, lever, LEVER, state, solid, light);
        at(pose, GEAR_1_X, GEAR_1_Y, GEAR_Z, lever * 4, GEAR_1, state, solid, light);
        at(pose, GEAR_2_X, GEAR_2_Y, GEAR_Z, -lever * 4 * GEAR_RATIO, GEAR_2, state, solid, light);
        at(pose, DIAL_X, DIAL_Y, DIAL_Z, sweep(opening), INDICATOR, state, solid, light);
        pose.pushPose();
        pose.translate(FLOW_X / 16, FLOW_Y / 16, FLOW_Z / 16);
        pose.mulPose(Axis.YP.rotation(Mth.PI));
        pose.mulPose(Axis.ZP.rotation(sweep(be.shownFlow(partialTicks))));
        pose.scale(.3f, .6f / 4, .3f);
        CachedBuffers.partial(NEEDLE, state).light(light).renderInto(pose, solid);
        pose.popPose();
        pose.popPose();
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
