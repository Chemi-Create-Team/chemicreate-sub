package net.createkombinat.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.ReciprocatingCylinderBlockEntity;
import net.createkombinat.registry.CEReciprocating;
import net.createkombinat.thermal.FluidRoutes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The gas chamber beside the compressor: suction above, discharge below. */
public class ReciprocatingCylinderBlock extends Block implements IBE<ReciprocatingCylinderBlockEntity>, IWrenchable {
    // Old standalone cylinders have no horizontal owner.
    public static final DirectionProperty TO_CENTER = DirectionProperty.create("to_center");
    public static final BooleanProperty ROD = BooleanProperty.create("rod");

    public ReciprocatingCylinderBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(TO_CENTER, Direction.UP).setValue(ROD, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TO_CENTER, ROD);
    }

    @Override public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(ROD) ? null : new ReciprocatingCylinderBlockEntity(pos, state);
    }

    @Override public net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return state.getValue(ROD) ? net.minecraft.world.level.block.RenderShape.INVISIBLE : net.minecraft.world.level.block.RenderShape.MODEL;
    }

    @Override public ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult hit,
            net.minecraft.world.level.LevelReader level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        return new ItemStack(CEReciprocating.COMPRESSOR.get());
    }

    private static BlockPos owner(BlockState state, Level level, BlockPos pos) {
        var inward = state.getValue(TO_CENTER);
        if (inward.getAxis().isVertical()) return null;
        var center = pos.relative(inward, state.getValue(ROD) ? 1 : 2);
        var drive = level.getBlockState(center);
        return drive.is(CEReciprocating.COMPRESSOR.get()) && drive.getValue(ReciprocatingCompressorBlock.OPPOSED)
            && ReciprocatingCompressorBlock.cylinderSide(drive, 0).getAxis() == inward.getAxis() ? center : null;
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!level.isClientSide && (player.isCreative() || !player.hasCorrectToolForDrops(state))) {
            var center = owner(state, level, pos);
            if (center != null) level.removeBlock(center, false);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public net.minecraft.world.InteractionResult onWrenched(BlockState state, net.minecraft.world.item.context.UseOnContext context) {
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override public Class<ReciprocatingCylinderBlockEntity> getBlockEntityClass() { return ReciprocatingCylinderBlockEntity.class; }

    @Override public BlockEntityType<? extends ReciprocatingCylinderBlockEntity> getBlockEntityType() { return CEReciprocating.CYLINDER_ENTITY.get(); }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        FluidRoutes.changed(level);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof ReciprocatingCylinderBlockEntity cylinder) cylinder.release();
        if (!state.is(next.getBlock()) && !level.isClientSide) {
            var center = owner(state, level, pos);
            if (center != null) level.destroyBlock(center, true);
        }
        super.onRemove(state, level, pos, next, moving);
        FluidRoutes.changed(level);
    }
}
