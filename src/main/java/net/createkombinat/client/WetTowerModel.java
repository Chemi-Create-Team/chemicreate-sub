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

/** Inset the exposed perimeter by one pixel. Shared edges keep the full floor and deck. */
final class WetTowerModel extends BakedModelWrapperWithData {
    private record Edge(int x, int z, boolean joinX, boolean joinZ, boolean deck, boolean port) { }
    private static final ModelProperty<Edge> EDGE = new ModelProperty<>();

    WetTowerModel(BakedModel model) { super(model); }

    @Override protected ModelData.Builder gatherModelData(ModelData.Builder builder, BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        boolean deck = state.getBlock() instanceof CoolingFanShroudBlock;
        if (deck) {
            if (state.getValue(CoolingFanShroudBlock.PART) == CoolingFanShroudBlock.Part.NONE) return builder;
            pos = pos.below();
            state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof CoolerRadiatorBlock) || state.getValue(CoolerRadiatorBlock.SECTION) != CoolerRadiatorBlock.Section.TOP) return builder;
        }
        int x = state.getValue(CoolerRadiatorBlock.CELL_X) - 1, z = state.getValue(CoolerRadiatorBlock.CELL_Z) - 1;
        if (x == 0 && z == 0) return builder;
        boolean joinX = x != 0 && CoolerRadiatorBlock.joinsShell(state, level.getBlockState(pos.offset(x,0,0)), x < 0 ? Direction.WEST : Direction.EAST);
        boolean joinZ = z != 0 && CoolerRadiatorBlock.joinsShell(state, level.getBlockState(pos.offset(0,0,z)), z < 0 ? Direction.NORTH : Direction.SOUTH);
        return builder.with(EDGE, new Edge(x, z, joinX, joinZ, deck, state.getValue(CoolerRadiatorBlock.PORT)));
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        var quads = originalModel.getQuads(state, side, random, data, type);
        var edge = data.get(EDGE);
        if (edge == null || quads.isEmpty()) return quads;
        var result = new ArrayList<BakedQuad>(quads.size());
        for (var quad : quads) {
            int[] src = quad.getVertices();
            int stride = src.length / 4;
            String texture = quad.getSprite().contents().name().getPath();
            if (!edge.deck && edge.port && !texture.contains("wet_end_sheet") && !texture.endsWith("wet_zinc")
                && !texture.endsWith("wet_case_steel") && !(texture.endsWith("wet_frame") && quad.getDirection() == Direction.UP && Float.intBitsToFloat(src[1]) == 4.5f / 16)
                && !texture.endsWith("radiator_top")) {
                result.add(quad);
                continue;
            }
            if (edge.joinX && wall(src, stride, 0, edge.x, edge.deck) || edge.joinZ && wall(src, stride, 2, edge.z, edge.deck)) continue;
            int[] v = src.clone();
            for (int i = 0; i < v.length; i += stride) {
                if (!edge.joinX) inset(v, i, edge.x);
                if (!edge.joinZ) inset(v, i + 2, edge.z);
            }
            result.add(new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade()));
        }
        return result;
    }

    private static boolean wall(int[] v, int stride, int axis, int sign, boolean deck) {
        for (int i = 0; i < v.length; i += stride) {
            float at = Float.intBitsToFloat(v[i + axis]);
            if ((sign < 0 ? at : 1 - at) > (deck ? 3.01f : 2.11f) / 16) return false;
            if (deck && Float.intBitsToFloat(v[i + 1]) > 9.01f / 16) return false;
        }
        return true;
    }

    private static void inset(int[] v, int i, int sign) {
        if (sign == 0) return;
        float at = Float.intBitsToFloat(v[i]);
        float distance = (sign < 0 ? at : 1 - at) * 16;
        if (distance < 4) v[i] = Float.floatToRawIntBits(at - sign * (1 - Math.max(0, distance) / 4) / 16);
    }
}
