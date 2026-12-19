package net.createkombinat.block;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import java.util.Locale;
import net.createkombinat.block.entity.ForcedDraftCoolerBlockEntity;
import net.createkombinat.registry.CEForcedDraftCooler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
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
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ForcedDraftCoolerBlock extends KineticBlock implements IBE<ForcedDraftCoolerBlockEntity> {
    public enum Section implements StringRepresentable {
        SINGLE, FRONT, MIDDLE, REAR;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);
    public static final BooleanProperty CLOSED = BooleanProperty.create("closed");
    public static final int BAY_LENGTH = 3, MAX_LENGTH = 12;
    public static final BooleanProperty FAN_SHAFT = BooleanProperty.create("fan_shaft");
    private static final VoxelShape FAN_HUB = Shapes.or(box(6,0,6,10,10,10),
        box(4.25,10,4.25,11.75,11.5,11.75), box(3,11.5,3,13,16,13));

    public static boolean isValidLength(int length) {
        return length >= BAY_LENGTH && length <= MAX_LENGTH && length % BAY_LENGTH == 0;
    }

    public ForcedDraftCoolerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SECTION, Section.SINGLE).setValue(CLOSED, false).setValue(FAN_SHAFT, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, SECTION, CLOSED, FAN_SHAFT); }
    @Override public Class<ForcedDraftCoolerBlockEntity> getBlockEntityClass() { return ForcedDraftCoolerBlockEntity.class; }
    @Override public BlockEntityType<? extends ForcedDraftCoolerBlockEntity> getBlockEntityType() { return CEForcedDraftCooler.ENTITY.get(); }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return Direction.Axis.Y; }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == Direction.DOWN && state.getValue(FAN_SHAFT);
    }
    @Override protected boolean areStatesKineticallyEquivalent(BlockState previous, BlockState next) {
        return super.areStatesKineticallyEquivalent(previous, next) && previous.getValue(FAN_SHAFT) == next.getValue(FAN_SHAFT);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos base = context.getClickedPos();
        for (int y = 0; y < 4; y++) for (var column : ForcedDraftCoolerPartBlock.Column.values()) {
            BlockPos part = base.relative(facing.getClockWise(), column.offset()).above(y);
            if (!level.isInWorldBounds(part) || !level.getWorldBorder().isWithinBounds(part) || !level.hasChunkAt(part)
                || !level.getBlockState(part).canBeReplaced(context)
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), part)) return null;
            BlockState shape = y == 0 && column.offset() == 0 ? defaultBlockState().setValue(FACING, facing)
                : ForcedDraftCoolerPartBlock.cell(facing, column, y);
            if (!level.isUnobstructed(shape, part, CollisionContext.empty())) return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    public static void placeParts(Level level, BlockPos base, BlockState state) {
        Direction facing = state.getValue(FACING);
        for (int y = 0; y < 4; y++) for (var column : ForcedDraftCoolerPartBlock.Column.values()) {
            if (y == 0 && column.offset() == 0) continue;
            BlockPos part = base.relative(facing.getClockWise(), column.offset()).above(y);
            level.setBlock(part, ForcedDraftCoolerPartBlock.cell(facing, column, y), Block.UPDATE_ALL);
        }
        if (!level.isClientSide && level.getBlockEntity(base) instanceof ForcedDraftCoolerBlockEntity slice) slice.refresh();
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof ForcedDraftCoolerBlockEntity slice) slice.loadFromItem(stack);
            placeParts(level, pos, state);
        }
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FAN_SHAFT) ? FAN_HUB : Shapes.empty();
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        ForcedDraftCoolerPartBlock.prepareRemoval(level, pos, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !state.is(next.getBlock()))
            ForcedDraftCoolerPartBlock.dismantle(server, pos, pos, state.getValue(FACING));
        super.onRemove(state, level, pos, next, moving);
    }

    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) { return InteractionResult.PASS; }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        return ForcedDraftCoolerPartBlock.wrenchRemove(context, context.getClickedPos());
    }
}
