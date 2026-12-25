package net.createkombinat.item;

import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.CoolerRadiatorBlock.Section;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** One 3×3 tower layer, anchored at its centre. The fan remains a separate assembly. */
public final class CoolingTowerItem extends BlockItem {
    public CoolingTowerItem(Block block, Properties properties) { super(block, properties); }

    @Override public InteractionResult place(BlockPlaceContext context) {
        var level = context.getLevel();
        var face = context.getClickedFace();
        var base = context.getClickedPos();
        var hit = base.relative(face.getOpposite());
        var neighbor = level.getBlockState(hit);
        if (neighbor.is(getBlock()) && neighbor.getValue(CoolerRadiatorBlock.BODY)) {
            var center = CoolerRadiatorBlock.layerCenter(hit, neighbor);
            if (face != Direction.DOWN) {
                face = Direction.UP;
                base = center.above();
                while (level.getBlockState(base).is(getBlock()) && level.getBlockState(base).getValue(CoolerRadiatorBlock.BODY))
                    base = base.above();
            } else base = center.below();
        } else if (face.getAxis().isHorizontal()) base = base.relative(face);
        var player = context.getPlayer();
        for (var pos : BlockPos.betweenClosed(base.offset(-1,0,-1), base.offset(1,0,1))) {
            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.getBlockState(pos).canBeReplaced() || player != null && (!level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos, face, context.getItemInHand()))
                || !canPlace(BlockPlaceContext.at(context, pos.immutable(), face), getBlock().defaultBlockState())) return InteractionResult.FAIL;
        }
        return super.place(BlockPlaceContext.at(context, base, face));
    }

    @Override protected BlockState getPlacementState(BlockPlaceContext context) {
        var state = super.getPlacementState(context);
        if (state == null) return null;
        var level = context.getLevel();
        var base = context.getClickedPos();
        var face = context.getClickedFace();
        Direction front = state.getValue(CoolerRadiatorBlock.FACING);
        Section section = Section.NONE;
        for (var side : new Direction[]{Direction.DOWN, Direction.UP, face.getOpposite()}) {
            var adjacentPos = base.relative(side, side.getAxis().isHorizontal() ? 3 : 1);
            if (!level.hasChunkAt(adjacentPos)) return null;
            var adjacent = level.getBlockState(adjacentPos);
            if (!adjacent.is(getBlock()) || !adjacent.getValue(CoolerRadiatorBlock.BODY)
                || !adjacent.getValue(CoolerRadiatorBlock.DRIVE)) continue;
            int layer = adjacent.getValue(CoolerRadiatorBlock.SECTION).ordinal() - side.getStepY();
            if (layer < Section.BOTTOM.ordinal() || layer > Section.TOP.ordinal()) return null;
            var next = Section.values()[layer];
            var facing = adjacent.getValue(CoolerRadiatorBlock.FACING);
            if (section != Section.NONE && (section != next || front != facing)) return null;
            section = next;
            front = facing;
        }
        if (section == Section.NONE) section = Section.BOTTOM;
        return CoolerRadiatorBlock.body(state, front, new BlockPos(0,section.ordinal()-1,0));
    }

    @Override protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        var level = context.getLevel();
        var base = context.getClickedPos();
        var face = context.getClickedFace();
        var front = state.getValue(CoolerRadiatorBlock.FACING);
        int layer = state.getValue(CoolerRadiatorBlock.SECTION).ordinal()-1;
        var previous = new java.util.LinkedHashMap<BlockPos, BlockState>();
        for (var cursor : BlockPos.betweenClosed(base.offset(-1,0,-1), base.offset(1,0,1))) {
            var pos = cursor.immutable();
            var old = level.getBlockState(pos);
            var part = CoolerRadiatorBlock.body(state, front, pos.subtract(base).above(layer));
            if (!old.canBeReplaced() || !super.placeBlock(BlockPlaceContext.at(context, pos, face), part)) {
                previous.forEach((at, before) -> level.setBlock(at, before, Block.UPDATE_ALL));
                return false;
            }
            previous.put(pos, old);
        }
        return true;
    }
}
