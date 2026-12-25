package net.createkombinat.block;

import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.ReductionFurnaceBlockEntity;
import net.createkombinat.block.entity.ReductionPortBlockEntity;
import net.createkombinat.registry.CEReduction;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ReductionFurnaceBlock extends Block implements IBE<ReductionFurnaceBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape NORTH = Shapes.or(box(0, 4, 0, 16, 12, 16), box(2, 2, 0, 14, 14, 16),
        box(4, 0, 0, 12, 16, 16));
    private static final VoxelShape EAST = Shapes.or(box(0, 4, 0, 16, 12, 16), box(0, 2, 2, 16, 14, 14),
        box(0, 0, 4, 16, 16, 12));

    public ReductionFurnaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, LIT);
    }

    @Override public Class<ReductionFurnaceBlockEntity> getBlockEntityClass() { return ReductionFurnaceBlockEntity.class; }
    @Override public BlockEntityType<ReductionFurnaceBlockEntity> getBlockEntityType() { return CEReduction.ENTITY.get(); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getHorizontalDirection().getOpposite();
        var level = context.getLevel();
        for (int i = 1; i <= 2; i++) {
            var pos = context.getClickedPos().relative(facing.getOpposite(), i);
            if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.getBlockState(pos).canBeReplaced(context) || !level.isUnobstructed(part(facing, i), pos, CollisionContext.empty())
                || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos)) return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    public static BlockState part(Direction facing, int index) {
        return (index == 1 ? CEReduction.BARREL : CEReduction.REAR).get().defaultBlockState().setValue(FACING, facing);
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) return;
        var facing = state.getValue(FACING);
        for (int i = 1; i <= 2; i++) level.setBlockAndUpdate(pos.relative(facing.getOpposite(), i), part(facing, i));
        if (level.getBlockEntity(pos) instanceof ReductionFurnaceBlockEntity furnace) furnace.loadKit(stack);
        for (int i = 0; i <= 2; i++) level.invalidateCapabilities(pos.relative(facing.getOpposite(), i));
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.getDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof ReductionFurnaceBlockEntity furnace)
            for (var stack : drops) if (stack.is(asItem())) furnace.saveKit(stack);
        return drops;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (hit.getDirection() != state.getValue(FACING)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReductionFurnaceBlockEntity furnace && furnace.complete()) {
            level.setBlockAndUpdate(pos, state.cycle(OPEN).setValue(LIT, false));
            level.invalidateCapabilities(pos);
            furnace.setChanged();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide && !level.restoringBlockSnapshots) {
            if (level.getBlockEntity(pos) instanceof ReductionFurnaceBlockEntity furnace) furnace.dropOutput();
            level.invalidateCapabilities(pos);
            var facing = state.getValue(FACING);
            for (int i = 1; i <= 2; i++) {
                var at = pos.relative(facing.getOpposite(), i);
                if (level.getBlockState(at) == part(facing, i)) level.removeBlock(at, false);
            }
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shell(state);
    }

    private static VoxelShape shell(BlockState state) {
        return state.getValue(FACING).getAxis() == Direction.Axis.X ? EAST : NORTH;
    }

    public static final class Part extends Block implements IBE<ReductionPortBlockEntity> {
        private final int index;
        public Part(Properties properties, int index) {
            super(properties);
            this.index = index;
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shell(state);
        }

        @Override public Class<ReductionPortBlockEntity> getBlockEntityClass() { return ReductionPortBlockEntity.class; }
        @Override public BlockEntityType<ReductionPortBlockEntity> getBlockEntityType() { return CEReduction.PORT_ENTITY.get(); }
        public int index() { return index; }

        @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
            if (player.isCreative() && level.getBlockEntity(pos.relative(state.getValue(FACING), index)) instanceof ReductionFurnaceBlockEntity furnace)
                furnace.suppressKitDrop();
            return super.playerWillDestroy(level, pos, state, player);
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!state.is(next.getBlock()) && !level.isClientSide && !level.restoringBlockSnapshots) {
                var facing = state.getValue(FACING);
                var front = pos.relative(facing, index);
                if (level.getBlockState(front).is(CEReduction.FURNACE.get()) && level.getBlockEntity(front) instanceof ReductionFurnaceBlockEntity furnace
                    && furnace.getBlockState().getValue(FACING) == facing)
                    level.destroyBlock(front, !furnace.skipKitDrop());
            }
            super.onRemove(state, level, pos, next, moving);
        }
    }
}
