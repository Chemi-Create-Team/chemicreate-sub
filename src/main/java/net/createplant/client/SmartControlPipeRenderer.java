package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.createplant.CreatePlant;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The actuator stem rises 0..3 px and the indicator needle sweeps its plate with the valve opening. */
public class SmartControlPipeRenderer extends SafeBlockEntityRenderer<SmartControlPipeBlockEntity> {
    private static final PartialModel STEM = part("valve_stem"), NEEDLE = part("valve_needle");
    private static final float STEM_TRAVEL = 3f / 16, NEEDLE_SWEEP = 120 * Mth.DEG_TO_RAD, HUB_X = 8f / 16, HUB_Y = 10.9f / 16;
    private static PartialModel part(String name) { return PartialModel.of(CreatePlant.location("block/instrument/" + name)); }
    public static void init() { }
    public SmartControlPipeRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(SmartControlPipeBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        float opening = be.shownOpening(partialTicks);
        var vertices = buffers.getBuffer(RenderType.solid());
        turned(STEM, state).translate(0, STEM_TRAVEL * opening, 0).light(light).renderInto(pose, vertices);
        turned(NEEDLE, state).translate(HUB_X, HUB_Y, 0).rotateZ(NEEDLE_SWEEP * (opening - .5f)).translate(-HUB_X, -HUB_Y, 0).light(light).renderInto(pose, vertices);
    }

    /** The partials are authored with the pipe along X and the actuator up; this turns them like the block models of the other axes. */
    private static SuperByteBuffer turned(PartialModel model, BlockState state) {
        var buffer = CachedBuffers.partial(model, state).center();
        switch (state.getValue(BlockStateProperties.AXIS)) {
            case Z -> buffer.rotateY(Mth.HALF_PI);
            case Y -> buffer.rotateY(-Mth.HALF_PI).rotateZ(Mth.HALF_PI);
            default -> { }
        }
        return buffer.uncenter();
    }
}
