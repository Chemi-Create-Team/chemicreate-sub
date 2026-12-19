package net.createkombinat.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** One cell of the plate-fin main heat exchanger stack (bottom = cold end, top = warm end); the top cell's entity runs it. */
public final class PlateFinHeatExchangerBlock extends HorizontalDirectionalBlock implements com.simibubi.create.foundation.block.IBE<net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity> {
    public static final MapCodec<PlateFinHeatExchangerBlock> CODEC = simpleCodec(PlateFinHeatExchangerBlock::new);
    public static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);

    public enum Section implements StringRepresentable {
        BOTTOM, MIDDLE, TOP;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public PlateFinHeatExchangerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SECTION, Section.BOTTOM));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, SECTION); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var below = context.getLevel().getBlockState(context.getClickedPos().below());
        return defaultBlockState().setValue(FACING, below.is(this) ? below.getValue(FACING) : context.getHorizontalDirection().getOpposite());
    }

    private boolean joins(BlockState state, BlockState other) { return other.is(this) && other.getValue(FACING) == state.getValue(FACING); }

    /** Lowest cell BOTTOM, highest TOP, the rest MIDDLE (a lone cell is a bottom). */
    private void assign(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!state.is(this)) return;
        var low = pos; while (joins(state, level.getBlockState(low.below()))) low = low.below();
        int n = 1; while (joins(state, level.getBlockState(low.above(n)))) n++;
        for (int i = 0; i < n; i++) {
            var at = low.above(i); var old = level.getBlockState(at);
            var section = i == 0 ? Section.BOTTOM : i == n - 1 ? Section.TOP : Section.MIDDLE;
            if (old.getValue(SECTION) != section) level.setBlock(at, old.setValue(SECTION, section), 2);
        }
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) { super.onPlace(state, level, pos, old, moved); assign(level, pos); }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) { assign(level, pos.below()); assign(level, pos.above()); }
    }

    @Override public Class<net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity> getBlockEntityClass() { return net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity.class; }
    @Override public net.minecraft.world.level.block.entity.BlockEntityType<? extends net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity> getBlockEntityType() { return net.createkombinat.registry.CEAirSeparation.PLATE_FIN_ENTITY.get(); }
}
