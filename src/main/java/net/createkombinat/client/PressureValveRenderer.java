package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.PressureValveBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public final class PressureValveRenderer extends SafeBlockEntityRenderer<PressureValveBlockEntity> {
    private static final PartialModel SCREW = PartialModel.of(CreateKombinat.location("block/pressure/regulator_screw"));
    private static final PartialModel STEM = PartialModel.of(CreateKombinat.location("block/pressure/regulator_stem"));

    public static void init() { }
    public PressureValveRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(PressureValveBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var solid = buffers.getBuffer(RenderType.solid());
        var state = be.getBlockState();
        float compression = be.screw(partial);
        pose.pushPose();
        pose.translate(.5, -.0246 * compression, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-720 * compression));
        pose.translate(-.5, 0, -.5);
        CachedBuffers.partial(SCREW, state).light(light).renderInto(pose, solid);
        pose.popPose();
        CachedBuffers.partial(STEM, state).translate(0, -.01476 * be.lift(partial), 0).light(light).renderInto(pose, solid);
    }
}
