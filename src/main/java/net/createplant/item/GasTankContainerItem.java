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

/** The gas tank container block. Set onto the end of a wider tank, on top of an upright one or at the end of a lying one, it fills the rest of that section too, so a tank grows a section at a time. */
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
     * Fills the section of the tank next to a block just placed onto one of its ends, along the run, with copies of {@code state}, at most
     * {@code budget} of them: a layer on top of an upright tank, a slice at the end of a lying one. Does nothing unless the section lies within
     * the tank's width, every other cell of it is free and the tank may still grow. Returns how many blocks it placed.
     */
    public static int fillLayer(Level level, BlockPos placed, BlockState state, int budget) {
        if (!(state.getBlock() instanceof GasTankContainerBlock)) return 0;
        Direction.Axis axis = state.getValue(GasTankContainerBlock.RUN_AXIS);
        for (Direction.AxisDirection way : Direction.AxisDirection.values()) {
            BlockPos from = placed.relative(Direction.fromAxisAndDirection(axis, way));
            BlockState next = level.getBlockState(from);
            if (!next.is(state.getBlock()) || next.getValue(GasTankContainerBlock.RUN_AXIS) != axis
                || !(level.getBlockEntity(from) instanceof GasTankContainerBlockEntity be) || be.getControllerBE() == null) continue;
            var root = be.getControllerBE();
            int w = root.getWidth();
            if (w <= 1 || root.getHeight() >= root.getMaxLength(axis, w)) return 0;
            int[] at = {placed.getX(), placed.getY(), placed.getZ()}, corner = {from.getX(), from.getY(), from.getZ()};
            int run = axis.ordinal(), u = (run + 1) % 3, v = (run + 2) % 3;
            // The section's low corner: the lowest cells round the neighbour that belong to the same tank.
            for (int d = -(w - 1); d <= w - 1; d++) for (int e = -(w - 1); e <= w - 1; e++) {
                int[] q = {from.getX(), from.getY(), from.getZ()};
                q[u] += d; q[v] += e;
                if (level.getBlockEntity(new BlockPos(q[0], q[1], q[2])) instanceof GasTankContainerBlockEntity part && part.getControllerBE() == root) {
                    corner[u] = Math.min(corner[u], q[u]); corner[v] = Math.min(corner[v], q[v]);
                }
            }
            if (at[u] < corner[u] || at[u] >= corner[u] + w || at[v] < corner[v] || at[v] >= corner[v] + w) return 0;
            java.util.List<BlockPos> cells = new java.util.ArrayList<>();
            for (int i = 0; i < w; i++) for (int j = 0; j < w; j++) {
                int[] p = at.clone();
                p[u] = corner[u] + i; p[v] = corner[v] + j;
                BlockPos pos = new BlockPos(p[0], p[1], p[2]);
                if (pos.equals(placed)) continue;
                if (!level.getBlockState(pos).canBeReplaced()) return 0;
                cells.add(pos);
            }
            BlockState copy = state.setValue(GasTankContainerBlock.SIZE, 0).setValue(GasTankContainerBlock.CELL, 0);
            int count = 0;
            for (BlockPos pos : cells) {
                if (count >= budget) break;
                level.setBlockAndUpdate(pos, copy);
                count++;
            }
            return count;
        }
        return 0;
    }
}
