package net.createplant.block;

import java.util.EnumMap;
import net.createplant.block.entity.InstrumentPanelBlockEntity;
import net.createplant.registry.CEHeating;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

/**
 * A control panel: a plate on a wall or a slanted desk console on a cabinet, FACING its viewer. Panels side by side with the same facing and
 * attachment join into one board (LEFT and RIGHT are the viewer's sides). The front face is one flat 16 x 16 pixel plane, x from the viewer's
 * left, y from the bottom; on the floor model that plane is tilted back by TILT degrees about its front edge, so y runs up the slope.
 */
public class InstrumentPanelBlock extends Block implements IBE<InstrumentPanelBlockEntity> {
    public enum Attach implements StringRepresentable { FLOOR,WALL;@Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); } }
    /** Hit zones on the front face: centre x, centre y, radius in pixels. */
    public enum Zone {
        METER(8,10,5),MODE(3,3,2),AUTO(8,3,2),ACTION(13,3,2),LAMP(13,14,1.5f);
        public final float x,y,radius;
        Zone(float x,float y,float radius) { this.x=x;this.y=y;this.radius=radius; }
    }
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Attach> ATTACH=EnumProperty.create("attach",Attach.class);
    public static final BooleanProperty LEFT=BooleanProperty.create("left"),RIGHT=BooleanProperty.create("right");
    /** Depth of the wall plate and the height of the desk's front edge, in pixels. */
    public static final int PLATE=4,DESK=9;
    /** The floor face's tilt from the horizontal, in degrees; the generator's model leans its face plane by the same angle. */
    public static final float TILT=22.5f;
    public static final double SIN=Math.sin(Math.toRadians(TILT)),COS=Math.cos(Math.toRadians(TILT));
    private static final java.util.Map<Attach,EnumMap<Direction,VoxelShape>> SHAPES=new EnumMap<>(Attach.class);
    static {
        for (var attach:Attach.values()) {
            var shapes=new EnumMap<Direction,VoxelShape>(Direction.class);
            for (var facing:Direction.Plane.HORIZONTAL) {
                // Modelled facing north: the back is the south side.
                var shape=attach==Attach.WALL ? turn(0,0,16-PLATE,16,16,16,facing) : turn(0,0,14,16,16,16,facing);
                // ponytail: the cabinet is 2 px steps whose tops meet the face plane at the step's back, so a ray at the plane lands within 1 px of it.
                if (attach==Attach.FLOOR) for (int z=0;z<14;z+=2) shape=Shapes.or(shape,turn(0,0,z,16,DESK+(z+2)*SIN/COS,z+2,facing));
                shapes.put(facing,shape.optimize());
            }
            SHAPES.put(attach,shapes);
        }
    }
    private static VoxelShape turn(double x1,double y1,double z1,double x2,double y2,double z2,Direction facing) {
        for (int i=(facing.get2DDataValue()+2)%4;i>0;i--) { double a=16-z2,b=x1,c=16-z1,d=x2;x1=a;z1=b;x2=c;z2=d; }
        return Block.box(x1,y1,z1,x2,y2,z2);
    }

    public InstrumentPanelBlock(Properties properties) { super(properties);registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(ATTACH,Attach.WALL).setValue(LEFT,false).setValue(RIGHT,false)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING,ATTACH,LEFT,RIGHT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face=context.getClickedFace();
        var state=face.getAxis().isHorizontal() ? defaultBlockState().setValue(ATTACH,Attach.WALL).setValue(FACING,face)
            : defaultBlockState().setValue(ATTACH,Attach.FLOOR).setValue(FACING,context.getHorizontalDirection().getOpposite());
        return joined(context.getLevel(),context.getClickedPos(),state);
    }
    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState neighbour,LevelAccessor level,BlockPos pos,BlockPos neighbourPos) { return joined(level,pos,state); }
    private static BlockState joined(LevelAccessor level,BlockPos pos,BlockState state) {
        return state.setValue(LEFT,matches(level.getBlockState(pos.relative(state.getValue(FACING).getClockWise())),state)).setValue(RIGHT,matches(level.getBlockState(pos.relative(state.getValue(FACING).getCounterClockWise())),state));
    }
    private static boolean matches(BlockState other,BlockState state) { return other.is(CEHeating.INSTRUMENT_PANEL.get()) && other.getValue(FACING)==state.getValue(FACING) && other.getValue(ATTACH)==state.getValue(ATTACH); }
    @Override protected BlockState rotate(BlockState state,Rotation rotation) { return state.setValue(FACING,rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state,Mirror mirror) {
        var mirrored=state.setValue(FACING,mirror.mirror(state.getValue(FACING)));
        return mirror==Mirror.NONE ? mirrored : mirrored.setValue(LEFT,state.getValue(RIGHT)).setValue(RIGHT,state.getValue(LEFT));
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) { return SHAPES.get(state.getValue(ATTACH)).get(state.getValue(FACING)); }

    /** The viewer's right-hand direction. */
    public static Direction right(BlockState state) { return state.getValue(FACING).getCounterClockWise(); }
    /** Front-face pixels (x from the viewer's left, y up) of a point given relative to the block's corner; on the floor model a point off the plane is projected onto it. */
    public static float[] face(BlockState state,Vec3 local) {
        var facing=state.getValue(FACING);var right=right(state);
        double dx=local.x-.5,dz=local.z-.5;
        float u=(float)(8+16*(dx*right.getStepX()+dz*right.getStepZ())),depth=(float)(8+16*(dx*facing.getStepX()+dz*facing.getStepZ())),y=(float)(local.y*16);
        return new float[]{u,(float)Math.clamp(state.getValue(ATTACH)==Attach.WALL ? y : (16-depth)*COS+(y-DESK)*SIN,0,16)};
    }
    /** The block-local point of a front-face pixel, on the wall plate or the tilted desk plane. */
    public static Vec3 local(BlockState state,float u,float v) {
        var facing=state.getValue(FACING);var right=right(state);
        double side=(u-8)/16,depth,y;
        if (state.getValue(ATTACH)==Attach.WALL) { depth=(PLATE-8)/16.0;y=v/16; } else { depth=(8-v*COS)/16;y=(DESK+v*SIN)/16; }
        return new Vec3(.5+right.getStepX()*side+facing.getStepX()*depth,y,.5+right.getStepZ()*side+facing.getStepZ()*depth);
    }
    /** The control under a block-local hit point, or null. */
    public static Zone zone(BlockState state,Vec3 local) {
        var p=face(state,local);
        for (var zone:Zone.values()) if (Math.hypot(p[0]-zone.x,p[1]-zone.y)<=zone.radius) return zone;
        return null;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        var zone=zone(state,hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)));
        if (zone==null || zone==Zone.METER || zone==Zone.LAMP || !(level.getBlockEntity(pos) instanceof InstrumentPanelBlockEntity panel)) return InteractionResult.PASS;
        if (!level.isClientSide) panel.operate(zone,player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,net.minecraft.world.InteractionHand hand,BlockHitResult hit) {
        return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected boolean isSignalSource(BlockState state) { return true; }
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction) { return level.getBlockEntity(pos) instanceof InstrumentPanelBlockEntity panel && panel.status().alarming() ? 15 : 0; }
    @Override protected int getDirectSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction) { return getSignal(state,level,pos,direction); }
    @Override public Class<InstrumentPanelBlockEntity> getBlockEntityClass() { return InstrumentPanelBlockEntity.class; }
    @Override public BlockEntityType<? extends InstrumentPanelBlockEntity> getBlockEntityType() { return CEHeating.PANEL_ENTITY.get(); }
}
