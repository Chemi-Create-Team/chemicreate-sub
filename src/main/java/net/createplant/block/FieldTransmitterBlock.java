package net.createplant.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import java.util.EnumMap;
import net.createplant.block.entity.FieldTransmitterBlockEntity;
import net.createplant.dcs.PlantNetworkSavedData;
import net.createplant.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The field transmitter of the plant network: a small housing on the floor, a wall or the ceiling of any block, like a lever. It reads the machine, valve or pipe it
 * is attached to. LINKED shows whether it reads one. The model's display is on the south face of the floor model, toward the player who placed it.
 */
public class FieldTransmitterBlock extends FaceAttachedHorizontalDirectionalBlock implements IBE<FieldTransmitterBlockEntity>, IWrenchable {
    public static final BooleanProperty LINKED=BooleanProperty.create("linked");
    private static final EnumMap<AttachFace,EnumMap<Direction,VoxelShape>> SHAPES=new EnumMap<>(AttachFace.class);
    static {
        for (var face:AttachFace.values()) {
            var shapes=new EnumMap<Direction,VoxelShape>(Direction.class);
            for (var facing:Direction.Plane.HORIZONTAL) shapes.put(facing,face==AttachFace.WALL ? Shapes.or(wall(facing,4,3,15,12,13,16),wall(facing,5,4,11,11,13,15))
                : Shapes.or(turn(face,facing,4,0,4,12,1,12),turn(face,facing,5,1,6,11,11,10)));
            SHAPES.put(face,shapes);
        }
    }

    public FieldTransmitterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(FACE,AttachFace.WALL).setValue(LINKED,false));
    }

    /** A box of the north-facing wall model turned about y like the blockstate's y rotation (north 0, east 90, ...). */
    private static VoxelShape wall(Direction facing,double x1,double y1,double z1,double x2,double y2,double z2) {
        for (int i=0;i<(facing.get2DDataValue()+2)%4;i++) { double a=x1,b=x2;x1=16-z2;x2=16-z1;z1=a;z2=b; }
        return Shapes.box(x1/16,y1/16,z1/16,x2/16,y2/16,z2/16);
    }
    /** A box of the floor model turned like the blockstate turns it: x then y, the way a lever's does. */
    private static VoxelShape turn(AttachFace face,Direction facing,double x1,double y1,double z1,double x2,double y2,double z2) {
        int quarter=facing.get2DDataValue(),down=face==AttachFace.FLOOR ? 0 : face==AttachFace.WALL ? 1 : 2;
        int yaw=face==AttachFace.CEILING ? (quarter+2)%4 : quarter;
        double[] low={x1-8,y1-8,z1-8},high={x2-8,y2-8,z2-8},from={Double.MAX_VALUE,Double.MAX_VALUE,Double.MAX_VALUE},to={-Double.MAX_VALUE,-Double.MAX_VALUE,-Double.MAX_VALUE};
        for (int corner=0;corner<8;corner++) {
            double x=(corner&1)==0 ? low[0] : high[0],y=(corner&2)==0 ? low[1] : high[1],z=(corner&4)==0 ? low[2] : high[2];
            for (int i=0;i<down;i++) { double t=y;y=z;z=-t; }
            for (int i=0;i<yaw;i++) { double t=x;x=-z;z=t; }
            double[] p={x,y,z};
            for (int axis=0;axis<3;axis++) { from[axis]=Math.min(from[axis],p[axis]);to[axis]=Math.max(to[axis],p[axis]); }
        }
        return Shapes.box((from[0]+8)/16,(from[1]+8)/16,(from[2]+8)/16,(to[0]+8)/16,(to[1]+8)/16,(to[2]+8)/16);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) { builder.add(FACING,FACE,LINKED); }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) { return SHAPES.get(state.getValue(FACE)).get(state.getValue(FACING)); }

    /** The supporting block needs a sturdy face toward the transmitter, or a block entity: tanks and machines are often not full faces. */
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        var toward=getConnectedDirection(state);
        var target=pos.relative(toward.getOpposite());
        return level.getBlockState(target).isFaceSturdy(level,target,toward) || level.getBlockEntity(target)!=null;
    }

    /** The block the transmitter is attached to. */
    public BlockPos getTargetPos(BlockState state,BlockPos pos) { return pos.relative(getConnectedDirection(state).getOpposite()); }

    /** Attaches to the clicked block when it can carry the transmitter, else to the first block in the player's line of sight that can. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var toward=new java.util.ArrayList<Direction>();
        toward.add(context.getClickedFace().getOpposite());
        toward.addAll(java.util.Arrays.asList(context.getNearestLookingDirections()));
        for (var direction:toward) {
            var state=direction.getAxis()==Direction.Axis.Y
                ? defaultBlockState().setValue(FACE,direction==Direction.UP ? AttachFace.CEILING : AttachFace.FLOOR).setValue(FACING,context.getHorizontalDirection())
                : defaultBlockState().setValue(FACE,AttachFace.WALL).setValue(FACING,direction.getOpposite());
            if (state.canSurvive(context.getLevel(),context.getClickedPos())) return state;
        }
        return null;
    }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        super.setPlacedBy(level,pos,state,placer,stack);
        if (placer!=null && level.getBlockEntity(pos) instanceof FieldTransmitterBlockEntity be) be.placedBy(placer.getUUID());
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState newState,boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            var data=PlantNetworkSavedData.get(server.getServer());
            var self=GlobalPos.of(level.dimension(),pos);
            var group=data.networkOf(self);
            var tag=group==null ? null : group.nodes.get(self).tag;
            data.unregister(self);
            if (group!=null) net.createplant.dcs.Interlocks.dropped(server.getServer(),group,tag);
            if (group!=null) data.rescan(server,group);
        }
        super.onRemove(state,level,pos,newState,moved);
    }

    @Override public Class<FieldTransmitterBlockEntity> getBlockEntityClass() { return FieldTransmitterBlockEntity.class; }
    @Override public BlockEntityType<? extends FieldTransmitterBlockEntity> getBlockEntityType() { return CEHeating.FIELD_TRANSMITTER_ENTITY.get(); }
    @Override protected com.mojang.serialization.MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() { return simpleCodec(FieldTransmitterBlock::new); }
}
