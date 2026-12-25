package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import com.simibubi.create.foundation.fluid.FluidRenderer;
import net.createkombinat.block.entity.MaterialPipeBlockEntity;
import net.createkombinat.registry.CETransport;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;

public final class GlassPipeRenderer extends SafeBlockEntityRenderer<MaterialPipeBlockEntity> {
    @Override protected void renderSafe(MaterialPipeBlockEntity pipe, float partial, PoseStack pose,
                                        MultiBufferSource buffers, int light, int overlay) {
        if (!pipe.getBlockState().is(CETransport.GLASS_PIPE.get())) return;
        var transport = pipe.getBehaviour(FluidTransportBehaviour.TYPE);
        if (transport == null) return;
        for (var face : Direction.values()) {
            var flow = transport.getFlow(face);
            if (flow == null || flow.fluid.isEmpty()) continue;
            FluidRenderer.renderFluidStream(flow.fluid, face, 3f/16, flow.progress.getValue(partial),
                flow.inbound, buffers, pose, light);
        }
    }
}
