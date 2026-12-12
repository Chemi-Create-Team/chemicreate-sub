package net.createplant.block;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.registry.CETransport;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** The gas tank container's octagonal shell, built into a high-pressure gas-liquid separator: it forms, lies or stands like the gas tank. */
public class HighPressureSeparatorBlock extends GasTankContainerBlock {
    public HighPressureSeparatorBlock(Properties properties) { super(properties); }

    @Override public BlockEntityType<? extends FluidTankBlockEntity> getBlockEntityType() { return CETransport.HIGH_PRESSURE_SEPARATOR_ENTITY.get(); }
}
