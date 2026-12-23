package net.createkombinat.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** One cell of the direct contact cooler tower (its model draws a 3x3 ring around the cell); the stack assigns its sections and the top cell's entity runs it. */
public final class DirectContactCoolerBlock extends HorizontalDirectionalBlock implements com.simibubi.create.foundation.block.IBE<net.createkombinat.block.entity.DirectContactCoolerBlockEntity> {
    public static final MapCodec<DirectContactCoolerBlock> CODEC = simpleCodec(DirectContactCoolerBlock::new);
    public static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);

    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");

    public enum Section implements StringRepresentable {
        BOTTOM, INLET, MIDDLE, TOP;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public DirectContactCoolerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(SECTION, Section.MIDDLE).setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, SECTION, LEFT, RIGHT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var below = context.getLevel().getBlockState(context.getClickedPos().below());
        return defaultBlockState().setValue(FACING, below.is(this) ? below.getValue(FACING) : context.getHorizontalDirection().getOpposite());
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var section = state.getValue(SECTION);
        boolean top = section == Section.TOP;
        var facing = state.getValue(FACING);
        var left = facing.getCounterClockWise();
        var right = facing.getClockWise();
        int west = extension(state, left, right, Direction.WEST) ? -16 : -15;
        int east = extension(state, left, right, Direction.EAST) ? 32 : 31;
        int north = extension(state, left, right, Direction.NORTH) ? -16 : -15;
        int south = extension(state, left, right, Direction.SOUTH) ? 32 : 31;
        var body = Block.box(west, 0, north, east, top ? 13 : 16, south);
        if (section == Section.MIDDLE) return body;
        if (top) body = Shapes.or(body, Block.box(3, 13, 3, 13, 16, 13));
        int y = top ? 1 : 3;
        var flange = switch (state.getValue(FACING)) {
            case NORTH -> Block.box(3, y, -16, 13, y + 10, -15);
            case SOUTH -> Block.box(3, y, 31, 13, y + 10, 32);
            case WEST -> Block.box(-16, y, 3, -15, y + 10, 13);
            case EAST -> Block.box(31, y, 3, 32, y + 10, 13);
            default -> throw new IllegalStateException();
        };
        return Shapes.or(body, flange);
    }

    private static boolean extension(BlockState state, Direction left, Direction right, Direction side) {
        return side == left && state.getValue(LEFT) || side == right && state.getValue(RIGHT);
    }

    private boolean joins(BlockState state, BlockState other) { return other.is(this) && other.getValue(FACING) == state.getValue(FACING); }

    private boolean shellJoins(BlockState state, BlockState other) {
        return joins(state, other) && other.getValue(SECTION) == state.getValue(SECTION);
    }

    private void refreshShell(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        var state = level.getBlockState(pos);
        if (!state.is(this)) return;
        var facing = state.getValue(FACING);
        var left = pos.relative(facing.getCounterClockWise(), 3);
        var right = pos.relative(facing.getClockWise(), 3);
        var next = state;
        if (level.hasChunkAt(left)) next = next.setValue(LEFT, shellJoins(state, level.getBlockState(left)));
        if (level.hasChunkAt(right)) next = next.setValue(RIGHT, shellJoins(state, level.getBlockState(right)));
        if (next != state) level.setBlock(pos, next, 2);
    }

    public void refreshShellAround(Level level, BlockPos pos, Direction facing) {
        refreshShell(level, pos);
        refreshShell(level, pos.relative(facing.getCounterClockWise(), 3));
        refreshShell(level, pos.relative(facing.getClockWise(), 3));
    }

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

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (level.isClientSide) return;
        if (!old.is(this) || old.getValue(FACING) != state.getValue(FACING)) assign(level, pos);
        if (!old.is(this) || old.getValue(FACING) != state.getValue(FACING) || old.getValue(SECTION) != state.getValue(SECTION))
            refreshShellAround(level, pos, state.getValue(FACING));
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!level.isClientSide && (!next.is(this) || next.getValue(FACING) != state.getValue(FACING))) {
            assign(level, pos.below());
            assign(level, pos.above());
            refreshShellAround(level, pos, state.getValue(FACING));
        }
    }

    @Override public Class<net.createkombinat.block.entity.DirectContactCoolerBlockEntity> getBlockEntityClass() { return net.createkombinat.block.entity.DirectContactCoolerBlockEntity.class; }
    @Override public net.minecraft.world.level.block.entity.BlockEntityType<? extends net.createkombinat.block.entity.DirectContactCoolerBlockEntity> getBlockEntityType() { return net.createkombinat.registry.CEProcessBlocks.DIRECT_CONTACT_COOLER_ENTITY.get(); }
}
