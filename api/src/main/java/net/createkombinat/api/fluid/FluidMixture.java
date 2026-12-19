package net.createkombinat.api.fluid;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** An immutable snapshot of the multi-species fluid held by a vessel or pipe. */
public record FluidMixture(Map<ResourceLocation,Double> molesBySpecies,double temperatureK,double pressurePa,double totalEnthalpyJ,PhaseState phaseState) {
    public FluidMixture { molesBySpecies=Map.copyOf(molesBySpecies); }

    public double totalMoles() { return molesBySpecies.values().stream().mapToDouble(Double::doubleValue).sum(); }

    public double moleFraction(ResourceLocation id) {
        double total=totalMoles();
        return total<=0 ? 0 : molesBySpecies.getOrDefault(id,0d)/total;
    }

    /** Dalton's law. */
    public double partialPressurePa(ResourceLocation id) { return moleFraction(id)*pressurePa; }
}
