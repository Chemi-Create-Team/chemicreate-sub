package net.createplant.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.Locale;
import net.createmod.catnip.math.VoxelShaper;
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
    private static final VoxelShape CENTER_DECK = Shapes.or(box(0,14,0,16,16,16), box(6.25,9,0,9.75,12.5,16));
    private static final VoxelShaper PLAIN_DECK = VoxelShaper.forHorizontal(CENTER_DECK, Direction.NORTH);
    private static final VoxelShaper BEARING_DECK = VoxelShaper.forHorizontal(Shapes.or(CENTER_DECK,
        box(3,0,3,13,1.5,13), box(6.25,1.5,6.25,9.75,4.5,9.75),
        box(4.75,4.5,4.75,11.25,8.5,11.25), box(2.75,8.5,2.75,13.25,13.5,13.25)), Direction.NORTH);
    private static final VoxelShaper[] LEFT_DRIVE = {
        VoxelShaper.forHorizontal(Shapes.or(box(4,4,6.6,16,6.75,9.4), box(2.25,3,5,7.75,8,11), box(3.5,8,6.5,6.5,16,9.5)), Direction.NORTH),
        VoxelShaper.forHorizontal(Shapes.or(box(3.5,0,6.5,6.5,9,9.5), box(2.25,9,5,7.75,13.5,11), box(7.75,9.5,6.75,16,12,9.25)), Direction.NORTH)
    };
    private static final VoxelShape[][][][] SIDE_SHAPES = sideShapes();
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
        Direction facing = state.getValue(FACING);
        Section section = state.getValue(SECTION);
        var slice = y < 2 && section == Section.MIDDLE ? sliceAt(level, base(pos, state)) : null;
        if (column == Column.CENTER) {
            if (y == 1) return (slice != null && slice.hasFan() ? BEARING_DECK : PLAIN_DECK).get(facing);
            return y == 3 ? box(0,0,0,16,15,16) : Shapes.block();
        }
        Section supports = section;
        if (slice != null && isValidLength(slice.length())) {
            int bayIndex = slice.index() % BAY_LENGTH;
            if (bayIndex == 0) supports = Section.FRONT;
            if (bayIndex == BAY_LENGTH - 1) supports = Section.REAR;
        }
        var frame = SIDE_SHAPES[facing.get2DDataValue()][column == Column.LEFT ? 0 : 1][y][supports.ordinal()];
        if (y < 2 && column == Column.LEFT && (section == Section.FRONT || section == Section.SINGLE))
            return Shapes.or(frame, LEFT_DRIVE[y].get(facing));
        return frame;
    }

    private static ForcedDraftCoolerBlockEntity sliceAt(BlockGetter level, BlockPos pos) {
        if (level instanceof LevelReader reader && !reader.hasChunkAt(pos)) return null;
        return level.getBlockEntity(pos) instanceof ForcedDraftCoolerBlockEntity slice ? slice : null;
    }

    private static VoxelShape[][][][] sideShapes() {
        var shapes = new VoxelShape[4][2][4][Section.values().length];
        for (var facing : Direction.Plane.HORIZONTAL) for (int side = 0; side < 2; side++) {
            Direction edge = side == 0 ? facing.getCounterClockWise() : facing.getClockWise();
            for (Section supports : Section.values()) {
                var layers = shapes[facing.get2DDataValue()][side];
                var floor = Shapes.or(sideBox(edge, 1, 6, 0, 2), sideBox(edge, 2, 4, 2, 4));
                var deck = Shapes.or(box(0,13.5,0,16,16,16), sideBox(edge, .5, 6, 10.5, 13.5));
                for (Direction end : new Direction[]{facing, facing.getOpposite()}) {
                    if (supports != Section.SINGLE && supports != (end == facing ? Section.FRONT : Section.REAR)) continue;
                    boolean east = edge == Direction.EAST || end == Direction.EAST;
                    boolean south = edge == Direction.SOUTH || end == Direction.SOUTH;
                    double x = east ? 11.5 : 1.5, z = south ? 11.5 : 1.5;
                    floor = Shapes.or(floor, box(x,1.25,z,x+3,16,z+3));
                    deck = Shapes.or(deck, box(x,0,z,x+3,11.5,z+3));
                }
                layers[0][supports.ordinal()] = floor;
                layers[1][supports.ordinal()] = deck;
                layers[2][supports.ordinal()] = Shapes.or(sideBox(edge, 0, 2, 8, 10), sideBox(edge, 5, 16, 0, 16));
                layers[3][supports.ordinal()] = sideBox(edge, 5, 16, 0, 15);
            }
        }
        return shapes;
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
