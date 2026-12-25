package net.createkombinat.item;

import net.createkombinat.block.CryogenicTankBlock;
import net.createkombinat.block.CryogenicTankShellBlock;
import net.createkombinat.block.SizedCryogenicTankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.InteractionResult;
import net.createkombinat.block.TankCells;
import net.createkombinat.block.entity.SizedCryogenicTankBlockEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Unit tanks inherit the clicked tank's axis. Prefabricated sections use a central block and shell. */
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

    @Override public InteractionResult place(BlockPlaceContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var face = context.getClickedFace();
        if (tank().span != 1 || player == null || player.isShiftKeyDown() || context.replacingClickedOnBlock()
                || !(level.getBlockEntity(against(context)) instanceof SizedCryogenicTankBlockEntity part)
                || !part.getBlockState().is(getBlock()) || face.getAxis() != part.getMainConnectionAxis()
                || com.simibubi.create.content.equipment.symmetryWand.SymmetryWandItem.presentInHotbar(player))
            return super.place(context);

        var root = part.getControllerBE();
        if (root == null || root.getWidth() == 1) return super.place(context);
        int width = root.getWidth();
        if (root.getHeight() >= root.getMaxLength(face.getAxis(), width)) return InteractionResult.FAIL;
        int layer = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? root.getHeight() : -1;
        var placements = new java.util.ArrayList<BlockPlaceContext>();
        for (int u = 0; u < width; u++) for (int v = 0; v < width; v++) {
            BlockPos at = TankCells.at(root, layer, u, v);
            if (!level.hasChunkAt(at) || !level.isInWorldBounds(at) || !level.getWorldBorder().isWithinBounds(at))
                return InteractionResult.FAIL;
            var state = level.getBlockState(at);
            if (state.is(getBlock()) && state.getValue(CryogenicTankBlock.RUN_AXIS) == face.getAxis()) continue;
            var next = BlockPlaceContext.at(context, at, face);
            if (!state.canBeReplaced(next) || !level.mayInteract(player, at)
                    || !player.mayUseItemAt(at, face, context.getItemInHand()) || getPlacementState(next) == null)
                return InteractionResult.FAIL;
            placements.add(next);
        }
        if (placements.isEmpty() || (!player.isCreative() && context.getItemInHand().getCount() < placements.size()))
            return InteractionResult.FAIL;
        InteractionResult result = InteractionResult.FAIL;
        for (var next : placements) {
            result = super.place(next);
            if (!result.consumesAction()) break;
        }
        return result;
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
        return state == null || tank().span == 1 ? state : state.setValue(CryogenicTankBlock.RUN_AXIS, axis(context));
    }

    @Override protected boolean canPlace(BlockPlaceContext context, BlockState state) {
        return super.canPlace(context, state) && tank().roomAround(context.getLevel(), context.getClickedPos(), state.getValue(CryogenicTankBlock.RUN_AXIS));
    }
}
