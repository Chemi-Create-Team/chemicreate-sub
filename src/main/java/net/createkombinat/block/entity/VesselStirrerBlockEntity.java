package net.createkombinat.block.entity;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.CEReactor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Carries the stirring load of the tank below it, with no load when detached. */
public class VesselStirrerBlockEntity extends KineticBlockEntity {
    public VesselStirrerBlockEntity(BlockPos pos, BlockState state) { super(CEReactor.STIRRER_ENTITY.get(), pos, state); }

    /** The stirred tank whose roof this drive is centred on. */
    public StirredTankBlockEntity vessel() {
        if (level == null || !(level.getBlockEntity(worldPosition.below()) instanceof StirredTankBlockEntity part)) return null;
        var owner = part.getControllerBE();
        return owner != null && owner.module() == ReactorModule.STIRRED && worldPosition.equals(owner.stirrerPos()) ? owner : null;
    }

    @Override public float calculateStressApplied() {
        return lastStressApplied = vessel() == null ? 0 : ReactorModule.STIRRED.stress * StirredTankBlockEntity.IMPELLER_LAYERS;
    }

    /** Called when the tank below it starts or stops stirring. */
    public void refreshStress() {
        if (level != null && !level.isClientSide && hasNetwork()) getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
    }
}
