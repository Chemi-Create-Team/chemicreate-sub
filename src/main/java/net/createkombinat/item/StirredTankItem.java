package net.createkombinat.item;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.equipment.symmetryWand.SymmetryWandItem;
import net.createkombinat.block.StirredTankBlock;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** Placed on its own, it lays a whole 3x3 layer round the block in the middle; placed on the top or bottom of a 2x2 or 3x3 vessel, it fills
 * the whole layer there. Sneaking places a single block. Each block of the layer uses one item. */
public class StirredTankItem extends BlockItem {
    public StirredTankItem(Block block, Properties properties) { super(block, properties); }

    @Override public InteractionResult place(BlockPlaceContext context) {
        var player = context.getPlayer();
        Direction face = context.getClickedFace();
        if (player == null || player.isShiftKeyDown() || SymmetryWandItem.presentInHotbar(player)) return super.place(context);
        var level = context.getLevel();
        BlockPos pos = context.getClickedPos(), on = pos.relative(face.getOpposite()), start, primary = pos;
        int width = 3;
        if (face.getAxis().isVertical() && level.getBlockState(on).getBlock() instanceof StirredTankBlock) {
            StirredTankBlockEntity part = level.getBlockState(on).getBlock() == getBlock() ? ConnectivityHandler.partAt(((StirredTankBlock) getBlock()).getBlockEntityType(), level, on) : null;
            var owner = part == null ? null : part.getControllerBE();
            if (owner == null || owner.getWidth() == 1) return super.place(context);
            width = owner.getWidth();
            start = face == Direction.DOWN ? owner.getBlockPos().below() : owner.getBlockPos().above(owner.getHeight());
            if (start.getY() != pos.getY()) return super.place(context);
        } else {
            // A new vessel: the block goes in the middle of a 3x3 layer, which rests against the face clicked.
            primary = face.getAxis().isHorizontal() ? pos.relative(face) : pos;
            start = primary.offset(-1, 0, -1);
        }
        int needed = 0;
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) {
            BlockPos at = start.offset(x, 0, z);
            if (!level.hasChunkAt(at)) return InteractionResult.FAIL;
            var state = level.getBlockState(at);
            if (state.getBlock() instanceof StirredTankBlock) continue;
            if (!state.canBeReplaced() || !player.mayUseItemAt(at, face, context.getItemInHand())) return InteractionResult.FAIL;
            var placement = BlockPlaceContext.at(context, at, face);
            var next = getBlock().getStateForPlacement(placement);
            if (next == null || !canPlace(placement, next)) return InteractionResult.FAIL;
            needed++;
        }
        if (!player.isCreative() && context.getItemInHand().getCount() < needed) return InteractionResult.FAIL;
        InteractionResult result = super.place(primary.equals(pos) ? context : BlockPlaceContext.at(context, primary, face));
        if (!result.consumesAction()) return result;
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) {
            BlockPos at = start.offset(x, 0, z);
            if (!(level.getBlockState(at).getBlock() instanceof StirredTankBlock)) super.place(BlockPlaceContext.at(context, at, face));
        }
        return result;
    }
}
