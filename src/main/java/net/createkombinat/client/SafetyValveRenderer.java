package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.block.BoilerSafetyValveBlock;
import net.createkombinat.block.entity.BoilerSafetyValveBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

public final class SafetyValveRenderer extends SafeBlockEntityRenderer<BoilerSafetyValveBlockEntity> {
    private static final PartialModel MOUTH = PartialModel.of(ResourceLocation.fromNamespaceAndPath("create", "block/steam_whistle/medium_mouth"));
    public static void init() {}

    @Override protected void renderSafe(BoilerSafetyValveBlockEntity be, float partial, PoseStack pose,
                                        MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        Direction face = state.getValue(BoilerSafetyValveBlock.FACING);
        pose.pushPose();
        pose.translate(.5, .5, .5);
        if (face.getAxis().isHorizontal()) pose.mulPose(Axis.YP.rotationDegrees(180 - face.toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(face == Direction.UP ? 0 : face == Direction.DOWN ? 180 : -90));
        pose.translate(-.5, -.5 + be.lift(partial) * 2 / 16, -.5);
        CachedBuffers.partial(MOUTH, state).light(light).renderInto(pose, buffers.getBuffer(RenderType.cutoutMipped()));
        pose.popPose();
    }
}
