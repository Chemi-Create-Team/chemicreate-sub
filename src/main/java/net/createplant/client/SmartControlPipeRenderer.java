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

/** The actuator stem rises 0..2 px with the valve opening; on the positioner's side the upper gauge's needle shows the opening, the lower one the flow,
 * with the electrolysis meters' needle swinging 50 degrees either side of upright. */
public class SmartControlPipeRenderer extends SafeBlockEntityRenderer<SmartControlPipeBlockEntity> {
    private static final PartialModel STEM = part("valve_stem");
    private static final float STEM_TRAVEL = 2f / 16;
    private static final PartialModel NEEDLE = PartialModel.of(CreatePlant.location("block/electrolysis_cell/needle"));
    /** Gauge centres on the positioner's +Z side in the X-axis model frame, in pixels: opening above, flow below. */
    private static final float GAUGE_X = 2.25f, GAUGE_Z = 9.7f, OPENING_Y = 19.25f, FLOW_Y = 16.75f;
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
        needle(pose, solid, state, OPENING_Y, opening, light);
        needle(pose, solid, state, FLOW_Y, be.shownFlow(partialTicks), light);
        pose.popPose();
    }

    /** One needle about a gauge centre: upright at half scale, 0.6 px long, the electrolysis needle (4 px, authored upright) scaled down. */
    private static void needle(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, BlockState state, float y, float value, int light) {
        pose.pushPose();
        pose.translate(GAUGE_X / 16, y / 16, GAUGE_Z / 16);
        pose.mulPose(Axis.ZP.rotationDegrees(50 - 100 * Mth.clamp(value, 0, 1)));
        pose.scale(.3f, .6f / 4, .3f);
        CachedBuffers.partial(NEEDLE, state).light(light).renderInto(pose, buffer);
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
