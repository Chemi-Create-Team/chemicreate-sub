package net.createkombinat.block;

import com.simibubi.create.AllBlocks;
import net.createmod.catnip.data.Iterate;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The ladder drawn on the west wall of a distillation column, in the south-most cell of that wall on every section, and the one up
 * the left wall of a stirred tank or reaction tower. Each is climbed from the block beside it, so the climbing check asks the wall.
 */
public final class ColumnLadder {
    private static final String CLIMBED = "kombinat_ladder_climbed", LAST_Y = "kombinat_ladder_y";
    private static final double STEP = .6;

    private ColumnLadder() { }

    public static boolean isLadderAt(Level level, BlockPos entityPos) { return isLadderAt(level, entityPos, entityPos.getX() + .5); }

    /** x is the climber's: the column is drawn 40 px wide on its one block, so its ladder stands 13 px out into the block west of it and a
     * player against it is two blocks west of the column. */
    public static boolean isLadderAt(Level level, BlockPos entityPos, double x) {
        if (level.hasChunkAt(entityPos)) {
            BlockState ring = level.getBlockState(entityPos);
            if (ring.getBlock() instanceof LargeAbsorptionTowerRingBlock) {
                BlockPos centre = entityPos.relative(ring.getValue(ColumnRingBlock.FACING));
                if (!level.hasChunkAt(centre)) return false;
                BlockState tower = level.getBlockState(centre);
                if (tower.getBlock() instanceof LargeAbsorptionTowerBlock
                    && tower.getValue(LargeAbsorptionTowerBlock.FACING) == ring.getValue(ColumnRingBlock.FACING)) return true;
            }
        }
        for (Direction side : Iterate.horizontalDirections) {
            BlockPos at = entityPos.relative(side);
            if (!level.hasChunkAt(at)) continue;
            BlockState state = level.getBlockState(at);
            if (state.getBlock() instanceof StirredTankBlock && state.getValue(StirredTankBlock.LADDER)
                && state.getValue(StirredTankBlock.HINGE).getClockWise() == side) return true;
            if (state.getBlock() instanceof ReactionTowerBlock && level.getBlockEntity(at) instanceof ReactionTowerBlockEntity part) {
                var owner = part.owner();
                if (owner != null && owner.ladderSide().getOpposite() == side
                    && owner.ladderBase().atY(at.getY()).equals(at)) return true;
            }
        }
        for (int reach = 1; reach <= 2; reach++) {
            BlockPos wall = entityPos.east(reach);
            if (!level.hasChunkAt(wall)) continue;
            BlockState state = level.getBlockState(wall);
            if (state.getBlock() instanceof FractionatingColumnBlock
                && state.getValue(FractionatingColumnBlock.CELL) == (state.getValue(FractionatingColumnBlock.WIDTH) - 1) * 3
                && x > wall.getX() - 1.25) return true;  // the ladder's outer face is 13/16 out, a player 0.3 wide; a little slack
        }
        return false;
    }

    /** Vanilla's step sound comes from the block under the feet, so the climbing sound of Create's andesite ladder is played here. */
    public static void climbSound(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide()) return;
        var data = player.getPersistentData();
        if (!isLadderAt(player.level(), player.blockPosition(), player.getX()) || player.isSpectator()) { data.remove(CLIMBED); return; }
        double moved = data.contains(CLIMBED) ? Math.abs(player.getY() - data.getDouble(LAST_Y)) : 0;
        data.putDouble(LAST_Y, player.getY());
        double total = data.getDouble(CLIMBED) + moved;
        if (total < STEP) { data.putDouble(CLIMBED, total); return; }
        data.putDouble(CLIMBED, 0);
        var sound = AllBlocks.ANDESITE_LADDER.getDefaultState().getSoundType();
        player.level().playSound(null, player.blockPosition(), sound.getStepSound(), SoundSource.PLAYERS, sound.getVolume() * .15f, sound.getPitch());
    }
}
