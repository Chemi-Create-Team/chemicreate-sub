package net.createplant.item;

import net.createplant.block.GasTankContainerBlock;
import net.createplant.block.entity.GasTankContainerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The gas tank container block. Set on top of a wider upright tank it fills the rest of that layer too, so a tall tank grows a floor at a time. */
public class GasTankContainerItem extends BlockItem {
    public GasTankContainerItem(Block block, Properties properties) { super(block, properties); }

    @Override public InteractionResult place(BlockPlaceContext context) {
        InteractionResult result = super.place(context);
        Level level = context.getLevel();
        if (result.consumesAction() && !level.isClientSide) {
            var player = context.getPlayer();
            boolean creative = player != null && player.getAbilities().instabuild;
            int placed = fillLayer(level, placedPos(context), level.getBlockState(placedPos(context)), creative ? Integer.MAX_VALUE : context.getItemInHand().getCount());
            if (!creative) context.getItemInHand().shrink(placed);
        }
        return result;
    }

    private static BlockPos placedPos(BlockPlaceContext context) { return context.getClickedPos(); }

    /**
     * Fills the layer of the tank below around a block just placed on top of it with copies of {@code state}, at most {@code budget} of them.
     * Does nothing unless the layer fits and every other cell of it is free. Returns how many blocks it placed.
     */
    public static int fillLayer(Level level, BlockPos placed, BlockState state, int budget) {
        if (!(state.getBlock() instanceof GasTankContainerBlock) || state.getValue(GasTankContainerBlock.RUN_AXIS) != Direction.Axis.Y) return 0;
        BlockState below = level.getBlockState(placed.below());
        if (!below.is(state.getBlock()) || below.getValue(GasTankContainerBlock.RUN_AXIS) != Direction.Axis.Y
            || !(level.getBlockEntity(placed.below()) instanceof GasTankContainerBlockEntity be) || be.getControllerBE() == null) return 0;
        var root = be.getControllerBE();
        int w = root.getWidth();
        BlockPos c = root.getBlockPos();
        if (w <= 1 || placed.getX() < c.getX() || placed.getX() >= c.getX() + w || placed.getZ() < c.getZ() || placed.getZ() >= c.getZ() + w) return 0;
        BlockState copy = state.setValue(GasTankContainerBlock.SIZE, 0).setValue(GasTankContainerBlock.CELL, 0);
        for (int i = 0; i < w; i++) for (int j = 0; j < w; j++) {
            BlockPos pos = new BlockPos(c.getX() + i, placed.getY(), c.getZ() + j);
            if (!pos.equals(placed) && !level.getBlockState(pos).canBeReplaced()) return 0;
        }
        int count = 0;
        for (int i = 0; i < w && count < budget; i++) for (int j = 0; j < w && count < budget; j++) {
            BlockPos pos = new BlockPos(c.getX() + i, placed.getY(), c.getZ() + j);
            if (pos.equals(placed)) continue;
            level.setBlockAndUpdate(pos, copy);
            count++;
        }
        return count;
    }
}
