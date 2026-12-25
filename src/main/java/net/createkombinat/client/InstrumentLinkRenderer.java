package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.createkombinat.block.InstrumentLinkBlock;
import net.createkombinat.block.entity.InstrumentLinkBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;

public final class InstrumentLinkRenderer implements BlockEntityRenderer<InstrumentLinkBlockEntity> {
    @Override public void render(InstrumentLinkBlockEntity be, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        var face = be.getBlockState().getValue(InstrumentLinkBlock.FACING);
        pose.pushPose();
        pose.translate(.5, .5, .5);
        if (face.getAxis().isVertical())
            pose.mulPose(Axis.XP.rotationDegrees(face == Direction.UP ? 90 : -90));
        else
            pose.mulPose(Axis.YP.rotationDegrees(180 - face.toYRot()));
        pose.translate(-.5, -.5, -.5);
        NixieStrip.draw(pose, buffers, be.displayId(), 2, 14, 8, 13, 9, 11.9f, DyeColor.ORANGE, light);
        pose.popPose();
    }
}
