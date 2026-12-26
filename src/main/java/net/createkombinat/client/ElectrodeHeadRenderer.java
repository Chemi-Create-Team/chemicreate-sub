package net.createkombinat.client;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.foundation.QuadraticWireHelper;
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
import net.minecraft.world.phys.Vec3;

/**
 * The crosshead with the rack of plates at the height the head has reached: in the head when raised, in the cell when lowered.
 */
public class ElectrodeHeadRenderer extends SafeBlockEntityRenderer<ElectrodeHeadBlockEntity> {
    private static final PartialModel PLATE = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/plate"));
    private static final PartialModel LID = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/lid"));
    private static final PartialModel SOCKETS = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/sockets"));
    private static final PartialModel PRESS = PartialModel.of(CreateKombinat.location("block/electrolysis_cell/housing"));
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
        pose.translate(0, lid / 16, 0);
        CachedBuffers.partial(LID, state).light(light).renderInto(pose, solid);
        pose.pushPose();
        pose.translate(0, .125 / 16, 0);
        pose.scale(1, 1.2f, 1);
        CachedBuffers.partial(RAM, state).light(light).renderInto(pose, solid);
        pose.popPose();
        int plates = be.plates();
        if (plates > 0) {
            pose.translate(0, -.75, 0);
            pose.scale(1, .75f, 1);
            int index = 0;
            for (int i = 0; i < be.deposits.getSlots(); i++) {
                var metal = net.createkombinat.registry.CEElectrolysis.Deposit.of(be.deposits.getStackInSlot(i));
                if (metal != null) renderPlate(state, pose, solid, light, index++, metal.color);
            }
            while (index < plates) renderPlate(state, pose, solid, light, index++, 0xffffff);
        }
        pose.popPose();
        // Render only. The internal leads never enter the player's wire network.
        var wire = CEEWireTypes.COPPER.get();
        var pos = be.getBlockPos();
        var center = Vec3.atCenterOf(pos);
        var axis = state.getValue(ElectrodeHeadBlock.AXIS);
        var side = axis == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
        pose.pushPose();
        pose.translate(-pos.getX(), -pos.getY(), -pos.getZ());
        for (int sign = -1; sign <= 1; sign += 2) {
            var socket = center.relative(side, sign * 9.5 / 16);
            var contact = center.relative(side, sign * 8 / 16d).add(0, (lid + 3.5 - 8) / 16, 0);
            var points = wire.shouldScaleLast() ? QuadraticWireHelper.cablePoints(socket, contact, wire.getSag())
                : QuadraticWireHelper.cablePointsRaw(socket, contact, wire.getSag());
            WireRenderer.forceRenderWire(points, socket, contact, pose, buffers, wire, be.getLevel());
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
    @Override public AABB getRenderBoundingBox(ElectrodeHeadBlockEntity be) { return new AABB(be.getBlockPos()).inflate(.1875, 0, .1875).expandTowards(0, -2, 0).expandTowards(0, 1, 0); }
}
