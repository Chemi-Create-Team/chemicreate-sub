package net.createplant.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.Locale;
import net.createplant.block.entity.ForcedDraftCoolerBlockEntity;
import net.createplant.block.entity.ForcedDraftCoolerPortBlockEntity;
import net.createplant.registry.CEForcedDraftCooler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

import static net.createplant.block.ForcedDraftCoolerBlock.*;

public final class ForcedDraftCoolerPartBlock extends Block implements EntityBlock, IWrenchable {
    public enum Column implements StringRepresentable {
        LEFT, CENTER, RIGHT;
        public int offset() { return ordinal() - 1; }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final EnumProperty<Column> COLUMN = EnumProperty.create("column", Column.class);
    public static final IntegerProperty LAYER = IntegerProperty.create("layer", 0, 3);
    private static final ThreadLocal<Boolean> REMOVING = ThreadLocal.withInitial(() -> false);
    public ForcedDraftCoolerPartBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SECTION, Section.SINGLE)
            .setValue(CLOSED, false).setValue(COLUMN, Column.CENTER).setValue(LAYER, 0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SECTION, CLOSED, COLUMN, LAYER);
    }
    public static BlockState cell(Direction facing, Column column, int layer) {
        return CEForcedDraftCooler.PART.get().defaultBlockState().setValue(FACING, facing).setValue(COLUMN, column).setValue(LAYER, layer);
    }
    public static BlockPos base(BlockPos pos, BlockState state) {
        return pos.below(state.getValue(LAYER)).relative(state.getValue(FACING).getClockWise(), -state.getValue(COLUMN).offset());
    }
    public static boolean matches(BlockState state, Direction facing, Column column, int layer) {
        return state.is(CEForcedDraftCooler.PART.get()) && state.getValue(FACING) == facing
            && state.getValue(COLUMN) == column && state.getValue(LAYER) == layer;
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(COLUMN) == Column.CENTER && state.getValue(LAYER) == 2 ? new ForcedDraftCoolerPortBlockEntity(pos, state) : null;
    }
    @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) { return CEForcedDraftCooler.COOLER.toStack(); }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos source, boolean moving) {
        if (!level.isClientSide && state.getValue(LAYER) == 3) {
            BlockPos anchor = base(pos, state);
            if (level.hasChunkAt(anchor) && level.getBlockEntity(anchor) instanceof ForcedDraftCoolerBlockEntity slice)
                slice.queueSignalCheck();
        }
    }
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        prepareRemoval(level, base(pos, state), player);
        return super.playerWillDestroy(level, pos, state, player);
    }
    static void prepareRemoval(Level level, BlockPos base, Player player) {
        if (player != null && player.isCreative() && level.getBlockEntity(base) instanceof ForcedDraftCoolerBlockEntity be) be.suppressDrop();
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !state.is(next.getBlock())) dismantle(server, pos, base(pos, state), state.getValue(FACING));
        super.onRemove(state, level, pos, next, moving);
    }
    static void dismantle(ServerLevel level, BlockPos removed, BlockPos base, Direction facing) {
        // A deliberate dismantle can straddle a chunk border. Read the adjoining column even
        // when unloaded, so a later chunk load cannot leave eleven orphaned parts or a second kit.
        if (REMOVING.get() || level.restoringBlockSnapshots || !(level.getBlockEntity(base) instanceof ForcedDraftCoolerBlockEntity slice)
            || slice.getBlockState().getValue(FACING) != facing) return;
        ItemStack kit = slice.droppedKit();
        slice.invalidateBank();
        REMOVING.set(true);
        try {
            for (int y = 0; y < 4; y++) for (Column column : Column.values()) {
                BlockPos pos = base.relative(facing.getClockWise(), column.offset()).above(y);
                if (pos.equals(removed)) continue;
                if (pos.equals(base) || matches(level.getBlockState(pos), facing, column, y)) level.removeBlock(pos, false);
            }
        } finally {
            REMOVING.remove();
        }
        for (Direction side : new Direction[] { facing, facing.getOpposite() }) {
            BlockPos next = base.relative(side);
            if (level.hasChunkAt(next) && level.getBlockEntity(next) instanceof ForcedDraftCoolerBlockEntity neighbour) neighbour.requestRefresh();
        }
        if (!kit.isEmpty()) popResource(level, removed, kit);
    }
    static InteractionResult wrenchRemove(UseOnContext context, BlockPos base) {
        Level level = context.getLevel();
        if (!level.isClientSide) {
            prepareRemoval(level, base, context.getPlayer());
            level.destroyBlock(context.getClickedPos(), false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) { return wrenchRemove(context, base(context.getClickedPos(), state)); }
    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) { return InteractionResult.PASS; }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int y = state.getValue(LAYER);
        Column column = state.getValue(COLUMN);
        if (column == Column.CENTER) return y == 1 ? box(0,13,0,16,16,16) : box(0,0,0,16,y == 3 ? 15 : 16,16);
        Direction edge = state.getValue(FACING).getClockWise();
        if (column == Column.LEFT) edge = edge.getOpposite();
        VoxelShape post = sideBox(edge, 1.5, 4.5, 0, 16);
        return switch (y) {
            case 0 -> Shapes.or(post, sideBox(edge, 0, 7, 0, 3));
            case 1 -> Shapes.or(post, box(0,13,0,16,16,16));
            case 2 -> Shapes.or(sideBox(edge, 0, 2, 8, 10), sideBox(edge, 5, 16, 0, 16));
            default -> sideBox(edge, 5, 16, 0, 15);
        };
    }
    private static VoxelShape sideBox(Direction edge, double near, double far, double bottom, double top) {
        return switch (edge) {
            case WEST -> box(near,bottom,0,far,top,16);
            case EAST -> box(16-far,bottom,0,16-near,top,16);
            case NORTH -> box(0,bottom,near,16,top,far);
            default -> box(0,bottom,16-far,16,top,16-near);
        };
    }
}
