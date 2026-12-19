package net.createkombinat.block;

import com.simibubi.create.foundation.block.IBE;
import java.util.EnumMap;
import net.createkombinat.block.entity.DcsTerminalBlockEntity;
import net.createkombinat.client.DcsClient;
import net.createkombinat.registry.CEHeating;
import net.createkombinat.registry.CEWorldFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The DCS terminal: a 2 px plate on the floor, a wall or the ceiling with a 2x2 grid of gauge slots on its front. Slot 0 is top-left, 1 top-right, 2 bottom-left, 3 bottom-right,
 * seen from the front; the model is the floor plate (its top toward +z, so its right is -x), turned like a lever.
 */
public class DcsTerminalBlock extends FaceAttachedHorizontalDirectionalBlock implements IBE<DcsTerminalBlockEntity> {
    private static final EnumMap<AttachFace,EnumMap<Direction,VoxelShape>> SHAPES=new EnumMap<>(AttachFace.class);
    static {
        for (var face:AttachFace.values()) {
            var shapes=new EnumMap<Direction,VoxelShape>(Direction.class);
            for (var facing:Direction.Plane.HORIZONTAL) shapes.put(facing,plate(turn(face,facing)));
            SHAPES.put(face,shapes);
        }
    }

    public DcsTerminalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(FACE,AttachFace.WALL));
    }

    /** The turn the blockstate gives the floor model (x then y, like the blockstate file), as the renderer applies it. */
    public static Quaternionf turn(BlockState state) { return turn(state.getValue(FACE),state.getValue(FACING)); }

    private static Quaternionf turn(AttachFace face,Direction facing) {
        int quarter=(facing.get2DDataValue()+2)%4; // north 0, east 1, south 2, west 3, as the blockstate's y
        float x=face==AttachFace.FLOOR ? 0 : face==AttachFace.WALL ? 90 : 180,y=(face==AttachFace.CEILING ? quarter+2 : quarter)*90;
        return new Quaternionf().rotateYXZ(-(float)Math.toRadians(y),-(float)Math.toRadians(x),0);
    }

    /** The 16 x 2 x 16 floor plate turned by {@code rotation}. */
    private static VoxelShape plate(Quaternionf rotation) {
        var low=new Vector3f(1,1,1).mul(Float.MAX_VALUE);
        var high=new Vector3f(1,1,1).mul(-Float.MAX_VALUE);
        for (int corner=0;corner<8;corner++) {
            var p=new Vector3f((corner&1)==0 ? -.5f : .5f,(corner&2)==0 ? -.5f : -.5f+2/16f,(corner&4)==0 ? -.5f : .5f);
            rotation.transform(p);
            low.min(p);high.max(p);
        }
        return net.minecraft.world.phys.shapes.Shapes.box(low.x+.5,low.y+.5,low.z+.5,high.x+.5,high.y+.5,high.z+.5);
    }

    /** The side the slots are on. */
    public static Direction front(BlockState state) { return state.getValue(FACE)==AttachFace.WALL ? state.getValue(FACING) : state.getValue(FACE)==AttachFace.FLOOR ? Direction.UP : Direction.DOWN; }

    /** The slot under a point of the front face, 0 to 3; {@code hit} is in world coordinates. */
    public static int slotAt(BlockState state,BlockPos pos,Vec3 hit) {
        var local=new Vector3f((float)(hit.x-pos.getX()-.5),(float)(hit.y-pos.getY()-.5),(float)(hit.z-pos.getZ()-.5));
        turn(state).conjugate().transform(local);
        return (local.z<0 ? 2 : 0)+(local.x<0 ? 1 : 0);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) { builder.add(FACING,FACE); }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) { return SHAPES.get(state.getValue(FACE)).get(state.getValue(FACING)); }

    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        var toward=getConnectedDirection(state);
        var target=pos.relative(toward.getOpposite());
        return level.getBlockState(target).isFaceSturdy(level,target,toward) || level.getBlockEntity(target)!=null;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var toward=new java.util.ArrayList<Direction>();
        toward.add(context.getClickedFace().getOpposite());
        toward.addAll(java.util.Arrays.asList(context.getNearestLookingDirections()));
        for (var direction:toward) {
            var state=direction.getAxis()==Direction.Axis.Y
                ? defaultBlockState().setValue(FACE,direction==Direction.UP ? AttachFace.CEILING : AttachFace.FLOOR).setValue(FACING,context.getHorizontalDirection().getOpposite())
                : defaultBlockState().setValue(FACE,AttachFace.WALL).setValue(FACING,direction.getOpposite());
            if (state.canSurvive(context.getLevel(),context.getClickedPos())) return state;
        }
        return null;
    }

    /** Right-clicking a filled slot opens the P&ID screen on the client; a slot with no network says so. */
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (hit.getDirection()!=front(state) || !(level.getBlockEntity(pos) instanceof DcsTerminalBlockEntity terminal)) return InteractionResult.PASS;
        int slot=slotAt(state,pos,hit.getLocation());
        if (!terminal.slots[slot].present) return InteractionResult.PASS;
        if (terminal.slots[slot].network==null) player.displayClientMessage(Component.translatable("dcs.create_kombinat.terminal.no_network"),true);
        else if (level.isClientSide) DcsClient.openPid(pos,slot);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** One item per filled slot: a slot cannot be taken out alone. */
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState newState,boolean moved) {
        // ponytail: you can't remove one slot alone; upgrade later via wrench.
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof DcsTerminalBlockEntity terminal) {
            for (var slot:terminal.slots) {
                if (!slot.present) continue;
                var drop=new ItemStack(CEHeating.DCS_TERMINAL.asItem());
                if (slot.network!=null) drop.set(CEWorldFluids.PLANT_NETWORK_ID.get(),slot.network);
                net.minecraft.world.Containers.dropItemStack(level,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,drop);
            }
        }
        super.onRemove(state,level,pos,newState,moved);
    }

    @Override public Class<DcsTerminalBlockEntity> getBlockEntityClass() { return DcsTerminalBlockEntity.class; }
    @Override public BlockEntityType<? extends DcsTerminalBlockEntity> getBlockEntityType() { return CEHeating.DCS_TERMINAL_ENTITY.get(); }
    @Override protected com.mojang.serialization.MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() { return simpleCodec(DcsTerminalBlock::new); }
}
