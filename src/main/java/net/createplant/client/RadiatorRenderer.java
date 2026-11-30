package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.platform.NeoForgeCatnipServices;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.FluidRenderHelper;
import net.createplant.CreatePlant;
import net.createplant.block.CoolerRadiatorBlock;
import net.createplant.block.entity.CoolingFanBlockEntity;
import net.createplant.block.entity.RadiatorBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;

/** A single three-block inspection chamber, drawn from the centre of its sump. */
public final class RadiatorRenderer extends SafeBlockEntityRenderer<RadiatorBlockEntity> {
    private static final PartialModel RISER = part("sump_riser");
    private static final PartialModel COIL = part("process_bundle");
    private static final PartialModel SPRAY = part("spray_header");
    private static final PartialModel DROP = part("drop");
    private static final FluidStack WATER = new FluidStack(Fluids.WATER, 1);
    private static final float PIXEL = 1f / 16;

    public RadiatorRenderer(BlockEntityRendererProvider.Context context) { }
    public static void init() { }

    private static PartialModel part(String name) {
        return PartialModel.of(CreatePlant.location("block/cooler_radiator/" + name));
    }

    @Override protected void renderSafe(RadiatorBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        if (!state.getValue(CoolerRadiatorBlock.DRIVE)) return;
        var section = state.getValue(CoolerRadiatorBlock.SECTION);
        if (section == CoolerRadiatorBlock.Section.NONE) return;
        var level = be.getLevel();
        Direction direction = state.getValue(CoolerRadiatorBlock.FACING);
        int windowLight = LevelRenderer.getLightColor(level, be.getBlockPos().above().relative(direction.getClockWise(), 2));
        light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(windowLight)),
            Math.max(LightTexture.sky(light), LightTexture.sky(windowLight)));
        var metal = buffers.getBuffer(RenderType.solid());
        KineticBlockEntityRenderer.renderRotatingBuffer(be, CachedBuffers.partial(AllPartialModels.SHAFT, state), pose, metal, light);
        if (section != CoolerRadiatorBlock.Section.BOTTOM) return;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - direction.toYRot()));
        pose.translate(-.5, 0, -.5);
        CachedBuffers.partial(RISER, state).light(light).renderInto(pose, metal);
        CachedBuffers.partial(COIL, state).translate(0, 1, 0).light(light).renderInto(pose, metal);
        CachedBuffers.partial(SPRAY, state).translate(0, 2, 0).light(light).renderInto(pose, metal);

        var master = be.owner();
        if (master != null && master.fanCount() > 0 && master.sprayWaterAmount() > 0) {
            float bottom = 2.05f * PIXEL;
            float surface = bottom + 10.8f * PIXEL * master.sprayWaterAmount() / master.sprayWaterCapacity();
            var water = NeoForgeCatnipServices.FLUID_HELPER;
            FluidRenderHelper.renderStillTiledFace(Direction.UP, -1, -1, 2, 2, surface,
                FluidRenderHelper.getFluidBuilder(buffers), pose, light, water.getColor(WATER, null, null),
                water.getStillTextureOrMissing(WATER));
            if (master.spraying() && level.getBlockEntity(be.getBlockPos().above(3)) instanceof CoolingFanBlockEntity fan && fan.getSpeed() != 0) {
                float time = AnimationTickHolder.getRenderTime(level) % 600;
                var drops = buffers.getBuffer(RenderType.solid());
                var drop = CachedBuffers.partial(DROP, state);
                // Four nozzles over each wall rack and one on the transverse feed.
                for (int nozzle = 0; nozzle < 9; nozzle++) {
                    boolean crossFeed = nozzle == 8;
                    float tipX = crossFeed ? 0 : nozzle < 4 ? -5.5f : 21.5f;
                    float tipZ = crossFeed ? -10 : -10 + (nozzle % 4) * 12;
                    for (int strand = 0; strand < 2; strand++) {
                        float age = (time / 20 + nozzle * .38197f + strand * .5f) % 1;
                        float spread = (strand == 0 ? 1 : -1) * age;
                        float x = (tipX + spread * 3.6f) * PIXEL;
                        float z = (tipZ + spread * 1.2f) * PIXEL;
                        float originY = 39.35f * PIXEL;
                        float y = originY - (originY - surface) * age * (.3f + .7f * age);
                        drop.translate(x, y, z).light(light).renderInto(pose, drops);
                    }
                }
            }
        }
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(RadiatorBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(1, 0, 1).expandTowards(0, 2, 0);
    }
}
