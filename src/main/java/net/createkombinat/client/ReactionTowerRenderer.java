package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ReactionTowerBlock;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.thermal.FluidMaterials;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * Drawn once from a reaction tower's bottom centre, seen through its sight glasses: the reaction trays inside it with the catalyst lying on them, or a separator's liquid and vapour; and, on the front of the shell, Create's boiler gauge in the tower's steel: a half-size
 * thermometer on the left of every layer that holds a tray, and on
 * the second layer from the bottom, on the right, the loop pressure gauge with a red needle. As on a boiler, a gauge is left off where a block stands
 * in front of it.
 */
public class ReactionTowerRenderer extends SafeBlockEntityRenderer<ReactionTowerBlockEntity> {
    /** The reaction tray drawn for a 3x3 stirred tank, narrowed to the tower's thicker walls. */
    private static final PartialModel TRAY = PartialModel.of(CreateKombinat.location("block/stirred_tank/parts/internal/reactor_separator_core_wide"));
    private static final float INSET = ReactionTowerBlock.WALL / 16f, FLOOR = ReactionTowerBlock.FLOOR / 16f, ROOF = ReactionTowerBlock.ROOF / 16f, TRAY_SCALE = (48 - 2 * ReactionTowerBlock.WALL) / 44f;
    /** Where the catalyst lies on a tray: the top of its lower plate in the layer, how thick the item lies, and its scale. */
    private static final float TRAY_TOP = 4 / 16f, PILE = 1 / 32f, ITEM_SCALE = .9f;

