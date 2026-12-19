package net.createkombinat.block;

import com.mojang.serialization.MapCodec;
import net.createkombinat.block.entity.MolecularSieveAdsorberPartBlockEntity;
import net.createkombinat.registry.CEAirSeparation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** One of the eight outer cells of the molecular sieve adsorber. X is the column seen from the front (0 vessel A, 1 valve skid, 2 vessel B), Y the row (0 bottom). The two skid cells without the controller carry gas ports. */
public final class MolecularSieveAdsorberPartBlock extends Block implements EntityBlock {
    public static final MapCodec<MolecularSieveAdsorberPartBlock> CODEC = simpleCodec(MolecularSieveAdsorberPartBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty X = IntegerProperty.create("x", 0, 2), Y = IntegerProperty.create("y", 0, 2);

    public MolecularSieveAdsorberPartBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(X, 0).setValue(Y, 0));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    public static BlockState cell(Direction facing, int x, int y) {
        return CEAirSeparation.PART.get().defaultBlockState().setValue(FACING, facing).setValue(X, x).setValue(Y, y);
    }

    public static boolean matches(BlockState state, Direction facing, int x, int y) {
        return state.is(CEAirSeparation.PART.get()) && state.getValue(FACING) == facing && state.getValue(X) == x && state.getValue(Y) == y;
    }

    /** The controller (skid middle cell) of the machine this cell belongs to. */
    public static BlockPos centre(BlockPos pos, BlockState state) {
        return MolecularSieveAdsorberBlock.cell(pos, state.getValue(FACING), 1 - state.getValue(X), 1 - state.getValue(Y));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, X, Y); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(X) == 1 && state.getValue(Y) != 1 ? new MolecularSieveAdsorberPartBlockEntity(pos, state) : null;
    }

    @Override public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) { return new ItemStack(CEAirSeparation.ITEM.get()); }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        MolecularSieveAdsorberBlock.prepareRemoval(level, centre(pos, state), player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !state.is(next.getBlock())) MolecularSieveAdsorberBlock.dismantle(server, pos, centre(pos, state), state.getValue(FACING));
        super.onRemove(state, level, pos, next, moving);
    }
}
