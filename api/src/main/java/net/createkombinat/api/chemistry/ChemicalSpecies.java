package net.createkombinat.api.chemistry;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Physical data of a species, registered by datapack or code. Antoine form: log10(P[Pa]) = A - B/(T[K] + C). */
public record ChemicalSpecies(ResourceLocation id,@Nullable ResourceLocation linkedFluidId,double molarMassKgPerMol,double liquidDensityKgPerM3,
                              double heatCapacityCpJPerMolK,double standardEnthalpyFormationJPerMol,double antoineA,double antoineB,double antoineC,
                              double criticalTempK,double criticalPressurePa,boolean corrosive,boolean toxic) {
    public double vapourPressurePa(double temperatureK) { return Math.pow(10,antoineA-antoineB/(temperatureK+antoineC)); }

    /** The temperature at which the vapour pressure reaches the given pressure, from the Antoine equation. */
    public double boilingPointK(double pressurePa) { return antoineB/(antoineA-Math.log10(pressurePa))-antoineC; }

    public double molesPerCubicMetreLiquid() { return liquidDensityKgPerM3/molarMassKgPerMol; }
}
