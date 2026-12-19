package net.createkombinat.block;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.block.IBE;
import java.util.*;
import net.createkombinat.block.entity.InstrumentBoardBlockEntity;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.createmod.catnip.math.AngleHelper;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

/**
 * The instrument board: Create's display board model, standing on its own or against a wall. Boards of the same facing that touch in their plane join into one screen of at most 24x12 blocks
 * (2x2 gauge slots per block) whose controller is the bottom-left block seen from the front; the controller's entity holds the frequency, the plant and its layout, and draws the screen.
 */
public class InstrumentBoardBlock extends HorizontalDirectionalBlock implements IBE<InstrumentBoardBlockEntity> {
    public static final int MAX_W=24,MAX_H=12;
    private static final Map<Direction,VoxelShape> SHAPES=Map.of(Direction.NORTH,Block.box(0,0,3,16,16,13),Direction.SOUTH,Block.box(0,0,3,16,16,13),Direction.EAST,Block.box(3,0,0,13,16,16),Direction.WEST,Block.box(3,0,0,13,16,16));

    public InstrumentBoardBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return simpleCodec(InstrumentBoardBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING); }
    /** Its front faces the player who places it; placed against a board it takes that board's facing, so a screen grows easily. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var against=context.getLevel().getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
        return defaultBlockState().setValue(FACING,against.is(this) ? against.getValue(FACING) : context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state,Rotation rotation) { return state.setValue(FACING,rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state,Mirror mirror) { return state.setValue(FACING,mirror.mirror(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) { return SHAPES.get(state.getValue(FACING)); }

    /** Right-click a gauge on the front: its settings screen. */
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (hit.getDirection()!=state.getValue(FACING) || !(level.getBlockEntity(pos) instanceof InstrumentBoardBlockEntity be) || be.controllerBE()==null) return InteractionResult.PASS;
        var screen=be.controllerBE();
        int node=screen.nodeAt(hit.getLocation());
        if (node<0) return InteractionResult.PASS;
        if (level.isClientSide) net.createkombinat.client.GraphicNodeScreen.open(screen.getBlockPos(),node);
        return InteractionResult.SUCCESS;
    }

    // The entity does not exist yet inside onPlace, so grouping runs from a tick scheduled for the next game tick.
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState oldState,boolean moved) {
        if (!level.isClientSide && !oldState.is(this)) level.scheduleTick(pos,this,1);
    }

    /** A removed panel splits the screen: its former neighbours group again. */
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState newState,boolean moved) {
        if (!level.isClientSide && !newState.is(this)) for (var side:neighbours(state)) if (level.getBlockState(pos.relative(side)).is(this)) level.scheduleTick(pos.relative(side),this,1);
        super.onRemove(state,level,pos,newState,moved);
    }

    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) { regroup(level,pos); }

    private static Direction[] neighbours(BlockState state) {
        var right=state.getValue(FACING).getCounterClockWise();
        return new Direction[]{right,right.getOpposite(),Direction.UP,Direction.DOWN};
    }

    /**
     * Splits the panels connected to {@code pos} into rectangles: the lowest, leftmost free panel is a controller, and its rectangle grows right, then up, while every block is a free panel.
     */
    public static void regroup(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        if (!(state.getBlock() instanceof InstrumentBoardBlock)) return;
        var facing=state.getValue(FACING);var right=facing.getCounterClockWise();
        var free=new TreeSet<BlockPos>(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(p->p.getX()*right.getStepX()+p.getZ()*right.getStepZ()));
        var queue=new ArrayDeque<BlockPos>(List.of(pos));
        free.add(pos);
        while (!queue.isEmpty()) {
            var cur=queue.poll();
            for (var side:neighbours(state)) {
                var next=cur.relative(side);
                var other=level.getBlockState(next);
                if (other.is(state.getBlock()) && other.getValue(FACING)==facing && free.add(next)) queue.add(next);
            }
        }
        while (!free.isEmpty()) {
            var origin=free.first();
            int w=1,h=1;
            while (w<MAX_W && free.contains(origin.relative(right,w))) w++;
            while (h<MAX_H && rowFree(free,origin.above(h),right,w)) h++;
            for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
                var at=origin.above(y).relative(right,x);
                free.remove(at);
                if (level.getBlockEntity(at) instanceof InstrumentBoardBlockEntity be) be.setGroup(origin,w,h);
            }
        }
    }

    private static boolean rowFree(Set<BlockPos> free,BlockPos start,Direction right,int w) {
        for (int x=0;x<w;x++) if (!free.contains(start.relative(right,x))) return false;
        return true;
    }

    @Override public Class<InstrumentBoardBlockEntity> getBlockEntityClass() { return InstrumentBoardBlockEntity.class; }
    @Override public BlockEntityType<? extends InstrumentBoardBlockEntity> getBlockEntityType() { return CEHeating.INSTRUMENT_BOARD_ENTITY.get(); }

    /** The two frequency slots, one above the other on the left edge of the controller block (seen from the front). Other blocks of the screen have none. */
    public static class FrequencySlot extends ValueBoxTransform.Dual {
        public FrequencySlot(boolean first) { super(first); }

        @Override public Vec3 getLocalOffset(LevelAccessor level,BlockPos pos,BlockState state) {
            var left=state.getValue(FACING).getClockWise();
            return new Vec3(.5+left.getStepX()*.505,(isFirst() ? 10.5 : 5.5)/16,.5+left.getStepZ()*.505);
        }

        @Override public void rotate(LevelAccessor level,BlockPos pos,BlockState state,PoseStack ms) {
            TransformStack.of(ms).rotateYDegrees(AngleHelper.horizontalAngle(state.getValue(FACING).getClockWise())+180);
        }

        @Override public boolean shouldRender(LevelAccessor level,BlockPos pos,BlockState state) { return level.getBlockEntity(pos) instanceof InstrumentBoardBlockEntity be && be.isController(); }
        @Override public boolean testHit(LevelAccessor level,BlockPos pos,BlockState state,Vec3 localHit) { return shouldRender(level,pos,state) && super.testHit(level,pos,state,localHit); }
        @Override public float getScale() { return .4975f; }
    }
}
