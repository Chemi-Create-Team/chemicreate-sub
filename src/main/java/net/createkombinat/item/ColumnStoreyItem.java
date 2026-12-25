package net.createkombinat.item;

import net.createkombinat.block.ColumnRingBlock;
import net.createkombinat.block.entity.AbsorptionTowerBlockEntity;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A click on a column or its ring adds one storey above the stack. */
public class ColumnStoreyItem extends BlockItem {
    public ColumnStoreyItem(Block block, Properties properties) { super(block, properties); }

    public BlockHitResult placementHit(BlockGetter level, BlockHitResult hit) {
        var pos = hit.getBlockPos();
        if (!level.getBlockState(pos).is(getBlock())) return hit;
        var center = Vec3.atCenterOf(pos);
        var delta = hit.getLocation().subtract(center);
        // The shell reaches 20 px from center. ServerGamePacketListenerImpl accepts only 16 px per axis.
        if (Math.abs(delta.x) <= 1 && Math.abs(delta.z) <= 1) return hit;
        return new BlockHitResult(center.relative(hit.getDirection(), .5), hit.getDirection(), pos, hit.isInside());
    }

    @Override public InteractionResult place(BlockPlaceContext context) {
        // Resolve the tower before BlockItem checks the (possibly occupied) adjacent cell.
        var target = towerTarget(context);
        if (target == null) return InteractionResult.FAIL;
        return super.place(target);
    }

    public BlockPlaceContext towerTarget(BlockPlaceContext context) {
        if (context.replacingClickedOnBlock()) return context;
        var level = context.getLevel();
        var hit = context.getClickedPos().relative(context.getClickedFace().getOpposite());
        var state = level.getBlockState(hit);
        var centre = state.is(getBlock()) ? hit : ColumnRingBlock.centre(level, hit, state);
        if (centre == null || !level.getBlockState(centre).is(getBlock())) return context;
        int limit = level.getBlockEntity(centre) instanceof FractionatingColumnBlockEntity column
            ? column.getMaxLength(Direction.Axis.Y, 1) : AbsorptionTowerBlockEntity.MAX_STOREYS;
        var top = centre;
        int height = 1;
        while (level.getBlockState(top.below()).is(getBlock())) {
            top = top.below();
            if (++height > limit) return null;
        }
        top = centre.above();
        while (level.getBlockState(top).is(getBlock())) {
            top = top.above();
            if (++height > limit) return null;
        }
        if (height >= limit || !level.getBlockState(top).canBeReplaced()) return null;
        return BlockPlaceContext.at(context, top, Direction.UP);
    }
}
