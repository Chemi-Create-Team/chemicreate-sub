package net.createkombinat.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

/** Fan ring and guard around a cooling fan hub. FACING points to the hub (SIDE), or the hub lies at FACING plus its counter-clockwise neighbour (CORNER). */
public class CoolingFanShroudBlock extends Block implements com.simibubi.create.content.equipment.wrench.IWrenchable {
    public enum Part implements StringRepresentable {
        NONE, SIDE, CORNER;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public static final EnumProperty<Part> PART = EnumProperty.create("part",Part.class);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape LOOSE = box(0,0,0,16,2,16);
    private static final VoxelShape[][] SHAPES = new VoxelShape[2][4];
    static {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int corner = 0; corner <= 1; corner++) {
                VoxelShape shape = Shapes.or(roofShape(corner == 1, facing), rotated(new double[]{0,0,0,16,9,3}, facing));
                if (corner == 1) shape = Shapes.or(shape, rotated(new double[]{0,0,0,3,9,16}, facing));
                else shape = Shapes.or(shape, rotated(new double[]{7.46,.1,4.5,8.54,1.57,16}, facing),
                    rotated(new double[]{7.1,1.57,4.5,8.9,2,16}, facing), rotated(new double[]{6.55,0,3,9.45,2.5,4.5}, facing));
                SHAPES[corner][facing.get2DDataValue()] = shape;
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
        return SHAPES[state.getValue(PART) == Part.CORNER ? 1 : 0][state.getValue(FACING).get2DDataValue()];
    }
    /** The hub a shroud is oriented to, or null for a loose one. */
    private static BlockPos hub(BlockState state, BlockPos pos) {
        Part part=state.getValue(PART);
        if (part==Part.NONE) return null;
        Direction facing=state.getValue(FACING);
        return part==Part.SIDE ? pos.relative(facing) : pos.relative(facing).relative(facing.getCounterClockWise());
    }
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos hub=hub(state,pos);
        if (!level.isClientSide && hub!=null && CoolingFanBlock.hasRing(level,hub))
            CoolingFanBlock.breakAssembly(level,hub,player,!player.isCreative() && player.hasCorrectToolForDrops(state));
        return super.playerWillDestroy(level,pos,state,player);
    }
    @Override public ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult target, LevelReader level, BlockPos pos, Player player) {
        return new ItemStack(CEProcessBlocks.SHROUDED_COOLING_FAN.get());
    }
    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) { return InteractionResult.PASS; }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        BlockPos hub=hub(state,context.getClickedPos());
        if (hub!=null && CoolingFanBlock.hasRing(context.getLevel(),hub)) return CEProcessBlocks.COOLING_FAN.get().onSneakWrenched(context.getLevel().getBlockState(hub),new UseOnContext(context.getLevel(),context.getPlayer(),context.getHand(),context.getItemInHand(),
            new net.minecraft.world.phys.BlockHitResult(context.getClickLocation(),context.getClickedFace(),hub,false)));
        return com.simibubi.create.content.equipment.wrench.IWrenchable.super.onSneakWrenched(state,context);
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
