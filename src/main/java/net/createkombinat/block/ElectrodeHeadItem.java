package net.createkombinat.block;

import net.createkombinat.registry.CEElectrolysis;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

public final class ElectrodeHeadItem extends BlockItem {
    public ElectrodeHeadItem(Block block, Properties properties) { super(block, properties); }

    @Override public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        if (context.replacingClickedOnBlock()) return context;
        var basin = context.getClickedPos().relative(context.getClickedFace().getOpposite());
        var level = context.getLevel();
        if (!level.getBlockState(basin).is(CEElectrolysis.CELL.get())) return context;
        var target = basin.above(2);
        if (!level.isEmptyBlock(basin.above()) || !level.isInWorldBounds(target)) return null;
        var raised = BlockPlaceContext.at(context, target, Direction.UP);
        return raised.getClickedPos().equals(target) && raised.canPlace() ? raised : null;
    }
}
