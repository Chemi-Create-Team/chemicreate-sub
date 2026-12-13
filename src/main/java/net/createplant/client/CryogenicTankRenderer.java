package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createplant.CreatePlant;
import net.createplant.block.entity.PlantFluidTankBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The cryogenic tank as a cold evaporator: its blocks draw nothing and the controller stacks the parts written by
 * tools/generate_cryogenic_tank.py for the tank's width: legs and bottom head in the lowest layer, shell layers, the top head, and the
 * meter box on the second layer. A one-block tank is the legs with the head on them.
 */
public class CryogenicTankRenderer extends SafeBlockEntityRenderer<PlantFluidTankBlockEntity> {
    private static final String[] NAMES = {"base", "shell", "top", "lid", "meter"};
    private static final PartialModel[][] PARTS = new PartialModel[3][NAMES.length];
    static {
        for (int w = 0; w < 3; w++)
            for (int i = 0; i < NAMES.length; i++)
                PARTS[w][i] = PartialModel.of(CreatePlant.location("block/cryogenic_tank/ce/w" + (w + 1) + "_" + NAMES[i]));
    }

    public CryogenicTankRenderer(BlockEntityRendererProvider.Context context) { }

    /** Partial models must exist before the first model bake. */
    public static void init() { }

    @Override protected void renderSafe(PlantFluidTankBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!be.isController() || be.getLevel() == null) return;
        int width = Math.max(1, Math.min(3, be.getWidth())), height = Math.max(1, be.getHeight());
        PartialModel[] parts = PARTS[width - 1];
        BlockState state = be.getBlockState();
        VertexConsumer vertices = buffers.getBuffer(RenderType.cutout());
        // The tank's own blocks are dark inside; light it from the air beside its lowest layer.
        BlockPos pos = be.getBlockPos();
        int lit = LevelRenderer.getLightColor(be.getLevel(), pos.relative(Direction.NORTH));
        lit = Math.max(lit, LevelRenderer.getLightColor(be.getLevel(), pos.above(height)));
        double shift = (width - 1) / 2d;
        draw(parts[0], state, pose, vertices, lit, shift, 0, shift);
        if (height == 1) {
            draw(parts[3], state, pose, vertices, lit, shift, 1, shift);
            return;
        }
        for (int y = 1; y < height - 1; y++) draw(parts[1], state, pose, vertices, lit, shift, y, shift);
        draw(parts[2], state, pose, vertices, lit, shift, height - 1, shift);
        if (height >= 3) draw(parts[4], state, pose, vertices, lit, shift, 1, shift - 1);
    }

    private static void draw(PartialModel part, BlockState state, PoseStack pose, VertexConsumer vertices, int light, double x, double y, double z) {
        CachedBuffers.partial(part, state).translate(x, y, z).light(light).renderInto(pose, vertices);
    }

    @Override public boolean shouldRenderOffScreen(PlantFluidTankBlockEntity be) { return true; }
}
