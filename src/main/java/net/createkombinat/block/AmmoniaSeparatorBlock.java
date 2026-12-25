package net.createkombinat.block;

import java.util.function.Supplier;
import net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity;
import net.createkombinat.block.entity.PlantFluidTankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A one-wide vertical separator with a flat lid and a front sight glass. */
public class AmmoniaSeparatorBlock extends PlantFluidTankBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape[] SHAPES = new VoxelShape[4];
    static {
        // Matches the 24 px octagonal drum (radius 12) and its stepped base; may overhang the block by 4 px.
        for (int ends = 0; ends < 4; ends++) {
            double low = (ends & 1) != 0 ? 4 : 0, high = (ends & 2) != 0 ? 15 : 16;
            var body = octagon(12, low, high);
            if ((ends & 1) != 0) body = Shapes.or(body, octagon(12 * 5.5 / 7, 2.5, 4), octagon(12 * 4 / 7, 1, 2.5), Block.box(4, 0, 4, 12, 1, 12));
            if ((ends & 2) != 0) body = Shapes.or(body, Block.box(4, 15, 4, 12, 16, 12));
            SHAPES[ends] = body.optimize();
        }
    }
    /** Octagon centred on the block with flat-to-centre radius r, approximated by four boxes per quadrant. */
    private static VoxelShape octagon(double r, double low, double high) {
        double diagonal = r * Math.sqrt(2);
        VoxelShape result = Shapes.empty();
        for (int step = 0; step <= 3; step++) {
            double a = r - step * (r - diagonal / 2) / 3, b = diagonal - a;
            result = Shapes.or(result, Block.box(8 - a, low, 8 - b, 8 + a, high, 8 + b), Block.box(8 - b, low, 8 - a, 8 + b, high, 8 + a));
        }
        return result;
    }
    public AmmoniaSeparatorBlock(Properties properties, Supplier<? extends BlockEntityType<? extends PlantFluidTankBlockEntity>> type) {
        super(properties, type, stack -> false);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SHAPE, Shape.PLAIN));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { super.createBlockStateDefinition(builder);builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return super.getStateForPlacement(context).setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(SHAPE, Shape.PLAIN); }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer != null && level.getBlockEntity(pos) instanceof AmmoniaSeparatorBlockEntity part) part.face(placer.getDirection().getOpposite());
    }
    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (context.getClickedFace().getAxis().isHorizontal() && !context.getLevel().isClientSide
            && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof AmmoniaSeparatorBlockEntity part
            && part.getControllerBE() instanceof AmmoniaSeparatorBlockEntity root) root.toggleWindows();
        return InteractionResult.SUCCESS;
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPES[(state.getValue(BOTTOM) ? 1 : 0) | (state.getValue(TOP) ? 2 : 0)]; }
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return getShape(state, level, pos, context); }

    /** Breaking the controller releases its gas and liquid visibly instead of letting them vanish. */
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof AmmoniaSeparatorBlockEntity separator && separator.isController()) separator.vent();
        super.onRemove(state, level, pos, next, moving);
    }
}
