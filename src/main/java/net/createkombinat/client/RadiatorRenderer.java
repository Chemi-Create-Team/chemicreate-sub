package net.createkombinat.client;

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
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.entity.CoolingFanBlockEntity;
import net.createkombinat.block.entity.RadiatorBlockEntity;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;

/** Moving parts and circulating water of a packed evaporative cooling cell. */
public final class RadiatorRenderer extends SafeBlockEntityRenderer<RadiatorBlockEntity> {
    private static final PartialModel DROP = part("drop");
    private static final FluidStack WATER = new FluidStack(Fluids.WATER, 1);
    private static final float PIXEL = 1f / 16;
    private static final int[] SPRAY_X = {-9, 1, 15, 25};
    private static final int[] SPRAY_Z = {-9, 1, 15, 25};

    public RadiatorRenderer(BlockEntityRendererProvider.Context context) { }
    public static void init() { RadiatorBlockEntity.setOpenSprayClientTick(OpenTowerRain::tick); }

    private static PartialModel part(String name) {
        return PartialModel.of(CreateKombinat.location("block/cooler_radiator/" + name));
    }

    @Override protected void renderSafe(RadiatorBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        if (!state.getValue(CoolerRadiatorBlock.DRIVE)) return;
        var section = state.getValue(CoolerRadiatorBlock.SECTION);
        if (section == CoolerRadiatorBlock.Section.NONE) return;
        var level = be.getLevel();
        Direction direction = state.getValue(CoolerRadiatorBlock.FACING);
        int ambientLight = LevelRenderer.getLightColor(level, be.getBlockPos().above().relative(direction.getClockWise(), 2));
        light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(ambientLight)),
            Math.max(LightTexture.sky(light), LightTexture.sky(ambientLight)));
        var metal = buffers.getBuffer(RenderType.solid());
        pose.pushPose();
        WetTowerModel.transform(pose, section.ordinal() - 1);
        KineticBlockEntityRenderer.renderRotatingBuffer(be, CachedBuffers.partial(AllPartialModels.SHAFT, state), pose, metal, light);
        if (section != CoolerRadiatorBlock.Section.BOTTOM) { pose.popPose(); return; }
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-direction.toYRot()));
        pose.translate(-.5, 0, -.5);
        var master = be.owner();
        if (master != null && master.fanCount() > 0 && (master.sprayWaterAmount() > 0 || master.isOpen() && master.spraying())) {
            int sump = master.isOpen() ? master.sprayWaterCapacity() / 2 : master.sprayWaterAmount();
            float bottom = 4.55f * PIXEL;
            float surface = bottom + 2.1f * PIXEL * sump / master.sprayWaterCapacity();
            var water = NeoForgeCatnipServices.FLUID_HELPER;
            FluidRenderHelper.renderStillTiledFace(Direction.UP, -14.4f * PIXEL, -14.4f * PIXEL, 30.4f * PIXEL, 30.4f * PIXEL, surface,
                FluidRenderHelper.getFluidBuilder(buffers), pose, light, water.getColor(WATER, null, null),
                water.getStillTextureOrMissing(WATER));
            if (!state.is(CEProcessBlocks.OPEN_COOLING_RADIATOR.get()) && master.spraying() && level.getBlockEntity(be.getBlockPos().above(3)) instanceof CoolingFanBlockEntity fan && fan.getSpeed() != 0) {
                float time = AnimationTickHolder.getRenderTime(level) % 600;
                var drops = buffers.getBuffer(RenderType.solid());
                var drop = CachedBuffers.partial(DROP, state);
                float nozzle = 39.24f * PIXEL;
                float sprayDepth = 1.8f * PIXEL;
                for (int col = 0; col < SPRAY_X.length; col++) {
                    for (int row = 0; row < SPRAY_Z.length; row++) {
                        float age = (time / 8 + (col * 4 + row) * .38197f) % 1;
                        float spread = age * .6f;
                        float x = (SPRAY_X[col] + ((row & 1) == 0 ? spread : -spread)) * PIXEL;
                        float z = (SPRAY_Z[row] + ((col & 1) == 0 ? spread : -spread)) * PIXEL;
                        float y = nozzle - sprayDepth * age * age;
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
