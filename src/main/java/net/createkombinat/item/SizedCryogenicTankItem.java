package net.createkombinat.item;

import net.createkombinat.block.CryogenicTankBlock;
import net.createkombinat.block.CryogenicTankShellBlock;
import net.createkombinat.block.SizedCryogenicTankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Places a fixed-section cryogenic tank block. Set against the end of a tank of the same size it continues that tank's row; otherwise it lies
 * along the way the player looks (stands when looking down), and a 2 x 2 or 3 x 3 tank sits one block out from the face clicked so its body
 * rests against it.
 */
public class SizedCryogenicTankItem extends BlockItem {
    public SizedCryogenicTankItem(SizedCryogenicTankBlock block, Properties properties) { super(block, properties); }

    private SizedCryogenicTankBlock tank() { return (SizedCryogenicTankBlock) getBlock(); }

    /** The tank block of this size that {@code pos} is, or that the shell cell at {@code pos} belongs to; null otherwise. */
    private BlockPos coreAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CryogenicTankShellBlock) pos = CryogenicTankShellBlock.core(pos, state);
        return level.getBlockState(pos).is(getBlock()) ? pos : null;
    }

    private BlockPos against(BlockPlaceContext context) { return context.getClickedPos().relative(context.getClickedFace().getOpposite()); }

    /** The axis of the block about to be placed: the row's when continuing it, else the way the player looks. */
    private Direction.Axis axis(BlockPlaceContext context) {
        BlockPos core = coreAt(context.getLevel(), against(context));
        if (core != null) {
            Direction.Axis axis = context.getLevel().getBlockState(core).getValue(CryogenicTankBlock.RUN_AXIS);
            if (axis == context.getClickedFace().getAxis()) return axis;
        }
        return context.getNearestLookingDirection().getAxis();
    }

    @Override public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        Level level = context.getLevel();
        Direction face = context.getClickedFace();
        BlockPos core = context.replacingClickedOnBlock() ? null : coreAt(level, against(context));
        BlockPos pos = context.getClickedPos();
        if (core != null && level.getBlockState(core).getValue(CryogenicTankBlock.RUN_AXIS) == face.getAxis()) pos = core.relative(face);
        else if (tank().span > 1) {
            Direction.Axis axis = context.getNearestLookingDirection().getAxis();
            if (face.getAxis() != axis) pos = pos.relative(face);
            if (axis != Direction.Axis.Y && !tank().roomAround(level, pos, axis) && tank().roomAround(level, pos.above(), axis)) pos = pos.above();
        }
        if (pos.equals(context.getClickedPos())) return context;
        if (!level.getBlockState(pos).canBeReplaced()) return null;
        return BlockPlaceContext.at(context, pos, face);
    }

    @Override protected BlockState getPlacementState(BlockPlaceContext context) {
        BlockState state = super.getPlacementState(context);
        return state == null ? null : state.setValue(CryogenicTankBlock.RUN_AXIS, axis(context));
    }

    @Override protected boolean canPlace(BlockPlaceContext context, BlockState state) {
        return super.canPlace(context, state) && tank().roomAround(context.getLevel(), context.getClickedPos(), state.getValue(CryogenicTankBlock.RUN_AXIS));
    }
}
