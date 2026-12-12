package net.createplant.block;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.registry.CETransport;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** The gas tank container's frame and shell, built into a high-pressure gas-liquid separator: horizontal, and it forms only at the container sizes 1 x 1 x 2, 2 x 2 x 5 and 3 x 3 x 7. */
public class HighPressureSeparatorBlock extends HorizontalFluidTankBlock {
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 3);
    public static final IntegerProperty CELL = IntegerProperty.create("cell", 0, 8);

    public HighPressureSeparatorBlock(Properties properties) {
        super(properties, CETransport.HIGH_PRESSURE_SEPARATOR_ENTITY);
        registerDefaultState(defaultBlockState().setValue(SIZE, 0).setValue(CELL, 0));
    }

    /** The length a finished separator of this width has, or 0 for no container size. */
    public static int length(int width) { return switch (width) { case 1 -> 2; case 2 -> 5; case 3 -> 7; default -> 0; }; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SIZE, CELL);
    }

    @Override public BlockEntityType<? extends FluidTankBlockEntity> getBlockEntityType() { return CETransport.HIGH_PRESSURE_SEPARATOR_ENTITY.get(); }
}
