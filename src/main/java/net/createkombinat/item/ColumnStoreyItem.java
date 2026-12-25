package net.createkombinat.item;

import net.createkombinat.block.ColumnRingBlock;
import net.createkombinat.block.entity.AbsorptionTowerBlockEntity;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** A click on a column or its ring adds one storey above the stack. */
public class ColumnStoreyItem extends BlockItem {
    public ColumnStoreyItem(Block block, Properties properties) { super(block, properties); }

    @Override public InteractionResult place(BlockPlaceContext context) {
        if (context.replacingClickedOnBlock() || context.getClickedFace() == Direction.DOWN) return super.place(context);
        var level = context.getLevel();
        var hit = context.getClickedPos().relative(context.getClickedFace().getOpposite());
        var state = level.getBlockState(hit);
        var centre = state.is(getBlock()) ? hit : ColumnRingBlock.centre(level, hit, state);
        if (centre == null || !level.getBlockState(centre).is(getBlock())) return super.place(context);
        int limit = level.getBlockEntity(centre) instanceof FractionatingColumnBlockEntity column
            ? column.getMaxLength(Direction.Axis.Y, 1) : AbsorptionTowerBlockEntity.MAX_STOREYS;
        var top = centre;
        int height = 1;
        while (level.getBlockState(top.below()).is(getBlock())) {
            top = top.below();
            if (++height > limit) return InteractionResult.FAIL;
        }
        top = centre.above();
        while (level.getBlockState(top).is(getBlock())) {
            top = top.above();
            if (++height > limit) return InteractionResult.FAIL;
        }
        if (height >= limit || !level.getBlockState(top).canBeReplaced()) return InteractionResult.FAIL;
        return super.place(BlockPlaceContext.at(context, top, Direction.UP));
    }
}
