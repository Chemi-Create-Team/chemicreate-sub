package net.createkombinat.client;

import com.simibubi.create.foundation.model.BakedModelWrapperWithData;
import java.util.ArrayList;
import java.util.List;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.CoolingFanShroudBlock;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** Scale around the assembled tower base. Shared edges keep the full floor and deck. */
final class WetTowerModel extends BakedModelWrapperWithData {
    private record Edge(int x, int z, boolean joinX, boolean joinZ, boolean deck, int layer) { }
    // The louver jamb spans 0.68 px and overlaps the slat ends at 0.57 px.
    private static final float JAMB = .681f / 16;
    private static final ModelProperty<Edge> EDGE = new ModelProperty<>();

    WetTowerModel(BakedModel model) { super(model); }

    @Override protected ModelData.Builder gatherModelData(ModelData.Builder builder, BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        boolean deck = !(state.getBlock() instanceof CoolerRadiatorBlock);
        if (deck) {
            if (state.getBlock() instanceof CoolingFanShroudBlock && state.getValue(CoolingFanShroudBlock.PART) == CoolingFanShroudBlock.Part.NONE) return builder;
            pos = pos.below();
            state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof CoolerRadiatorBlock) || state.getValue(CoolerRadiatorBlock.SECTION) != CoolerRadiatorBlock.Section.TOP) return builder;
        }
        int x = state.getValue(CoolerRadiatorBlock.CELL_X) - 1, z = state.getValue(CoolerRadiatorBlock.CELL_Z) - 1;
        boolean joinX = x != 0 && CoolerRadiatorBlock.joinsShell(state, level.getBlockState(pos.offset(x,0,0)), x < 0 ? Direction.WEST : Direction.EAST);
        boolean joinZ = z != 0 && CoolerRadiatorBlock.joinsShell(state, level.getBlockState(pos.offset(0,0,z)), z < 0 ? Direction.NORTH : Direction.SOUTH);
        return builder.with(EDGE, new Edge(x, z, joinX, joinZ, deck, deck ? 3 : state.getValue(CoolerRadiatorBlock.SECTION).ordinal() - 1));
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        var quads = originalModel.getQuads(state, side, random, data, type);
        var edge = data.get(EDGE);
        if (edge == null || quads.isEmpty()) return quads;
        boolean alongX = !edge.deck && state.getValue(CoolerRadiatorBlock.FACING).getAxis() == Direction.Axis.X;
        boolean intakeX = edge.joinX && alongX && edge.z != 0 && !edge.joinZ;
        boolean intakeZ = edge.joinZ && !edge.deck && !alongX && edge.x != 0 && !edge.joinX;
        var result = new ArrayList<BakedQuad>(quads.size());
        for (var quad : quads) {
            int[] src = quad.getVertices();
            int stride = src.length / 4;
            if (edge.joinX && wall(src, stride, 0, edge.x, edge.deck, intakeX) || edge.joinZ && wall(src, stride, 2, edge.z, edge.deck, intakeZ)) continue;
            int[] v = src.clone();
            for (int i = 0; i < v.length; i += stride) {
                scale(v, i, edge.x, .5f, edge.joinX, intakeX);
                scale(v, i + 1, edge.layer, 0, false, false);
                scale(v, i + 2, edge.z, .5f, edge.joinZ, intakeZ);
            }
            result.add(new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade()));
        }
        return result;
    }

    private static boolean wall(int[] v, int stride, int axis, int sign, boolean deck, boolean intake) {
        float farthest = 0;
        for (int i = 0; i < v.length; i += stride) {
            float at = Float.intBitsToFloat(v[i + axis]);
            farthest = Math.max(farthest, sign < 0 ? at : 1 - at);
            if (farthest > (deck ? 3.01f : 2.11f) / 16) return false;
            if (deck && Float.intBitsToFloat(v[i + 1]) > 9.01f / 16) return false;
        }
        return !intake || farthest > JAMB || farthest < .00001f;
    }

    static final float SCALE = 46f / 48;

    static void transform(com.mojang.blaze3d.vertex.PoseStack pose, int layer) {
        pose.translate(.5, -layer, .5);
        pose.scale(SCALE, SCALE, SCALE);
        pose.translate(-.5, layer, -.5);
    }

    private static void scale(int[] v, int i, int cell, float pivot, boolean joined, boolean intake) {
        float at = Float.intBitsToFloat(v[i]);
        float relative = at + cell - pivot;
        if (joined && relative * cell >= 1.49999f - (intake ? JAMB : 0)) return;
        v[i] = Float.floatToRawIntBits(relative * SCALE + pivot - cell);
    }
}
