package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createplant.CreatePlant;
import net.createplant.block.ForcedDraftCoolerBlock;
import net.createplant.block.entity.ForcedDraftCoolerBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** One driven rotor per complete three-slice bay, below the tube bank. */
public final class ForcedDraftCoolerRenderer extends SafeBlockEntityRenderer<ForcedDraftCoolerBlockEntity> {
    private static final PartialModel COLLAR = PartialModel.of(CreatePlant.location("block/forced_draft_cooler/fan_collar"));

    public ForcedDraftCoolerRenderer(BlockEntityRendererProvider.Context context) { }
    public static void init() { }

    @Override protected void renderSafe(ForcedDraftCoolerBlockEntity be, float partialTicks, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        int length = be.length();
        int index = be.index();
        if (length < 3 || index < 0 || index >= length) return;
        int fans = length / 3;
        int bay = index * fans / length;
        double center = (bay + .5) * length / fans - .5;
        if (index != (int) center) return;
        var state = be.getBlockState();
        var back = state.getValue(ForcedDraftCoolerBlock.FACING).getOpposite();
        pose.pushPose();
        pose.translate(back.getStepX() * (center - index), 0, back.getStepZ() * (center - index));
        var vertices = buffers.getBuffer(RenderType.solid());
        CachedBuffers.partial(COLLAR, state).light(light).renderInto(pose, vertices);
        float angle = AnimationTickHolder.getRenderTime(be.getLevel()) * be.fanSpeed() * .3f * Mth.DEG_TO_RAD;
        CachedBuffers.partial(CoolingFanRenderer.ROTOR, state).translate(0, 15 / 16d, 0)
            .center().rotateY(angle).uncenter().light(light).renderInto(pose, vertices);
        for (int set = 0; set < 2; set++) {
            CachedBuffers.partial(CoolingFanRenderer.BLADES, state).translate(0, 15 / 16d, 0)
                .center().rotateY(angle + set * Mth.PI / 4).uncenter().light(light).renderInto(pose, vertices);
        }
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(ForcedDraftCoolerBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(2, 0, 2).expandTowards(0, 1, 0);
    }
}
