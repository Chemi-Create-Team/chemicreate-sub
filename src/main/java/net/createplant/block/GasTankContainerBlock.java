package net.createplant.block;

import net.createplant.registry.CETransport;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * An octagonal gas tank in an open container frame, lying or standing. Any square run up to 5 across and any length forms a tank.
 * {@code size} is the width of the finished tank a block belongs to, or 0 while it is not part of one;
 * {@code cell} is the block's place across the tank, a + size * b, which picks the part of the frame and tank its model draws.
 */
public class GasTankContainerBlock extends HorizontalFluidTankBlock {
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 5);
    public static final IntegerProperty CELL = IntegerProperty.create("cell", 0, 24);
    public static final EnumProperty<Direction.Axis> RUN_AXIS = BlockStateProperties.AXIS;

    public GasTankContainerBlock(Properties properties) {
        super(properties, CETransport.GAS_TANK_CONTAINER_ENTITY);
        registerDefaultState(defaultBlockState().setValue(SIZE, 0).setValue(CELL, 0));
    }

    @Override public EnumProperty<Direction.Axis> axisProperty() { return RUN_AXIS; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SIZE, CELL);
    }
}
