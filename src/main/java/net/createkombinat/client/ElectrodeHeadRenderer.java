package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ElectrodeHeadBlock;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/**
 * The battery-style terminals and the electrode rack inside the basin.
 */
public class ElectrodeHeadRenderer extends SafeBlockEntityRenderer<ElectrodeHeadBlockEntity> {
    private static final java.util.List<PartialModel> PLATES = java.util.stream.IntStream.rangeClosed(1, 16)
        .mapToObj(count -> PartialModel.of(CreateKombinat.location("block/electrolysis_cell/plates_" + count))).toList();
    private static final PartialModel TERMINALS = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/head_terminal"));
    public static void init() { }
    public ElectrodeHeadRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(ElectrodeHeadBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ElectrolysisControllerRenderer.renderMeters(be, partialTicks, pose, buffers, light, overlay);
        var state = be.getBlockState();var solid = buffers.getBuffer(RenderType.solid());
        pose.pushPose();
        if (state.getValue(ElectrodeHeadBlock.AXIS) == Direction.Axis.X) { pose.translate(.5, 0, .5);pose.mulPose(Axis.YP.rotationDegrees(90));pose.translate(-.5, 0, -.5); }
        if (ElectrodeHeadBlock.isEnd(be.getLevel(), be.getBlockPos(), state))
            CachedBuffers.partial(TERMINALS, state).light(light).renderInto(pose, solid);
        int plates = be.plates();
        if (plates > 0) {
            // The rack moves below the low lid, inside the basin's twelve-pixel-deep opening.
            pose.translate(0, -(10 + 2 * be.position(partialTicks)) / 16, .125);
            pose.scale(1, .625f, .75f);
            CachedBuffers.partial(PLATES.get(Math.min(16, plates) - 1), state).light(light).renderInto(pose, solid);
        }
        pose.popPose();
    }

    /** The plates extend down into the basin. */
    @Override public AABB getRenderBoundingBox(ElectrodeHeadBlockEntity be) { return new AABB(be.getBlockPos()).expandTowards(0, -1, 0); }
}
