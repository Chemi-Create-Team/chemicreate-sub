package net.createkombinat.block;

import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** The clicked spot is the bottom-middle cell of the machine, so the controller stands one block higher, in the centre. */
public final class CentrifugalTurbomachineItem extends BlockItem {
    public CentrifugalTurbomachineItem(Block block, Properties properties) { super(block, properties); }

    @Override public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        var centre = context.getClickedPos().above();
        var raised = BlockPlaceContext.at(context, centre, Direction.UP);
        return raised.getClickedPos().equals(centre) ? raised : null;
    }
}
