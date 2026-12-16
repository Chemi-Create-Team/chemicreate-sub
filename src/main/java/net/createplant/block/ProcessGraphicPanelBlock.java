package net.createplant.block;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.block.IBE;
import java.util.*;
import net.createplant.block.entity.ProcessGraphicPanelBlockEntity;
import net.createplant.registry.CEHeating;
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

/**
 * The process graphic panel: a 2 px plate on a wall. Panels of the same facing that touch in the wall's plane join into one screen of at most 8x6 blocks
 * (2x2 logical slots per block) whose controller is the bottom-left block seen from the front; the controller's entity holds the data and draws the screen.
 */
public class ProcessGraphicPanelBlock extends HorizontalDirectionalBlock implements IBE<ProcessGraphicPanelBlockEntity> {
    public static final int MAX_W=8,MAX_H=6;
    private static final Map<Direction,VoxelShape> SHAPES=Map.of(Direction.NORTH,Block.box(0,0,14,16,16,16),Direction.SOUTH,Block.box(0,0,0,16,16,2),Direction.EAST,Block.box(0,0,0,2,16,16),Direction.WEST,Block.box(14,0,0,16,16,16));

    public ProcessGraphicPanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return simpleCodec(ProcessGraphicPanelBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING); }
    /** Wall only: it is placed on the side of a block and faces away from it. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face=context.getClickedFace();
        return face.getAxis().isHorizontal() ? defaultBlockState().setValue(FACING,face) : null;
    }
    @Override protected BlockState rotate(BlockState state,Rotation rotation) { return state.setValue(FACING,rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state,Mirror mirror) { return state.setValue(FACING,mirror.mirror(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) { return SHAPES.get(state.getValue(FACING)); }

    /** Right-click a slot: its settings screen (with the link tool in hand the tool acts instead). */
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (player.getMainHandItem().getItem() instanceof net.createplant.item.InstrumentLinkToolItem || !(level.getBlockEntity(pos) instanceof ProcessGraphicPanelBlockEntity be) || be.controllerBE()==null) return InteractionResult.PASS;
        var screen=be.controllerBE();
        int node=screen.nodeAt(hit.getLocation());
        if (node<0) return InteractionResult.PASS;
        if (level.isClientSide) net.createplant.client.GraphicNodeScreen.open(screen.getBlockPos(),node);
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
        if (!(state.getBlock() instanceof ProcessGraphicPanelBlock)) return;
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
                if (level.getBlockEntity(at) instanceof ProcessGraphicPanelBlockEntity be) be.setGroup(origin,w,h);
            }
        }
    }

    private static boolean rowFree(Set<BlockPos> free,BlockPos start,Direction right,int w) {
        for (int x=0;x<w;x++) if (!free.contains(start.relative(right,x))) return false;
        return true;
    }

    @Override public Class<ProcessGraphicPanelBlockEntity> getBlockEntityClass() { return ProcessGraphicPanelBlockEntity.class; }
    @Override public BlockEntityType<? extends ProcessGraphicPanelBlockEntity> getBlockEntityType() { return CEHeating.GRAPHIC_PANEL_ENTITY.get(); }
}
