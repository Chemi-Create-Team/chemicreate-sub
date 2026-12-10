package net.createplant.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import net.createplant.block.entity.LiddedVesselBlockEntity;
import net.createplant.registry.CETransport;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * A stainless vessel built to be stirred: it forms and behaves like {@link LiddedVesselBlock}, and only it runs the stirred process under a roof stirrer.
 * Formed 3x3, the plain one is open at the top and its gas escapes; the covered one keeps its gas.
 */
public class StirredTankBlock extends LiddedVesselBlock {
    private final boolean covered;

    public StirredTankBlock(Properties properties) { this(properties, false); }

    private StirredTankBlock(Properties properties, boolean covered) { super(properties);this.covered = covered; }

    /** The covered stirred tank, whose roof closes the bore. */
    public static StirredTankBlock covered(Properties properties) { return new StirredTankBlock(properties, true); }

    // A 3x3 tank's cells take their shape from the formed tank, so the state's cached shape is a full block; the octagon's corner cells are
    // mostly open, so none of the cells may darken their surroundings like a solid cube.
    @Override protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(DRIVE) ? 1 : super.getShadeBrightness(state, level, pos); }

    @Override public BlockEntityType<? extends LiddedVesselBlockEntity> getBlockEntityType() { return covered ? CETransport.COVERED_STIRRED_TANK_ENTITY.get() : CETransport.STIRRED_TANK_ENTITY.get(); }
}
