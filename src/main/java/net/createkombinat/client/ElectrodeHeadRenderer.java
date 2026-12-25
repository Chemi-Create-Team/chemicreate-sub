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
 * The crosshead with the rack of plates at the height the head has reached: in the head when raised, in the cell when lowered.
 */
public class ElectrodeHeadRenderer extends SafeBlockEntityRenderer<ElectrodeHeadBlockEntity> {
    private static final PartialModel PLATE = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/plate"));
    private static final PartialModel RAILS = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/rails"));
    private static final PartialModel CROSSHEAD = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/crosshead"));
    /** The crosshead model is aligned to the electrode lugs. */
    private static final float CROSSHEAD_RISE = .5f;
    public static void init() { }
    public ElectrodeHeadRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(ElectrodeHeadBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();var solid = buffers.getBuffer(RenderType.solid());
        pose.pushPose();
        // Move the internal crosshead and plate rack together.
        pose.translate(0, -(10 + 6 * be.position(partialTicks)) / 16, 0);
        if (state.getValue(ElectrodeHeadBlock.AXIS) == Direction.Axis.X) { pose.translate(.5, 0, .5);pose.mulPose(Axis.YP.rotationDegrees(90));pose.translate(-.5, 0, -.5); }
        CachedBuffers.partial(CROSSHEAD, state).translate(0, CROSSHEAD_RISE, 0).light(light).renderInto(pose, solid);
        int plates = be.plates();
        if (plates > 0) {
            // Keep the lugs at the crosshead and the rack inside the 12 px opening above the stepped floor.
            pose.translate(0, .25, 0);
            pose.scale(1, .75f, 1);
            CachedBuffers.partial(RAILS, state).light(light).renderInto(pose, solid);
            int index = 0;
            for (int i = 0; i < be.deposits.getSlots(); i++) {
                var metal = net.createkombinat.registry.CEElectrolysis.Deposit.of(be.deposits.getStackInSlot(i));
                if (metal != null) renderPlate(state, pose, solid, light, index++, metal.color);
            }
            while (index < plates) renderPlate(state, pose, solid, light, index++, 0xffffff);
        }
        pose.popPose();
    }

    private static void renderPlate(net.minecraft.world.level.block.state.BlockState state, PoseStack pose,
        com.mojang.blaze3d.vertex.VertexConsumer solid, int light, int index, int color) {
        pose.pushPose();
        pose.translate(0, 0, (2.25 + 1.5 * index) / 16);
        if (index % 2 != 0) { pose.translate(1, 0, 1 / 16f);pose.mulPose(Axis.YP.rotationDegrees(180)); }
        CachedBuffers.partial(PLATE, state).color(color).light(light).renderInto(pose, solid);
        pose.popPose();
    }

    /** The plates reach a block down into the cell. */
    @Override public AABB getRenderBoundingBox(ElectrodeHeadBlockEntity be) { return new AABB(be.getBlockPos()).expandTowards(0, -1, 0); }
}
