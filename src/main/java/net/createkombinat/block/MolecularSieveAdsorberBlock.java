package net.createkombinat.block;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.MolecularSieveAdsorberBlockEntity;
import net.createkombinat.registry.CEAirSeparation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;

/** The valve skid middle cell (column 1, row 1) of the 3 wide x 1 deep x 3 tall molecular sieve adsorber; it runs the beds. FACING is the front. */
public final class MolecularSieveAdsorberBlock extends HorizontalDirectionalBlock implements IBE<MolecularSieveAdsorberBlockEntity> {
    public static final MapCodec<MolecularSieveAdsorberBlock> CODEC = simpleCodec(MolecularSieveAdsorberBlock::new);
    private static final ThreadLocal<Boolean> REMOVING = ThreadLocal.withInitial(() -> false);

    public MolecularSieveAdsorberBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public Class<MolecularSieveAdsorberBlockEntity> getBlockEntityClass() { return MolecularSieveAdsorberBlockEntity.class; }
    @Override public BlockEntityType<? extends MolecularSieveAdsorberBlockEntity> getBlockEntityType() { return CEAirSeparation.CONTROLLER_ENTITY.get(); }
    @Override public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) { return new ItemStack(CEAirSeparation.ITEM.get()); }

    /** The cell at column {x} (0..2 seen from the front) and row {y} of the machine whose controller is {centre}. */
    public static BlockPos cell(BlockPos centre, Direction facing, int right, int up) {
        return centre.relative(facing.getCounterClockWise(), right).above(up);
    }

    public static MolecularSieveAdsorberBlockEntity machineAt(Level level, BlockPos centre) {
        if (!level.hasChunkAt(centre)) return null;
        return level.getBlockEntity(centre) instanceof MolecularSieveAdsorberBlockEntity machine ? machine : null;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos centre = context.getClickedPos();
        for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) {
            BlockPos pos = cell(centre, facing, right, up);
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)
                || !level.getBlockState(pos).canBeReplaced(context)
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos)) return null;
            BlockState shape = right == 0 && up == 0 ? defaultBlockState().setValue(FACING, facing) : MolecularSieveAdsorberPartBlock.cell(facing, right + 1, up + 1);
            if (!level.isUnobstructed(shape, pos, CollisionContext.empty())) return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /** Builds the whole machine: the controller at {centre} and the eight parts around it. */
    public static void place(Level level, BlockPos centre, Direction facing) {
        BlockState state = CEAirSeparation.MOLECULAR_SIEVE_ADSORBER.get().defaultBlockState().setValue(FACING, facing);
        level.setBlock(centre, state, Block.UPDATE_ALL);
        placeParts(level, centre, state);
    }

    public static void placeParts(Level level, BlockPos centre, BlockState state) {
        Direction facing = state.getValue(FACING);
        for (int right = -1; right <= 1; right++) for (int up = -1; up <= 1; up++) {
            if (right != 0 || up != 0) level.setBlock(cell(centre, facing, right, up), MolecularSieveAdsorberPartBlock.cell(facing, right + 1, up + 1), Block.UPDATE_ALL);
        }
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) placeParts(level, pos, state);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        prepareRemoval(level, pos, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !state.is(next.getBlock())) dismantle(server, pos, pos, state.getValue(FACING));
        super.onRemove(state, level, pos, next, moving);
    }

    static void prepareRemoval(Level level, BlockPos centre, Player player) {
        var machine = player != null && player.isCreative() ? machineAt(level, centre) : null;
        if (machine != null) machine.suppressDrop();
    }

    /** Removes every other cell and drops one item where {removed} stood. */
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
                if (pos.equals(centre) || MolecularSieveAdsorberPartBlock.matches(level.getBlockState(pos), facing, right + 1, up + 1)) level.removeBlock(pos, false);
            }
        } finally {
            REMOVING.remove();
        }
        if (!drop.isEmpty()) popResource(level, removed, drop);
    }
}
