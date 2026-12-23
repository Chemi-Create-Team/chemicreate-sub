package net.createkombinat.item;

import net.createkombinat.block.CoolerRadiatorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** One tower body, anchored at the centre of the bottom layer. The fan remains a separate assembly. */
public final class CoolingTowerItem extends BlockItem {
    public CoolingTowerItem(Block block, Properties properties) { super(block, properties); }

    @Override public InteractionResult place(BlockPlaceContext context) {
        var level = context.getLevel();
        var face = context.getClickedFace();
        var base = context.getClickedPos();
        var hit = base.relative(face.getOpposite());
        var neighbor = level.getBlockState(hit);
        if (face.getAxis().isHorizontal()) {
            base = neighbor.is(getBlock()) && neighbor.getValue(CoolerRadiatorBlock.SECTION) != CoolerRadiatorBlock.Section.NONE
                ? CoolerRadiatorBlock.base(hit, neighbor).relative(face, 3) : base.relative(face);
        } else if (face == Direction.DOWN) base = base.below(2);
        var player = context.getPlayer();
        for (var pos : BlockPos.betweenClosed(base.offset(-1,0,-1), base.offset(1,2,1))) {
            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.getBlockState(pos).canBeReplaced() || player != null && (!level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos, face, context.getItemInHand()))
                || !canPlace(BlockPlaceContext.at(context, pos.immutable(), face), getBlock().defaultBlockState())) return InteractionResult.FAIL;
        }
        return super.place(BlockPlaceContext.at(context, base, face));
    }

    @Override protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        var level = context.getLevel();
        var base = context.getClickedPos();
        var face = context.getClickedFace();
        Direction front = state.getValue(CoolerRadiatorBlock.FACING);
        if (face.getAxis().isHorizontal()) {
            var adjacent = level.getBlockState(base.relative(face.getOpposite(), 3));
            if (adjacent.is(getBlock()) && adjacent.getValue(CoolerRadiatorBlock.DRIVE))
                front = adjacent.getValue(CoolerRadiatorBlock.FACING);
        }
        var previous = new java.util.LinkedHashMap<BlockPos, BlockState>();
        for (var cursor : BlockPos.betweenClosed(base.offset(-1,0,-1), base.offset(1,2,1))) {
            var pos = cursor.immutable();
            var old = level.getBlockState(pos);
            var part = CoolerRadiatorBlock.body(state, front, pos.subtract(base));
            if (!old.canBeReplaced() || !super.placeBlock(BlockPlaceContext.at(context, pos, face), part)) {
                previous.forEach((at, before) -> level.setBlock(at, before, Block.UPDATE_ALL));
                return false;
            }
            previous.put(pos, old);
        }
        return true;
    }
}
