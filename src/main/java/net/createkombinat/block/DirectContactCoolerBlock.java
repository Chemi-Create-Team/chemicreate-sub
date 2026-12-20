package net.createkombinat.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** One cell of the direct contact cooler tower (its model draws a 3x3 ring around the cell); the stack assigns its sections and the top cell's entity runs it. */
public final class DirectContactCoolerBlock extends HorizontalDirectionalBlock implements com.simibubi.create.foundation.block.IBE<net.createkombinat.block.entity.DirectContactCoolerBlockEntity> {
    public static final MapCodec<DirectContactCoolerBlock> CODEC = simpleCodec(DirectContactCoolerBlock::new);
    public static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);

    public enum Section implements StringRepresentable {
        BOTTOM, INLET, MIDDLE, TOP;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public DirectContactCoolerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(SECTION, Section.MIDDLE));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, SECTION); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var below = context.getLevel().getBlockState(context.getClickedPos().below());
        return defaultBlockState().setValue(FACING, below.is(this) ? below.getValue(FACING) : context.getHorizontalDirection().getOpposite());
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var section = state.getValue(SECTION);
        boolean top = section == Section.TOP;
        var body = Block.box(-14, 0, -14, 30, top ? 13 : 16, 30);
        if (section == Section.MIDDLE) return body;
        if (top) body = Shapes.or(body, Block.box(3, 13, 3, 13, 16, 13));
        int y = top ? 1 : 3;
        var flange = switch (state.getValue(FACING)) {
            case NORTH -> Block.box(3, y, -16, 13, y + 10, -14);
            case SOUTH -> Block.box(3, y, 30, 13, y + 10, 32);
            case WEST -> Block.box(-16, y, 3, -14, y + 10, 13);
            case EAST -> Block.box(30, y, 3, 32, y + 10, 13);
            default -> throw new IllegalStateException();
        };
        return Shapes.or(body, flange);
    }

    private boolean joins(BlockState state, BlockState other) { return other.is(this) && other.getValue(FACING) == state.getValue(FACING); }

    /** Lowest cell BOTTOM, second INLET, highest TOP, the rest MIDDLE (a pair is bottom and top). */
    private void assign(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!state.is(this)) return;
        var low = pos; while (joins(state, level.getBlockState(low.below()))) low = low.below();
        int n = 1; while (joins(state, level.getBlockState(low.above(n)))) n++;
        for (int i = 0; i < n; i++) {
            var at = low.above(i); var old = level.getBlockState(at);
            var section = i == 0 ? Section.BOTTOM : i == n - 1 ? Section.TOP : i == 1 ? Section.INLET : Section.MIDDLE;
            if (old.getValue(SECTION) != section) level.setBlock(at, old.setValue(SECTION, section), 2);
        }
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) { super.onPlace(state, level, pos, old, moved); assign(level, pos); }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) { assign(level, pos.below()); assign(level, pos.above()); }
    }

    @Override public Class<net.createkombinat.block.entity.DirectContactCoolerBlockEntity> getBlockEntityClass() { return net.createkombinat.block.entity.DirectContactCoolerBlockEntity.class; }
    @Override public net.minecraft.world.level.block.entity.BlockEntityType<? extends net.createkombinat.block.entity.DirectContactCoolerBlockEntity> getBlockEntityType() { return net.createkombinat.registry.CEProcessBlocks.DIRECT_CONTACT_COOLER_ENTITY.get(); }
}