    /** Where Create pivots the boiler gauge's dial, and how far it swings over the full scale. */
    private static final float DIAL_PIVOT_Y = 6 / 16f, DIAL_PIVOT_Z = 8 / 16f, DIAL_SWEEP = 145;
    /** Distance from the tower's axis to the gauge's place on the shell, as Create sets a boiler gauge on a tank of the same width. */
    private static final float GAUGE_OUT = 1.5f - 6 / 16f, THERMOMETER_SCALE = .5f;
    /** Blocks along the front from its middle: the side's clockwise neighbour is on the viewer's left. */
    private static final int LEFT = 1, RIGHT = -1;
    private static final PartialModel GAUGE = PartialModel.of(CreateKombinat.location("block/reaction_tower/gauge")),
        GAUGE_DIAL = PartialModel.of(CreateKombinat.location("block/reaction_tower/gauge_dial"));
    private static final int PRESSURE_NEEDLE = 0xFF6A5A;
    private static final PartialModel HANDLE = PartialModel.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "block/valve_handle"));
    private static final PartialModel HATCH = PartialModel.of(CreateKombinat.location("block/reaction_tower/hatch")),
        LADDER = PartialModel.of(CreateKombinat.location("block/stirred_tank/parts/ladder"));
    private static final float HATCH_HINGE = (ReactionTowerBlock.HATCH_MIN - 16) / 16f, HATCH_ANGLE = 105;

    public static void init() { }

    public ReactionTowerRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(ReactionTowerBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        if (be.owner() != be) return;
        renderGauges(be, ms, buffer, light);
        renderHatch(be, partialTicks, ms, buffer);
        renderLadder(be, ms, buffer);
        VertexConsumer vc = buffer.getBuffer(RenderType.cutoutMipped());
        for (int y = 0; y < be.layers(); y++) {
            var layer = be.layer(y);
            if (layer == null) continue;
            int inside = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above(y).relative(be.front(), 2));
            ms.pushPose();
            ms.translate(.5f, y, .5f);
            ms.scale(TRAY_SCALE, 1, TRAY_SCALE);
            ms.translate(-.5f, 0, -.5f);
            CachedBuffers.partial(TRAY, be.getBlockState()).light(inside).renderInto(ms, vc);
            ms.popPose();
            renderItems(layer, y, ms, buffer, inside, overlay);
        }
    }

    private static void renderItems(ReactionTowerBlockEntity layer, int y, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        if (layer.catalystStack().isEmpty()) return;
        ms.pushPose();
        ms.translate(.5f, y + TRAY_TOP + PILE * .5f, .5f);
        ms.mulPose(Axis.XP.rotationDegrees(90));
        ms.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        Minecraft.getInstance().getItemRenderer().renderStatic(layer.catalystStack(), ItemDisplayContext.FIXED, light, overlay, ms, buffer, layer.getLevel(), 0);
        ms.popPose();
    }

    private static void renderHatch(ReactionTowerBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer) {
        int top = be.layers() - 1;
        ms.pushPose();
        ms.translate(.5f, top + 1, .5f);
        ms.mulPose(Axis.YP.rotationDegrees(180 - be.front().getOpposite().toYRot()));
        ms.translate(-.5f, 0, HATCH_HINGE - .5f);
        ms.mulPose(Axis.XP.rotationDegrees(-HATCH_ANGLE * be.lidOpening(partialTicks)));
        ms.translate(0, -1, -HATCH_HINGE);
        int light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above(top + 1));
        CachedBuffers.partial(HATCH, be.getBlockState()).light(light).renderInto(ms, buffer.getBuffer(RenderType.solid()));
        ms.translate(.5, 1, .5);
        ms.mulPose(Axis.YP.rotationDegrees(be.handleAngle(partialTicks)));
        ms.translate(-.5, 0, -.5);
        CachedBuffers.partial(HANDLE, be.getBlockState()).light(light).renderInto(ms, buffer.getBuffer(RenderType.cutout()));
        ms.popPose();
    }

    private static void renderLadder(ReactionTowerBlockEntity be, PoseStack ms, MultiBufferSource buffer) {
        Direction side = be.ladderSide();
        BlockPos base = be.ladderBase();
        var vc = buffer.getBuffer(RenderType.solid());
        ms.pushPose();
        ms.translate(base.getX() - be.getBlockPos().getX() + .5f, 0, base.getZ() - be.getBlockPos().getZ() + .5f);
        ms.mulPose(Axis.YP.rotationDegrees(180 - side.toYRot()));
        ms.translate(-.5f, 0, -.5f);
        for (int y = 0; y < be.layers(); y++) {
            int light = LevelRenderer.getLightColor(be.getLevel(), base.above(y).relative(side));
            CachedBuffers.partial(LADDER, be.getBlockState()).light(light).renderInto(ms, vc);
            ms.translate(0, 1, 0);
        }
        ms.popPose();
    }

    private static void renderGauges(ReactionTowerBlockEntity be, PoseStack ms, MultiBufferSource buffer, int light) {
        VertexConsumer vc = buffer.getBuffer(RenderType.cutout());
        int layers = be.layers();
        for (int y = 0; y < layers; y++) {
            var layer = be.layer(y);
            if (layer != null) gauge(be, ms, vc, y, LEFT, THERMOMETER_SCALE, be.layerTemperature(y) / ReactionTowerBlockEntity.MAX_TEMPERATURE, -1, light);
        }
        if (layers >= 2) gauge(be, ms, vc, 1, RIGHT, 1, be.pressure() / ReactionTowerBlockEntity.MAX_PRESSURE, PRESSURE_NEEDLE, light);
    }

    /** One gauge on the front of a layer, moved along the side by whole blocks and scaled about the middle of its mount; a needle tint of -1 keeps its colours. */
    private static void gauge(ReactionTowerBlockEntity be, PoseStack ms, VertexConsumer vc, int y, int along, float scale, float fraction, int needle, int light) {
        var state = be.getBlockState();
        Direction side = be.front();
        if (!be.getLevel().getBlockState(be.getBlockPos().above(y).relative(side, 2).relative(side.getClockWise(), along)).canBeReplaced()) return;
        float yRot = -side.toYRot() - 90, angle = -DIAL_SWEEP * Math.clamp(fraction, 0, 1) + 90;
        ms.pushPose();
        ms.translate(.5f, y + .5f, .5f);
        CachedBuffers.partial(GAUGE, state).rotateYDegrees(yRot).uncenter().translate(GAUGE_OUT, 0, along).translate(1, .5f, .5f).scale(scale).translate(-1, -.5f, -.5f)
            .light(light).renderInto(ms, vc);
        var dial = CachedBuffers.partial(GAUGE_DIAL, state);
        if (needle != -1) dial.color(needle);
        dial.rotateYDegrees(yRot).uncenter().translate(GAUGE_OUT, 0, along).translate(1, .5f, .5f).scale(scale).translate(-1, -.5f, -.5f).translate(0, DIAL_PIVOT_Y, DIAL_PIVOT_Z).rotateXDegrees(angle).translate(0, -DIAL_PIVOT_Y, -DIAL_PIVOT_Z).light(light).renderInto(ms, vc);
        ms.popPose();
    }
}
