package net.createplant.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

/** Fan ring and guard around a cooling fan hub. FACING points to the hub (SIDE), or the hub lies at FACING plus its counter-clockwise neighbour (CORNER). */
public class CoolingFanShroudBlock extends Block {
    public enum Part implements StringRepresentable {
        NONE, SIDE, CORNER;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public static final EnumProperty<Part> PART = EnumProperty.create("part",Part.class);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape LOOSE = box(0,0,0,16,2,16);
    private static final VoxelShape[][][] SHAPES = new VoxelShape[2][4][4];
    static {
        for (int corner = 0; corner <= 1; corner++) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                VoxelShape roof = roofShape(corner == 1, facing);
                for (int skirts = 0; skirts < 4; skirts++) {
                    VoxelShape shape = roof;
                    if ((skirts & 1) != 0) shape = Shapes.or(shape, rotated(new double[]{0,0,0,16,9,3}, facing));
                    if ((skirts & 2) != 0) shape = Shapes.or(shape, rotated(new double[]{0,0,0,3,9,16}, facing));
                    SHAPES[corner][facing.get2DDataValue()][skirts] = shape;
                }
            }
        }
    }
    private static VoxelShape roofShape(boolean corner, Direction facing) {
        VoxelShape shape = rotated(new double[]{0,9,0,16,11,4}, facing);
        if (corner) shape = Shapes.or(shape, rotated(new double[]{0,9,4,4,11,16}, facing));
        // Slice the circular deck cut-out and raised lip at two model pixels per slice.
        for (int x = 0; x < 16; x += 2) {
            int dx = x + 1 - (corner ? 24 : 8);
            int inner = northEdge(17.5, dx);
            int outer = northEdge(20, dx);
            if (inner > 0) shape = Shapes.or(shape, rotated(new double[]{x,9,0,x+2,10,inner}, facing));
            if (outer < inner) shape = Shapes.or(shape, rotated(new double[]{x,10,outer,x+2,16,inner}, facing));
        }
        return shape;
    }
    private static int northEdge(double radius, int dx) {
        return (int) Math.min(16, Math.round(24 - Math.sqrt(Math.max(0, radius*radius-dx*dx))));
    }
    public CoolingFanShroudBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PART,Part.NONE).setValue(FACING,Direction.SOUTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(PART,FACING); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(PART) == Part.NONE) return LOOSE;
        Direction facing = state.getValue(FACING);
        Direction edge = facing.getOpposite();
        int skirts = joinsRoof(level.getBlockState(pos.relative(edge)), edge.getOpposite()) ? 0 : 1;
        if (state.getValue(PART) == Part.CORNER) {
            Direction cornerEdge = edge.getCounterClockWise();
            if (!joinsRoof(level.getBlockState(pos.relative(cornerEdge)), cornerEdge.getOpposite())) skirts |= 2;
        }
        return SHAPES[state.getValue(PART) == Part.CORNER ? 1 : 0][facing.get2DDataValue()][skirts];
    }
    private boolean joinsRoof(BlockState neighbour, Direction edge) {
        if (!neighbour.is(this) || neighbour.getValue(PART) == Part.NONE) return false;
        Direction first = neighbour.getValue(FACING).getOpposite();
        return first == edge || neighbour.getValue(PART) == Part.CORNER && first.getCounterClockWise() == edge;
    }
    @Override protected boolean skipRendering(BlockState state, BlockState adjacent, Direction face) {
        return joinsRoof(state, face) && joinsRoof(adjacent, face.getOpposite()) || super.skipRendering(state, adjacent, face);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos=context.getClickedPos();
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++)
            if ((dx!=0 || dz!=0) && context.getLevel().getBlockState(pos.offset(dx,0,dz)).getBlock() instanceof CoolingFanBlock)
                return around(defaultBlockState(),dx,dz);
        return defaultBlockState();
    }
    /** Orients a shroud whose hub lies at the given horizontal offset. */
    public static BlockState around(BlockState state, int dx, int dz) {
        if (dx==0 || dz==0) return state.setValue(PART,Part.SIDE).setValue(FACING,Direction.fromDelta(dx,0,dz));
        for (Direction facing:Direction.Plane.HORIZONTAL) {
            Direction next=facing.getCounterClockWise();
            if (facing.getStepX()+next.getStepX()==dx && facing.getStepZ()+next.getStepZ()==dz)
                return state.setValue(PART,Part.CORNER).setValue(FACING,facing);
        }
        return state;
    }
    // Same turn as the blockstate y rotation: south 0, west 90, north 180, east 270.
    private static VoxelShape rotated(double[] r, Direction facing) {
        for (int turn=0;turn<facing.get2DDataValue();turn++)
            r=new double[]{16-r[5],r[1],r[0],16-r[2],r[4],r[3]};
        return box(r[0],r[1],r[2],r[3],r[4],r[5]);
    }
}
