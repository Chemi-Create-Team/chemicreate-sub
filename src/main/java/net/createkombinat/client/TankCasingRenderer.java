package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.catnip.render.FluidRenderHelper;
import net.createkombinat.block.TankStructure;
import net.createkombinat.block.entity.TankCasingBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** Draws the stored fluid's surface across the tank interior at the height its fill fraction reaches. */
public class TankCasingRenderer implements BlockEntityRenderer<TankCasingBlockEntity> {
    private static final float MIN_DEPTH = 1 / 16f;

    public TankCasingRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(TankCasingBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        TankStructure.Shape shape = be.getShape();
        if (shape == null || be.getLevel() == null) return;
        float offset = shape.diameter() / 2f;
        pose.pushPose();
        pose.translate(shape.origin().getX() - be.getBlockPos().getX() + offset, 0,
            shape.origin().getZ() - be.getBlockPos().getZ() + offset);
        int shellLight = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above(shape.height() + 1));
        TankShell.draw(pose, buffers, shape.diameter(), shape.height() + 1, shellLight, overlay);
        renderFluid(be, partialTick, pose, buffers, overlay, shape);
        pose.popPose();
    }

    private void renderFluid(TankCasingBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                             int overlay, TankStructure.Shape shape) {
        FluidStack fluid = be.getFluid();
        float fill = be.getFluidLevel(partialTick);
        if (fluid.isEmpty() || fill <= 0)
            return;

        int height = shape.height();
        float y = 1 + Math.max(MIN_DEPTH, fill * height);
        BlockPos center = be.getBlockPos();
        // The center floor casing is opaque, so light is sampled in the interior cell holding the surface.
        int surfaceLight = LevelRenderer.getLightColor(be.getLevel(),
            center.above(1 + Math.min(height - 1, (int) (fill * height))));
        int luminosity = fluid.getFluidType().getLightLevel(fluid);
        surfaceLight = LightTexture.pack(Math.max(LightTexture.block(surfaceLight), luminosity),
            LightTexture.sky(surfaceLight));

        IClientFluidTypeExtensions fluidType = IClientFluidTypeExtensions.of(fluid.getFluid());
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
            .apply(FluidStateVisuals.texture(fluid,fluidType.getStillTexture(fluid)));
        int color = fluidType.getTintColor(fluid);
        if(!FluidStateVisuals.hasRenderingExtension(fluid))color=FluidStateVisuals.tint(fluid,color);
        VertexConsumer buffer = FluidRenderHelper.getFluidBuilder(buffers);

        TankShell.liquid(pose, buffer, sprite, shape.diameter(), y, color, surfaceLight, overlay);
    }

    @Override
    public boolean shouldRenderOffScreen(TankCasingBlockEntity be) {
        return be.getShape() != null;
    }

    @Override
    public AABB getRenderBoundingBox(TankCasingBlockEntity be) {
        TankStructure.Shape shape = be.getShape();
        if (shape == null)
            return new AABB(be.getBlockPos());
        BlockPos origin = shape.origin();
        return new AABB(origin.getX(), origin.getY(), origin.getZ(),
            origin.getX() + shape.diameter(), origin.getY() + shape.height() + 1, origin.getZ() + shape.diameter());
    }
}
