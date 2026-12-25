package net.createkombinat.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pipes.IAxisPipe;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.createkombinat.block.InstrumentLinkBlock;
import net.createkombinat.block.TowerSurface;
import net.createkombinat.registry.CEHeating;
import net.createkombinat.transport.PipeConnections;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class TowerAttachmentModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Map<Direction, Float>> OFFSETS = new ModelProperty<>();
    private final BakedModel antenna;
    private final BlockState stock;

    private TowerAttachmentModels(BakedModel model, BakedModel antenna, BlockState stock) {
        super(model);
        this.antenna = antenna;
        this.stock = stock;
    }

    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var stock = AllBlocks.STOCK_LINK.get().defaultBlockState()
            .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        var models = event.getModels();
        var antenna = models.get(BlockModelShaper.stateToModelLocation(stock));
        var item = ModelResourceLocation.inventory(CEHeating.INSTRUMENT_LINK.getId());
        models.computeIfPresent(item, (key, model) -> new TowerAttachmentModels(model, antenna, stock));
        for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            var state = block.defaultBlockState();
            boolean link = state.is(CEHeating.INSTRUMENT_LINK.get());
            if (!link && !PipeConnections.pipe(state) && !(block instanceof IAxisPipe) && !(block instanceof PumpBlock)) continue;
            for (var variant : block.getStateDefinition().getPossibleStates())
                models.computeIfPresent(BlockModelShaper.stateToModelLocation(variant),
                    (key, model) -> new TowerAttachmentModels(model, link ? antenna : null, stock));
        }
    }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var original = super.getModelData(level, pos, state, data);
        var offsets = new EnumMap<Direction, Float>(Direction.class);
        if (state.getBlock() instanceof InstrumentLinkBlock) {
            offsets.put(state.getValue(InstrumentLinkBlock.FACING), (float) InstrumentLinkBlock.offset(level, pos, state));
        } else for (var side : Direction.Plane.HORIZONTAL) {
            var target = pos.relative(side);
            var tower = level.getBlockState(target);
            int offset = TowerSurface.offset(level, target, tower, side.getOpposite());
            if (offset >= 0 || !open(state, side) || PipeConnections.isClosed(level, pos, side)) continue;
            // Absorption storeys have an integral half-pipe reaching the cell boundary.
            if (tower.getBlock() instanceof net.createkombinat.block.LargeAbsorptionTowerRingBlock) continue;
            var part = level.getBlockEntity(target);
            if (part == null || part.getLevel() == null || part.getLevel().getCapability(
                net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, target, side.getOpposite()) == null) continue;
            if (tower.getBlock() instanceof net.createkombinat.block.CoolerRadiatorBlock &&
                (!tower.getValue(net.createkombinat.block.CoolerRadiatorBlock.PORT)
                    || tower.getValue(net.createkombinat.block.CoolerRadiatorBlock.FACING) != side.getOpposite())) continue;
            offsets.put(side, -offset / 16f);
        }
        return offsets.isEmpty() ? original : original.derive().with(OFFSETS, offsets).build();
    }

    private static boolean open(BlockState state, Direction side) {
        if (state.getBlock() instanceof IAxisPipe pipe) return pipe.getAxis(state) == side.getAxis();
        if (state.getBlock() instanceof PumpBlock) return PumpBlock.isOpenAt(state, side);
        var property = FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side);
        return state.hasProperty(property) && state.getValue(property);
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        var quads = super.getQuads(state, side, random, data, type);
        var offsets = data.get(OFFSETS);
        if (state != null && offsets == null) return quads;
        var result = new ArrayList<BakedQuad>();
        if (state == null || state.getBlock() instanceof InstrumentLinkBlock) {
            var face = state == null ? Direction.NORTH : state.getValue(InstrumentLinkBlock.FACING);
            float shift = offsets == null ? 0 : offsets.getOrDefault(face, 0f);
            for (var quad : quads) result.add(move(quad, face, shift, false));
            if (side == null && antenna != null && (type == null || type == RenderType.cutout())) {
                for (var quad : antenna.getQuads(stock, null, random, ModelData.EMPTY, null)) {
                    var aerial = aerial(quad, face);
                    if (aerial != null) result.add(move(aerial, face, shift, false));
                }
            }
        } else {
            for (var quad : quads) {
                for (var entry : offsets.entrySet()) quad = move(quad, entry.getKey(), entry.getValue(), true);
                result.add(quad);
            }
        }
        return result;
    }

    private static BakedQuad move(BakedQuad quad, Direction face, float shift, boolean endOnly) {
        if (shift == 0) return quad;
        int[] vertices = quad.getVertices().clone();
        int axis = face.getAxis() == Direction.Axis.X ? 0 : face.getAxis() == Direction.Axis.Y ? 1 : 2;
        int sign = face.getAxisDirection().getStep();
        for (int i = axis; i < vertices.length; i += vertices.length / 4) {
            float value = Float.intBitsToFloat(vertices[i]);
            if (!endOnly || Math.abs(value - (sign > 0 ? 1 : 0)) < .001f)
                vertices[i] = Float.floatToRawIntBits(value + sign * shift);
        }
        return copy(quad, vertices, quad.getDirection());
    }

    // The antenna is the vertical plane at z=10 in the floor-mounted stock link.
    private static BakedQuad aerial(BakedQuad quad, Direction face) {
        int[] vertices = quad.getVertices().clone();
        var rotation = new Quaternionf();
        if (face.getAxis().isVertical()) rotation.rotateX(face == Direction.UP ? (float) Math.PI / 2 : -(float) Math.PI / 2);
        else rotation.rotateY((float) Math.toRadians(180 - face.toYRot()));
        for (int i = 0; i < vertices.length; i += vertices.length / 4) {
            float y = Float.intBitsToFloat(vertices[i + 1]);
            if (y < 6 / 16f - .001f || Math.abs(Float.intBitsToFloat(vertices[i + 2]) - 10 / 16f) > .001f) return null;
            var point = new Vector3f(Float.intBitsToFloat(vertices[i]) - .5f, y - .375f,
                Float.intBitsToFloat(vertices[i + 2]) - .25f).rotate(rotation).add(.5f, .5f, .5f);
            vertices[i] = Float.floatToRawIntBits(point.x);
            vertices[i + 1] = Float.floatToRawIntBits(point.y);
            vertices[i + 2] = Float.floatToRawIntBits(point.z);
        }
        var normal = new Vector3f(quad.getDirection().step()).rotate(rotation);
        return copy(quad, vertices, Direction.getNearest(normal.x, normal.y, normal.z));
    }

    private static BakedQuad copy(BakedQuad quad, int[] vertices, Direction face) {
        return new BakedQuad(vertices, quad.getTintIndex(), face, quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }
}
