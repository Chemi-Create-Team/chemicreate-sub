package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.platform.NeoForgeCatnipServices;
import net.createmod.catnip.render.CachedBuffers;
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
        if (state.getValue(CoolerRadiatorBlock.SECTION) != CoolerRadiatorBlock.Section.BOTTOM || !state.getValue(CoolerRadiatorBlock.DRIVE)) return;
        var level = be.getLevel();
        Direction direction = state.getValue(CoolerRadiatorBlock.FACING);
        int windowLight = LevelRenderer.getLightColor(level, be.getBlockPos().above().relative(direction.getClockWise(), 2));
        light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(windowLight)),
            Math.max(LightTexture.sky(light), LightTexture.sky(windowLight)));
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - direction.toYRot()));
        pose.translate(-.5, 0, -.5);
        var metal = buffers.getBuffer(RenderType.solid());
        CachedBuffers.partial(RISER, state).light(light).renderInto(pose, metal);
        CachedBuffers.partial(COIL, state).translate(0, 1, 0).light(light).renderInto(pose, metal);
        CachedBuffers.partial(SPRAY, state).translate(0, 2, 0).light(light).renderInto(pose, metal);

        var master = be.owner();
        if (master != null && master.fanCount() > 0 && master.sprayWaterAmount() > 0) {
            float bottom = 2.05f * PIXEL;
            float surface = bottom + 10.8f * PIXEL * master.sprayWaterAmount() / master.sprayWaterCapacity();
            NeoForgeCatnipServices.FLUID_RENDERER.renderFluidBox(WATER, -.98f, bottom, -.98f, 1.98f, surface, 1.98f,
                buffers, pose, light, false, true);
            if (master.spraying() && level.getBlockEntity(be.getBlockPos().above(3)) instanceof CoolingFanBlockEntity fan && fan.getSpeed() != 0) {
                float time = AnimationTickHolder.getRenderTime(level) % 600;
                var drops = buffers.getBuffer(RenderType.solid());
                var drop = CachedBuffers.partial(DROP, state);
                for (int row = 0; row < 3; row++) for (int i = 0; i < 3; i++) {
                    int nozzle = row * 3 + i;
                    for (int strand = 0; strand < 2; strand++) {
                        float age = (time / 20 + nozzle * .38197f + strand * .5f) % 1;
                        float spread = (strand == 0 ? 1 : -1) * age;
                        float x = (-6 + i * 14) * PIXEL + spread * (i == 1 ? .045f : .13f);
                        float z = (-7 + row * 15) * PIXEL + spread * (row == 1 ? -.12f : .08f);
                        float y = 37.75f * PIXEL - (37.75f * PIXEL - surface) * age * (.3f + .7f * age);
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
