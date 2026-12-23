package net.createkombinat.block;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;

/** Body of one independently driven, plumbed 3×3 wet cooling cell. */
public class CoolerRadiatorBlock extends KineticBlock implements IBE<net.createkombinat.block.entity.RadiatorBlockEntity> {
    public enum Section implements StringRepresentable {
        NONE, BOTTOM, MIDDLE, TOP;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public static final EnumProperty<Section> SECTION = EnumProperty.create("section",Section.class);
    public static final IntegerProperty CELL_X = IntegerProperty.create("cell_x",0,2);
    public static final IntegerProperty CELL_Z = IntegerProperty.create("cell_z",0,2);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty BODY = BooleanProperty.create("body");
    public static final BooleanProperty PORT = BooleanProperty.create("port");
    public static final BooleanProperty DRIVE = BooleanProperty.create("drive");
    public static final BooleanProperty OUTLET = BooleanProperty.create("outlet");
    public CoolerRadiatorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BODY,false).setValue(PORT,false).setValue(SECTION,Section.NONE).setValue(FACING,Direction.SOUTH).setValue(DRIVE,false).setValue(OUTLET,false).setValue(CELL_X,1).setValue(CELL_Z,1));
    }
    public static BlockPos layerCenter(BlockPos pos, BlockState state) {
        return pos.offset(1-state.getValue(CELL_X),0,1-state.getValue(CELL_Z));
    }

    public static BlockPos base(BlockPos pos, BlockState state) {
        return layerCenter(pos,state).below(state.getValue(SECTION).ordinal()-1);
    }

    public static BlockState body(BlockState state, Direction front, BlockPos offset) {
        int x=offset.getX(), y=offset.getY(), z=offset.getZ();
        boolean inlet=x==front.getStepX() && z==front.getStepZ();
        boolean outlet=x==-front.getStepX() && z==-front.getStepZ() && y==0;
        boolean port=outlet || inlet && (y==2 || y==0 && !state.is(CEProcessBlocks.OPEN_COOLING_RADIATOR.get()));
        return state.setValue(BODY,true).setValue(SECTION,Section.values()[y+1])
            .setValue(CELL_X,x+1).setValue(CELL_Z,z+1).setValue(DRIVE,x==0 && z==0)
            .setValue(FACING,outlet ? front.getOpposite() : front).setValue(PORT,port).setValue(OUTLET,outlet);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!level.isClientSide && !next.is(this) && state.getValue(BODY)
            && level.getBlockEntity(pos) instanceof net.createkombinat.block.entity.RadiatorBlockEntity radiator)
            radiator.bodyRemoved();
        super.onRemove(state,level,pos,next,moved);
        if (level.isClientSide || next.is(this) || !state.getValue(BODY)) return;
        var center=layerCenter(pos,state);
        if (!pos.equals(center)) {
            var root=level.getBlockState(center);
            if (root.is(this) && root.getValue(BODY) && layerCenter(center,root).equals(center)) level.removeBlock(center,false);
            return;
        }
        for (var at : BlockPos.betweenClosed(center.offset(-1,0,-1),center.offset(1,0,1))) {
            var part=level.getBlockState(at);
            if (part.is(this) && part.getValue(BODY) && layerCenter(at,part).equals(center)) level.removeBlock(at.immutable(),false);
        }
    }

    /** Only matching edge cells of adjacent, aligned towers can share a skin. */
    public static boolean joinsShell(BlockState state, BlockState other, Direction side) {
        if (!other.is(state.getBlock()) || state.getValue(SECTION)==Section.NONE || state.getValue(SECTION)!=other.getValue(SECTION)) return false;
        var front=state.getValue(FACING);
        var facing=other.getValue(FACING);
        // End ports can face backwards. Existing front-to-back rows already share their sump.
        if (front.getAxis()!=facing.getAxis() || side.getAxis()!=front.getAxis() && front!=facing) return false;
        return state.getValue(CELL_X)-other.getValue(CELL_X)==2*side.getStepX()
            && state.getValue(CELL_Z)-other.getValue(CELL_Z)==2*side.getStepZ();
    }

    @Override protected boolean skipRendering(BlockState state, BlockState adjacent, Direction face) {
        if (!adjacent.is(this) || state.getValue(SECTION)==Section.NONE || adjacent.getValue(SECTION)==Section.NONE)
            return false;
        return adjacent.getValue(CELL_X)==state.getValue(CELL_X)+face.getStepX()
            && adjacent.getValue(CELL_Z)==state.getValue(CELL_Z)+face.getStepZ()
            && adjacent.getValue(SECTION).ordinal()==state.getValue(SECTION).ordinal()+face.getStepY();
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(BODY,SECTION,FACING,DRIVE,OUTLET,PORT,CELL_X,CELL_Z); }
    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return Direction.Axis.Y; }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return state.getValue(DRIVE) && face.getAxis()==Direction.Axis.Y;
    }
    @Override protected boolean areStatesKineticallyEquivalent(BlockState oldState, BlockState newState) {
        return oldState.is(this) && newState.is(this) && super.areStatesKineticallyEquivalent(oldState,newState) && oldState.getValue(DRIVE)==newState.getValue(DRIVE);
    }
    @Override public void neighborChanged(BlockState state,Level level,BlockPos pos,Block changed,BlockPos from,boolean moving) {
        super.neighborChanged(state,level,pos,changed,from,moving);
        if(!level.isClientSide && level.getBlockEntity(pos) instanceof net.createkombinat.block.entity.RadiatorBlockEntity radiator) radiator.partChanged(from);
    }
    @Override public InteractionResult onWrenched(BlockState state,UseOnContext context) { return InteractionResult.PASS; }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return IBE.super.newBlockEntity(pos,state); }
    @Override public Class<net.createkombinat.block.entity.RadiatorBlockEntity> getBlockEntityClass() { return net.createkombinat.block.entity.RadiatorBlockEntity.class; }
    @Override public BlockEntityType<? extends net.createkombinat.block.entity.RadiatorBlockEntity> getBlockEntityType() { return CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(); }
}
