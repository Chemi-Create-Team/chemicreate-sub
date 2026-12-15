package net.createplant.block;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker;
import net.createplant.block.entity.CentrifugalTurbomachineShaftBlockEntity;
import net.createplant.block.entity.CentrifugalTurbomachinePortBlockEntity;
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

/** One of the 26 outer cells of the centrifugal compressor or expansion turbine. The eye cell at the front takes or gives the axial gas, the shaft cell at the back a Create shaft, the top cell of the east column at the front the discharge (the turbine's inlet); the compressor's top west cell is a second suction nozzle. */
public final class CentrifugalTurbomachinePartBlock extends KineticBlock implements IBE<CentrifugalTurbomachineShaftBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The cell's offset from the centre in the machine's own frame (x to its right, y up, z toward its back), stored 0..2 for -1..1. */
    public static final IntegerProperty X = IntegerProperty.create("x", 0, 2), Y = IntegerProperty.create("y", 0, 2), Z = IntegerProperty.create("z", 0, 2);
    private final boolean expands;

    public CentrifugalTurbomachinePartBlock(Properties properties, boolean expands) {
        super(properties);
        this.expands = expands;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(X, 1).setValue(Y, 1).setValue(Z, 1));
    }

    public boolean expands() { return expands; }

    public static BlockState cell(boolean expands, Direction facing, int right, int up, int z) {
        return (expands ? CETurbomachine.TURBINE_PART : CETurbomachine.COMPRESSOR_PART).get().defaultBlockState().setValue(FACING, facing).setValue(X, right + 1).setValue(Y, up + 1).setValue(Z, z + 1);
    }

    public static boolean matches(BlockState state, Direction facing, int right, int up, int z) {
        return state.getBlock() instanceof CentrifugalTurbomachinePartBlock && state.getValue(FACING) == facing
            && state.getValue(X) == right + 1 && state.getValue(Y) == up + 1 && state.getValue(Z) == z + 1;
    }

    public static BlockPos centre(BlockPos pos, BlockState state) {
        return CentrifugalTurbomachineBlock.centre(pos, state.getValue(FACING), state.getValue(X) - 1, state.getValue(Y) - 1, state.getValue(Z) - 1);
    }

    /** The axial gas port on the front face: the compressor's suction eye, the turbine's exhaust. */
    public static boolean isEye(BlockState state) { return state.getValue(X) == 1 && state.getValue(Y) == 1 && state.getValue(Z) == 0; }

    /** The back end of the shaft behind the bearing housing, where the Create shaft joins. */
    public static boolean isShaft(BlockState state) { return state.getValue(X) == 1 && state.getValue(Y) == 1 && state.getValue(Z) == 2; }

    /** The tangential nozzle of the volute on its top face: the compressor's discharge, the turbine's inlet. */
    public static boolean isDischarge(BlockState state) { return state.getValue(X) == 2 && state.getValue(Y) == 2 && state.getValue(Z) == 0; }

    /** The suction header's second nozzle on the volute, opposite the discharge: it fills the same suction as the eye. Only the compressor has it. */
    public static boolean isSuctionBranch(BlockState state) { return state.getValue(X) == 0 && state.getValue(Y) == 2 && state.getValue(Z) == 0 && !((CentrifugalTurbomachinePartBlock) state.getBlock()).expands; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, X, Y, Z); }
    @Override public Class<CentrifugalTurbomachineShaftBlockEntity> getBlockEntityClass() { return CentrifugalTurbomachineShaftBlockEntity.class; }
    @Override public BlockEntityType<? extends CentrifugalTurbomachineShaftBlockEntity> getBlockEntityType() { return CETurbomachine.SHAFT_ENTITY.get(); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (isShaft(state)) return new CentrifugalTurbomachineShaftBlockEntity(pos, state);
        return isEye(state) || isDischarge(state) || isSuctionBranch(state) ? new CentrifugalTurbomachinePortBlockEntity(pos, state) : null;
    }

    /** Only the shaft ticks; Create's own ticker would cast the plain port entity to a smart one. */
    @Override public <S extends BlockEntity> BlockEntityTicker<S> getTicker(Level level, BlockState state, BlockEntityType<S> type) {
        return type == CETurbomachine.SHAFT_ENTITY.get() ? new SmartBlockEntityTicker<>() : null;
    }

    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) { return isShaft(state) && face == state.getValue(FACING).getOpposite(); }
    @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) { return CETurbomachine.item(expands); }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CentrifugalTurbomachineBlock.shape(state.getValue(FACING), expands, state.getValue(X) - 1, state.getValue(Y) - 1, state.getValue(Z) - 1);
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
