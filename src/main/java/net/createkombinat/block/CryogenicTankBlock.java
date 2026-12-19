package net.createkombinat.block;

import net.createkombinat.registry.CETransport;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * The cryogenic tank: an octagonal white-painted vessel on saddles, lying or standing. Any square run up to 5 across and any length forms a tank.
 * {@code size} is the width of the finished tank a block belongs to, or 0 while it is not part of one;
 * {@code cell} is the block's place across the tank, a + size * b, which picks the part of the frame and tank its model draws.
 */
public class CryogenicTankBlock extends HorizontalFluidTankBlock {
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 5);
    public static final IntegerProperty CELL = IntegerProperty.create("cell", 0, 24);
    public static final EnumProperty<Direction.Axis> RUN_AXIS = BlockStateProperties.AXIS;

    public CryogenicTankBlock(Properties properties) { this(properties, CETransport.CRYOGENIC_TANK_ENTITY); }

    public CryogenicTankBlock(Properties properties, java.util.function.Supplier<? extends net.minecraft.world.level.block.entity.BlockEntityType<? extends com.simibubi.create.content.fluids.tank.FluidTankBlockEntity>> type) {
        super(properties, type);
        registerDefaultState(defaultBlockState().setValue(SIZE, 0).setValue(CELL, 0));
    }

    @Override public EnumProperty<Direction.Axis> axisProperty() { return RUN_AXIS; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SIZE, CELL);
    }
}
