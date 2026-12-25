package net.createkombinat.item;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import net.createkombinat.block.StirredTankBlock;
import net.createkombinat.block.entity.StirredTankBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** One item owns one complete horizontal layer, independently of fluid connectivity. */
public class StirredTankItem extends BlockItem {
    public StirredTankItem(Block block, Properties properties) { super(block, properties); }

    @Override public InteractionResult place(BlockPlaceContext context) {
        var player = context.getPlayer();
        Direction face = context.getClickedFace();
        var level = context.getLevel();
        BlockPos pos = context.getClickedPos(), on = pos.relative(face.getOpposite()), start;
        if (level.getBlockState(on).is(getBlock()) && !context.replacingClickedOnBlock()) {
            StirredTankBlockEntity part = ConnectivityHandler.partAt(((StirredTankBlock) getBlock()).getBlockEntityType(), level, on);
            var owner = part == null ? null : part.getControllerBE();
            if (owner == null || owner.getWidth() != 3) {
                if (!face.getAxis().isHorizontal()) return InteractionResult.FAIL;
                start = pos.relative(face).offset(-1, 0, -1);
            } else {
                if (owner.getHeight() >= StirredTankBlockEntity.STIRRED_MAX_HEIGHT) return InteractionResult.FAIL;
                if (face != Direction.DOWN) face = Direction.UP;
                start = face == Direction.DOWN ? owner.getBlockPos().below() : owner.getBlockPos().above(owner.getHeight());
                if (face == Direction.DOWN && start.getY() != pos.getY()) return InteractionResult.FAIL;
            }
        } else {
            // A new vessel: the block goes in the middle of a 3x3 layer, which rests against the face clicked.
            var primary = face.getAxis().isHorizontal() ? pos.relative(face) : pos;
            start = primary.offset(-1, 0, -1);
        }

        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            BlockPos at = start.offset(x, 0, z);
            if (!level.hasChunkAt(at)) return InteractionResult.FAIL;
            var state = level.getBlockState(at);
            if (!state.canBeReplaced() || player != null && !player.mayUseItemAt(at, face, context.getItemInHand())) return InteractionResult.FAIL;
            var placement = BlockPlaceContext.at(context, at, face);
            var next = getBlock().getStateForPlacement(placement);
            if (next == null || !canPlace(placement, next)) return InteractionResult.FAIL;
        }
        return super.place(BlockPlaceContext.at(context, start.offset(1, 0, 1), face));
    }

    @Override protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        var level = context.getLevel();
        var center = context.getClickedPos();
        var previous = new java.util.LinkedHashMap<BlockPos, BlockState>();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            var at = center.offset(x, 0, z);
            var old = level.getBlockState(at);
            if (!old.canBeReplaced() || !super.placeBlock(BlockPlaceContext.at(context, at, context.getClickedFace()), state)) {
                previous.forEach((pos, before) -> level.setBlock(pos, before, Block.UPDATE_ALL));
                return false;
            }
            previous.put(at, old);
        }
        for (var at : previous.keySet())
            if (level.getBlockEntity(at) instanceof StirredTankBlockEntity part) part.setLayerCenter(center);
        return true;
    }
}
