package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.createmod.catnip.platform.NeoForgeCatnipServices;
import net.createmod.catnip.render.FluidRenderHelper;
import net.createkombinat.block.BatteryChemistry;
import net.createkombinat.block.BatteryTerminalBlock;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

public class BatteryTerminalRenderer extends SafeBlockEntityRenderer<BatteryTerminalBlockEntity> {
    public BatteryTerminalRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(BatteryTerminalBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var fluid = be.electrolyte().getFluid();
        if (fluid.isEmpty()) return;
        float fraction = Math.min(1f, (float) fluid.getAmount() / BatteryChemistry.ELECTROLYTE_PER_BANK);
        boolean alongX = be.getBlockState().getValue(BatteryTerminalBlock.FACING).getAxis() == Direction.Axis.Z;
        float x = (alongX ? 1.1f : 5.1f) / 16;
        float z = (alongX ? 5.1f : 1.1f) / 16;
        float bottom = 1f / 16;
        float top = bottom + fraction * 7.85f / 16;
        var translucent = new VertexConsumerWrapper(FluidRenderHelper.getFluidBuilder(buffers)) {
            @Override public VertexConsumer setColor(int r, int g, int b, int a) {
                parent.setColor(r, g, b, a / 2);
                return this;
            }
        };
        NeoForgeCatnipServices.FLUID_RENDERER.renderFluidBox(fluid, x, bottom, z, 1 - x, top, 1 - z, translucent, pose, light, false, true);
    }
}
