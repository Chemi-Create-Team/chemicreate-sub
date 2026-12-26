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
    private static final PartialModel LID = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/lid"));
    private static final PartialModel SOCKETS = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/sockets"));
    private static final PartialModel LEAD = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/lead"));
    private static final PartialModel PRESS = PartialModel.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "block/mechanical_press/block"));
    private static final PartialModel RAM = PartialModel.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "block/mechanical_press/head"));
    public static void init() { }
    public ElectrodeHeadRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(ElectrodeHeadBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();var solid = buffers.getBuffer(RenderType.solid());
        pose.pushPose();
        if (state.getValue(ElectrodeHeadBlock.AXIS) == Direction.Axis.X) { pose.translate(.5, 0, .5);pose.mulPose(Axis.YP.rotationDegrees(90));pose.translate(-.5, 0, -.5); }
        CachedBuffers.partial(PRESS, state).light(light).renderInto(pose, solid);
        CachedBuffers.partial(SOCKETS, state).light(light).renderInto(pose, solid);
        if (!be.getLevel().isEmptyBlock(be.getBlockPos().below())) {
            pose.popPose();
            return;
        }
        double lid = ElectrodeHeadBlock.lift(be.position(partialTicks)) - 16;
        // Round the insulated leads under the housing, keeping both ends on their posts.
        double end = lid + 3.75;
        double x = 9, y = 8;
        for (int i = 1; i <= 10; i++) {
            double t = i / 10d, u = 1 - t;
            double nextX = 9 * u*u*u + 34.5 * u*u*t + 18 * u*t*t + 6 * t*t*t;
            double nextY = 8 * u*u*u + 3 * (end + 1) * u*u*t + 3 * (end + 2) * u*t*t + end * t*t*t;
            lead(state, pose, solid, light, 8 + x, y, nextX, nextY);
            lead(state, pose, solid, light, 8 - x, y, -nextX, nextY);
            x = nextX;
            y = nextY;
        }
        pose.translate(0, lid / 16, 0);
        CachedBuffers.partial(LID, state).light(light).renderInto(pose, solid);
        pose.pushPose();
        pose.translate(0, .125 / 16, 0);
        pose.scale(1, 1.2f, 1);
        CachedBuffers.partial(RAM, state).light(light).renderInto(pose, solid);
        pose.popPose();
        int plates = be.plates();
        if (plates > 0) {
            // Keep the lugs at the crosshead and the rack inside the 12 px opening above the stepped floor.
            pose.translate(0, -.75, 0);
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

    private static void lead(net.minecraft.world.level.block.state.BlockState state, PoseStack pose,
        com.mojang.blaze3d.vertex.VertexConsumer solid, int light, double x, double y, double endOffset, double endY) {
        double dx = 8 + endOffset - x, dy = endY - y;
        pose.pushPose();
        pose.translate(x / 16, y / 16, .5);
        pose.mulPose(Axis.ZP.rotation((float) -Math.atan2(dx, dy)));
        pose.scale(.65f, (float) ((Math.hypot(dx, dy) + .18) / 16), .65f);
        pose.translate(-.5, 0, -.5);
        CachedBuffers.partial(LEAD, state).light(light).renderInto(pose, solid);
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
    @Override public AABB getRenderBoundingBox(ElectrodeHeadBlockEntity be) { return new AABB(be.getBlockPos()).inflate(.1875, 0, .1875).expandTowards(0, -2, 0).expandTowards(0, 1, 0); }
}
