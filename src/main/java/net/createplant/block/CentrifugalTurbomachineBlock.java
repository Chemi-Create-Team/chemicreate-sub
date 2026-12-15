package net.createplant.block;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import java.util.ArrayList;
import net.createplant.block.entity.CentrifugalTurbomachineBlockEntity;
import net.createplant.registry.CEProcessBlocks;
import net.createplant.registry.CETurbomachine;
import net.createplant.thermal.FluidRoutes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The centre cell of the 3x3x1 centrifugal gas compressor or expansion turbine (one block each): the volute casing. It draws the whole model, runs the machine, takes the gas at its eye on the front face and the Create shaft on its back face; the other 8 cells are invisible parts. */
public final class CentrifugalTurbomachineBlock extends KineticBlock implements IBE<CentrifugalTurbomachineBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final ThreadLocal<Boolean> REMOVING = ThreadLocal.withInitial(() -> false);
    /** Solid parts of the model as pixel boxes x0,y0,z0,x1,y1,z1 around the centre cell, facing north: the volute, eye, discharge duct, back boss and flange, and the foot. */
    private static final double[][] MODEL = {
        {-12, -2, 3.7, 28, 18, 12.3}, {-2, -12, 3.7, 18, 28, 12.3}, {-8, -8, 3.7, 24, 24, 12.3},
        {3, 3, 0, 13, 13, 4}, {20, 8, 4, 28, 32, 12}, {19, 30, 3, 29, 32, 13},
        {3.5, 3.5, 12, 12.5, 12.5, 14.5}, {1.5, 1.5, 14.5, 14.5, 14.5, 16}, {1, -16, 1, 15, -14, 15}, {4, -14, 3, 12, -12, 13}};
    /** The compressor's second suction nozzle, opposite the discharge. */
    private static final double[][] SUCTION_NOZZLE = {{-12, 8, 4, -4, 32, 12}, {-13, 30, 3, -3, 32, 13}};
    private final boolean expands;
    private static final VoxelShape[][][] SHAPES = {shapes(false), shapes(true)};

    public CentrifugalTurbomachineBlock(Properties properties, boolean expands) {
        super(properties);
        this.expands = expands;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public boolean expands() { return expands; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public Class<CentrifugalTurbomachineBlockEntity> getBlockEntityClass() { return CentrifugalTurbomachineBlockEntity.class; }
    @Override public BlockEntityType<? extends CentrifugalTurbomachineBlockEntity> getBlockEntityType() { return CETurbomachine.CONTROLLER_ENTITY.get(); }

    /** The cell {right, up} cells from the centre in the machine's own frame (right is to the east when it faces north). */
    public static BlockPos cell(BlockPos centre, Direction facing, int right, int up) {
        return centre.relative(facing.getClockWise(), right).above(up);
    }

    /** The cell {z} cells behind the centre layer; only cells of the old 3x3x3 machine are there. */
    private static BlockPos legacyCell(BlockPos centre, Direction facing, int right, int up, int z) {
        return cell(centre, facing, right, up).relative(facing, -z);
    }

    /** The centre of the machine that the cell at {pos} with offsets {right, up} belongs to. */
    public static BlockPos centre(BlockPos pos, Direction facing, int right, int up) {
        return pos.relative(facing.getClockWise(), -right).below(up);
    }

    public static VoxelShape shape(Direction facing, boolean expands, int right, int up) {
        return SHAPES[expands ? 1 : 0][(facing.get2DDataValue() + 2) & 3][(right + 1) * 3 + up + 1];
    }

    public static CentrifugalTurbomachineBlockEntity machineAt(BlockGetter level, BlockPos centre) {
        if (level instanceof net.minecraft.world.level.LevelReader reader && !reader.hasChunkAt(centre)) return null;
        return level.getBlockEntity(centre) instanceof CentrifugalTurbomachineBlockEntity machine ? machine : null;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos centre = context.getClickedPos();
        for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) {
            BlockPos pos = cell(centre, facing, right, up);
            boolean middle = right == 0 && up == 0;
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)
                || !level.getBlockState(pos).canBeReplaced(context)
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos)) return null;
            BlockState shape = middle ? defaultBlockState().setValue(FACING, facing) : CentrifugalTurbomachinePartBlock.cell(expands, facing, right, up);
            if (!level.isUnobstructed(shape, pos, CollisionContext.empty())) return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /** Builds the whole machine: the controller at {centre} and the 8 parts around it. */
    public static void place(Level level, BlockPos centre, Direction facing, boolean expands) {
        BlockState state = (expands ? CEProcessBlocks.EXPANSION_TURBINE : CEProcessBlocks.CENTRIFUGAL_COMPRESSOR).get().defaultBlockState().setValue(FACING, facing);
        level.setBlock(centre, state, Block.UPDATE_ALL);
        placeParts(level, centre, state);
    }

    /** Builds a compressor. */
    public static void place(Level level, BlockPos centre, Direction facing) { place(level, centre, facing, false); }

    public static void placeParts(Level level, BlockPos centre, BlockState state) {
        Direction facing = state.getValue(FACING);
        boolean expands = ((CentrifugalTurbomachineBlock) state.getBlock()).expands;
        for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) {
            if (right == 0 && up == 0) continue;
            level.setBlock(cell(centre, facing, right, up), CentrifugalTurbomachinePartBlock.cell(expands, facing, right, up), Block.UPDATE_ALL);
        }
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) placeParts(level, pos, state);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape(state.getValue(FACING), expands, 0, 0);
    }

    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) { return face == state.getValue(FACING).getOpposite(); }
    @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) { return CETurbomachine.item(expands); }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        FluidRoutes.changed(level);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        prepareRemoval(level, pos, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !state.is(next.getBlock())) dismantle(server, pos, pos, state.getValue(FACING));
        super.onRemove(state, level, pos, next, moving);
        FluidRoutes.changed(level);
    }

    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) { return InteractionResult.PASS; }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) { return wrenchRemove(context, context.getClickedPos()); }

    static void prepareRemoval(Level level, BlockPos centre, Player player) {
        var machine = player != null && player.isCreative() ? machineAt(level, centre) : null;
        if (machine != null) machine.suppressDrop();
    }

    static InteractionResult wrenchRemove(UseOnContext context, BlockPos centre) {
        Level level = context.getLevel();
        if (!level.isClientSide) {
            prepareRemoval(level, centre, context.getPlayer());
            level.destroyBlock(context.getClickedPos(), false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Removes every other cell of the machine and drops one item where {removed} stood. */
    static void dismantle(ServerLevel level, BlockPos removed, BlockPos centre, Direction facing) {
        if (REMOVING.get() || level.restoringBlockSnapshots) return;
        var machine = machineAt(level, centre);
        if (machine == null || machine.getBlockState().getValue(FACING) != facing) return;
        ItemStack drop = machine.droppedItem();
        machine.release();
        REMOVING.set(true);
        try {
            for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) {
                BlockPos pos = cell(centre, facing, right, up);
                if (pos.equals(removed)) continue;
                if (pos.equals(centre) || CentrifugalTurbomachinePartBlock.matches(level.getBlockState(pos), facing, right, up, 0)) level.removeBlock(pos, false);
            }
        } finally {
            REMOVING.remove();
        }
        if (!drop.isEmpty()) popResource(level, removed, drop);
    }

    /** The cells in front of and behind the centre layer that the old 3x3x3 machine left; they are removed when the machine loads. */
    public static void removeLegacy(ServerLevel level, BlockPos centre, Direction facing) {
        for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) for (int z = -1; z <= 1; z += 2) {
            BlockPos pos = legacyCell(centre, facing, right, up, z);
            if (level.isLoaded(pos) && CentrifugalTurbomachinePartBlock.matches(level.getBlockState(pos), facing, right, up, z)) level.removeBlock(pos, false);
        }
    }

    private static VoxelShape[][] shapes(boolean expands) {
        var all = new VoxelShape[4][9];
        for (int turns = 0; turns < 4; turns++) {
            var boxes = new ArrayList<double[]>();
            for (double[][] part : expands ? new double[][][] {MODEL} : new double[][][] {MODEL, SUCTION_NOZZLE}) for (double[] model : part) {
                double[] b = model.clone();
                for (int turn = 0; turn < turns; turn++) b = new double[] {16 - b[5], b[1], b[0], 16 - b[2], b[4], b[3]};
                boxes.add(b);
            }
            for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) {
                int east = right, south = 0;
                for (int turn = 0; turn < turns; turn++) { int next = -south; south = east; east = next; }
                double[] low = {16 * east, 16 * up, 16 * south};
                VoxelShape shape = Shapes.empty();
                for (double[] b : boxes) {
                    double[] c = new double[6];
                    boolean inside = true;
                    for (int axis = 0; axis < 3; axis++) {
                        c[axis] = Math.max(b[axis], low[axis]) - low[axis];
                        c[axis + 3] = Math.min(b[axis + 3], low[axis] + 16) - low[axis];
                        inside &= c[axis + 3] - c[axis] > 1e-6;
                    }
                    if (inside) shape = Shapes.or(shape, box(c[0], c[1], c[2], c[3], c[4], c[5]));
                }
                all[turns][(right + 1) * 3 + up + 1] = shape;
            }
        }
        return all;
    }
}
