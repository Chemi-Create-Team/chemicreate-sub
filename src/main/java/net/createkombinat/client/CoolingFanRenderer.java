package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.CoolingFanBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** The bearing and four braces stay fixed while the eight blades turn with the shaft. */
public class CoolingFanRenderer extends KineticBlockEntityRenderer<CoolingFanBlockEntity> {
    public static final PartialModel ROTOR = PartialModel.of(ResourceLocation.fromNamespaceAndPath(CreateKombinat.MOD_ID, "block/cooling_fan/rotor"));
    public static final PartialModel BLADES = PartialModel.of(ResourceLocation.fromNamespaceAndPath(CreateKombinat.MOD_ID, "block/cooling_fan/blades"));
    public CoolingFanRenderer(BlockEntityRendererProvider.Context context) { super(context); }
    /** Partial models must exist before the first model bake. */
    public static void init() { }
    @Override protected void renderSafe(CoolingFanBlockEntity be, float partialTicks, PoseStack pose,
        MultiBufferSource buffers, int light, int overlay) {
        int throatLight = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(throatLight)),
            Math.max(LightTexture.sky(light), LightTexture.sky(throatLight)));
        pose.pushPose();
        var below = be.getLevel().getBlockState(be.getBlockPos().below());
        if (below.getBlock() instanceof net.createkombinat.block.CoolerRadiatorBlock
            && below.getValue(net.createkombinat.block.CoolerRadiatorBlock.SECTION) == net.createkombinat.block.CoolerRadiatorBlock.Section.TOP)
            WetTowerModel.transform(pose, 3);
        var buffer = buffers.getBuffer(RenderType.solid());
        renderRotatingBuffer(be, CachedBuffers.partial(ROTOR, be.getBlockState()), pose, buffer, light);
        renderRotatingBuffer(be, CachedBuffers.partial(BLADES, be.getBlockState()), pose, buffer, light);
        pose.popPose();
    }
    @Override public boolean shouldRenderOffScreen(CoolingFanBlockEntity be) { return true; }
}
