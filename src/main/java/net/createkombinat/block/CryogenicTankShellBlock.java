package net.createkombinat.block;

import com.simibubi.create.content.fluids.FluidPropagator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One of the eight cells round a block of a 2 x 2 or 3 x 3 cryogenic tank: invisible, it holds the part of the tank that reaches into it.
 * The four cells beside the tank's flat sides take a pipe on their outer face and pass it to the tank; on a 2 x 2 tank, whose shell ends
 * halfway across the cell, a short pipe then runs from the shell out to that face. Breaking a cell breaks the tank block it belongs to.
 * {@code u} and {@code v} (0 to 2) are the cell's place across the tank, one less than its offset along {@link SizedCryogenicTankBlock#across}.
 */
public class CryogenicTankShellBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    public static final IntegerProperty U = IntegerProperty.create("u", 0, 2);
    public static final IntegerProperty V = IntegerProperty.create("v", 0, 2);
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 2, 3);
    public static final BooleanProperty PIPE = BooleanProperty.create("pipe");
    private static final Map<BlockState, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    public CryogenicTankShellBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X).setValue(U, 0).setValue(V, 1).setValue(SIZE, 2).setValue(PIPE, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(AXIS, U, V, SIZE, PIPE); }

    /** The tank block this cell belongs to. */
    public static BlockPos core(BlockPos pos, BlockState state) {
        return SizedCryogenicTankBlock.cell(pos, state.getValue(AXIS), 1 - state.getValue(U), 1 - state.getValue(V));
    }

    /** The cell's outer face, where a pipe connects: only the four cells beside the tank's flat sides have one. */
    public static Direction outward(BlockState state) {
        int du = state.getValue(U) - 1, dv = state.getValue(V) - 1;
        if ((du == 0) == (dv == 0)) return null;
        Direction[] d = SizedCryogenicTankBlock.across(state.getValue(AXIS));
        return du != 0 ? (du > 0 ? d[0] : d[0].getOpposite()) : (dv > 0 ? d[1] : d[1].getOpposite());
    }

    private static boolean piped(Level level, BlockPos pos, BlockState state) {
        Direction out = outward(state);
        if (out == null) return false;
        BlockPos next = pos.relative(out);
        var pipe = FluidPropagator.getPipe(level, next);
        return pipe != null && pipe.canHaveFlowToward(level.getBlockState(next), out.getOpposite());
    }

    private void refresh(BlockState state, Level level, BlockPos pos) {
        if (level.isClientSide) return;
        if (!(level.getBlockState(core(pos, state)).getBlock() instanceof SizedCryogenicTankBlock)) { level.removeBlock(pos, false); return; }
        boolean pipe = piped(level, pos, state);
        if (pipe != state.getValue(PIPE)) level.setBlock(pos, state.setValue(PIPE, pipe), 3);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this)) refresh(state, level, pos);
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        refresh(state, level, pos);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos core = core(pos, state);
        if (level.getBlockState(core).getBlock() instanceof SizedCryogenicTankBlock) level.destroyBlock(core, !player.getAbilities().instabuild, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return new ItemStack(level.getBlockState(core(pos, state)).getBlock());
    }

    /** The part of the tank in the cell: the half (2 x 2) or nearly all (3 x 3) towards the tank on each axis it is offset along, less at the corners. */
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.computeIfAbsent(state, s -> {
            int du = s.getValue(U) - 1, dv = s.getValue(V) - 1;
            boolean corner = du != 0 && dv != 0, wide = s.getValue(SIZE) == 3;
            double reach = corner ? (wide ? 8 : 3) : (wide ? 14 : 6);
            double[] lo = {0, 0, 0}, hi = {16, 16, 16};
            Direction[] d = SizedCryogenicTankBlock.across(s.getValue(AXIS));
            int[] offset = {du, dv};
            for (int k = 0; k < 2; k++) {
                int axis = d[k].getAxis().ordinal();
                if (offset[k] > 0) hi[axis] = reach;
                else if (offset[k] < 0) lo[axis] = 16 - reach;
            }
            return Shapes.box(lo[0] / 16, lo[1] / 16, lo[2] / 16, hi[0] / 16, hi[1] / 16, hi[2] / 16);
        });
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return CETransport.CRYOGENIC_TANK_SHELL_ENTITY.get().create(pos, state); }
}
