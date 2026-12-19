package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.ForcedDraftCoolerBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** A horizontal 3×3 rotor below each complete three-slice bay. */
public final class ForcedDraftCoolerRenderer extends SafeBlockEntityRenderer<ForcedDraftCoolerBlockEntity> {
    private static final PartialModel COLLAR = PartialModel.of(CreateKombinat.location("block/forced_draft_cooler/fan_collar"));
    private static final PartialModel HUB = PartialModel.of(CreateKombinat.location("block/forced_draft_cooler/fan_hub"));
    private static final PartialModel BLADE = PartialModel.of(CreateKombinat.location("block/forced_draft_cooler/fan_blade"));
    private static final int BLADES = 5;

    public ForcedDraftCoolerRenderer(BlockEntityRendererProvider.Context context) { }
    public static void init() { }

    @Override protected void renderSafe(ForcedDraftCoolerBlockEntity be, float partialTicks, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        if (!be.hasFan()) return;
        var state = be.getBlockState();
        var vertices = buffers.getBuffer(RenderType.solid());
        CachedBuffers.partial(COLLAR, state).light(light).renderInto(pose, vertices);
        float spin = KineticBlockEntityRenderer.getAngleForBe(be, be.getBlockPos(), Direction.Axis.Y);
        CachedBuffers.partial(HUB, state).center().rotateY(spin).uncenter().light(light).renderInto(pose, vertices);
        for (int i = 0; i < BLADES; i++) {
            float angle = spin + i * Mth.TWO_PI / BLADES;
            CachedBuffers.partial(BLADE, state).center().rotateY(angle).uncenter().light(light).renderInto(pose, vertices);
        }
    }

    @Override public AABB getRenderBoundingBox(ForcedDraftCoolerBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(1, 0, 1).expandTowards(0, 1, 0);
    }
}
