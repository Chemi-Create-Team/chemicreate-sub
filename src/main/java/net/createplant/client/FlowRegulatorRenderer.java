package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.createmod.catnip.render.CachedBuffers;
import net.createplant.block.entity.FlowRegulatorBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Create's gauge needle uses its full sweep to read the regulator's setting. */
public class FlowRegulatorRenderer extends SafeBlockEntityRenderer<FlowRegulatorBlockEntity> {
    private static final float FACE_INSET=.5f/16;
    private static final float DIAL_PIVOT=5.75f/16;
    public FlowRegulatorRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(FlowRegulatorBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        var state = be.getBlockState();
        Direction plate = FlowRegulatorBlockEntity.plate(state);
        Direction.Axis axis=state.getValue(BlockStateProperties.AXIS);
        float setting=be.gaugeProgress();
        var vertices=buffer.getBuffer(RenderType.solid());
        for (Direction face:Direction.Plane.HORIZONTAL) {
            if (face==plate || face.getAxis()==axis || !Block.shouldRenderFace(state,be.getLevel(),be.getBlockPos(),face,be.getBlockPos().relative(face))) continue;
            renderDial(state,(float)((-face.toYRot()-90)/180*Math.PI),setting,FACE_INSET,ms,vertices,light);
        }
    }

    private static void renderDial(BlockState state,float towards,float progress,float inset,PoseStack pose,VertexConsumer vertices,int light) {
        CachedBuffers.partial(AllPartialModels.GAUGE_DIAL,state).rotateCentered(towards,Direction.UP)
            .translate(-inset,DIAL_PIVOT,DIAL_PIVOT).rotate((float)(Math.PI/2*-progress),Direction.EAST)
            .translate(0,-DIAL_PIVOT,-DIAL_PIVOT).light(light).renderInto(pose,vertices);
    }
}
