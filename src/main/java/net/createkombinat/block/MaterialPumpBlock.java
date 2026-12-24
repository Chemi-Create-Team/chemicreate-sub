package net.createkombinat.block;

import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.createkombinat.registry.CETransport;
import net.createkombinat.transport.PipeMaterial;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class MaterialPumpBlock extends PumpBlock {
    private final PipeMaterial material;

    public MaterialPumpBlock(Properties properties, PipeMaterial material) {
        super(properties);
        this.material = material;
    }

    /** The pipe this pump is made from, whose ratings it shares. */
    public PipeMaterial material() { return material; }

    @Override
    public BlockEntityType<? extends PumpBlockEntity> getBlockEntityType() {
        return CETransport.MATERIAL_PUMP_ENTITY.get();
    }
}
