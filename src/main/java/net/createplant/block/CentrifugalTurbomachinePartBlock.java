package net.createplant.block;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker;
import net.createplant.block.entity.CentrifugalTurbomachineEyeBlockEntity;
import net.createplant.block.entity.CentrifugalTurbomachineOutletBlockEntity;
import net.createplant.registry.CETurbomachine;
import net.createplant.thermal.FluidRoutes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One of the 26 outer cells of the centrifugal turbomachine. The eye cells carry a shaft and a gas inlet, the two top cells of the east column the outlet, those of the west column a second suction nozzle. */
public final class CentrifugalTurbomachinePartBlock extends KineticBlock implements IBE<CentrifugalTurbomachineEyeBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The cell's offset from the centre in the machine's own frame (x to its right, y up, z toward its back), stored 0..2 for -1..1. */
    public static final IntegerProperty X = IntegerProperty.create("x", 0, 2), Y = IntegerProperty.create("y", 0, 2), Z = IntegerProperty.create("z", 0, 2);

    public CentrifugalTurbomachinePartBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(X, 1).setValue(Y, 1).setValue(Z, 1));
    }

    public static BlockState cell(Direction facing, int right, int up, int z) {
        return CETurbomachine.PART.get().defaultBlockState().setValue(FACING, facing).setValue(X, right + 1).setValue(Y, up + 1).setValue(Z, z + 1);
    }

    public static boolean matches(BlockState state, Direction facing, int right, int up, int z) {
        return state.is(CETurbomachine.PART.get()) && state.getValue(FACING) == facing
            && state.getValue(X) == right + 1 && state.getValue(Y) == up + 1 && state.getValue(Z) == z + 1;
    }

    public static BlockPos centre(BlockPos pos, BlockState state) {
        return CentrifugalTurbomachineBlock.centre(pos, state.getValue(FACING), state.getValue(X) - 1, state.getValue(Y) - 1, state.getValue(Z) - 1);
    }

    public static boolean isEye(BlockState state) { return state.getValue(X) == 1 && state.getValue(Y) == 1 && state.getValue(Z) != 1; }

    public static boolean isOutlet(BlockState state) { return state.getValue(X) == 2 && state.getValue(Y) == 2 && state.getValue(Z) != 1; }

    /** The suction header's second nozzle on the volute, opposite the discharge: it fills the same suction as the eye on its side. */
    public static boolean isSuctionBranch(BlockState state) { return state.getValue(X) == 0 && state.getValue(Y) == 2 && state.getValue(Z) != 1; }

    /** The face of an eye cell that is open to the outside: the front eye faces forward, the back eye backward. */
    public static Direction outward(BlockState state) {
        return state.getValue(Z) == 0 ? state.getValue(FACING) : state.getValue(FACING).getOpposite();
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, X, Y, Z); }
    @Override public Class<CentrifugalTurbomachineEyeBlockEntity> getBlockEntityClass() { return CentrifugalTurbomachineEyeBlockEntity.class; }
    @Override public BlockEntityType<? extends CentrifugalTurbomachineEyeBlockEntity> getBlockEntityType() { return CETurbomachine.EYE_ENTITY.get(); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (isEye(state)) return new CentrifugalTurbomachineEyeBlockEntity(pos, state);
        return isOutlet(state) || isSuctionBranch(state) ? new CentrifugalTurbomachineOutletBlockEntity(pos, state) : null;
    }

    /** Only the eyes tick; Create's own ticker would cast the plain outlet entity to a smart one. */
    @Override public <S extends BlockEntity> BlockEntityTicker<S> getTicker(Level level, BlockState state, BlockEntityType<S> type) {
        return type == CETurbomachine.EYE_ENTITY.get() ? new SmartBlockEntityTicker<>() : null;
    }

    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) { return isEye(state) && face == outward(state); }
    @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) { return CETurbomachine.item(); }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CentrifugalTurbomachineBlock.shape(state.getValue(FACING), state.getValue(X) - 1, state.getValue(Y) - 1, state.getValue(Z) - 1);
    }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        FluidRoutes.changed(level);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        CentrifugalTurbomachineBlock.prepareRemoval(level, centre(pos, state), player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !state.is(next.getBlock())) CentrifugalTurbomachineBlock.dismantle(server, pos, centre(pos, state), state.getValue(FACING));
        super.onRemove(state, level, pos, next, moving);
        FluidRoutes.changed(level);
    }

    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) { return InteractionResult.PASS; }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        return CentrifugalTurbomachineBlock.wrenchRemove(context, centre(context.getClickedPos(), state));
    }
}
