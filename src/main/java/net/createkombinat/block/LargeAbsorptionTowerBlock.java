package net.createkombinat.block;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.AbsorptionTowerBlockEntity;
import net.createkombinat.block.entity.StackedReactorBlockEntity;
import net.createkombinat.registry.CEReactor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * One storey of the absorption tower: a 2 m chamfered octagon on its centre block, reaching half a block into the ring around it.
 * FACING is the side its half pipes stick out of; PART says where in the stack the storey stands, which picks those pipes and the cap.
 */
public class LargeAbsorptionTowerBlock extends ColumnSectionBlock implements IBE<AbsorptionTowerBlockEntity>, IRotate {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    /** Bottom: wash liquid out of the side. Inlet, the storey above it: gas in. Top: spent gas out of the side, water in on top. */
    public enum Part implements StringRepresentable {
        BOTTOM, INLET, MIDDLE, TOP;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
        public boolean port() { return this != MIDDLE; }
    }

    public LargeAbsorptionTowerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, Part.BOTTOM));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, PART); }

    /** The pipes face the player; a storey set on another storey keeps the tower's side. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        if (state == null) return null;
        var below = context.getLevel().getBlockState(context.getClickedPos().below());
        return state.setValue(FACING, below.is(this) ? below.getValue(FACING) : context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState ringCell(int x, int z) {
        return CEReactor.LARGE_ABSORPTION_RING.get().defaultBlockState().setValue(ColumnRingBlock.FACING, ringFacing(x, z));
    }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!oldState.is(this)) { StackedReactorBlockEntity.changed(level, pos, this);restack(level, pos); }
        else if (oldState.getValue(FACING) != state.getValue(FACING)) restack(level, pos);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level.getBlockEntity(pos) instanceof AbsorptionTowerBlockEntity storey && storey.bottom()) storey.dismantle();
        super.onRemove(state, level, pos, newState, moved);
        if (!newState.is(this)) { StackedReactorBlockEntity.changed(level, pos, this);restack(level, pos.above());restack(level, pos.below()); }
    }

    /** Gives every storey of the stack through {@code pos} its part and the bottom storey's side. */
    private void restack(Level level, BlockPos pos) {
        if (level.isClientSide || !level.getBlockState(pos).is(this)) return;
        BlockPos bottom = pos;
        while (level.getBlockState(bottom.below()).is(this)) bottom = bottom.below();
        Direction facing = level.getBlockState(bottom).getValue(FACING);
        for (BlockPos at = bottom; level.getBlockState(at).is(this); at = at.above()) {
            boolean top = !level.getBlockState(at.above()).is(this);
            Part part = at.equals(bottom) ? Part.BOTTOM : top ? Part.TOP : at.equals(bottom.above()) ? Part.INLET : Part.MIDDLE;
            var state = level.getBlockState(at);
            if (state.getValue(PART) != part || state.getValue(FACING) != facing) level.setBlock(at, state.setValue(PART, part).setValue(FACING, facing), 3);
            // The ports may have moved: pipes beside the ring look again.
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                BlockPos cell = at.offset(x, 0, z);
                level.invalidateCapabilities(cell);
                level.updateNeighborsAt(cell, level.getBlockState(cell).getBlock());
            }
        }
    }

    /** The wrench turns the whole tower's pipes a quarter turn. */
    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        var level = context.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        BlockPos bottom = context.getClickedPos();
        while (level.getBlockState(bottom.below()).is(this)) bottom = bottom.below();
        level.setBlock(bottom, level.getBlockState(bottom).setValue(FACING, state.getValue(FACING).getClockWise()), 3);
        StackedReactorBlockEntity.changed(level, bottom, this);
        return InteractionResult.SUCCESS;
    }

    @Override public Direction.Axis getRotationAxis(BlockState state) { return Direction.Axis.Y; }

    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) { return false; }

    @Override public Class<AbsorptionTowerBlockEntity> getBlockEntityClass() { return AbsorptionTowerBlockEntity.class; }

    @Override public BlockEntityType<? extends AbsorptionTowerBlockEntity> getBlockEntityType() { return CEReactor.ABSORPTION_ENTITY.get(); }
}
