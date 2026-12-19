package net.createkombinat.thermal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.StringRepresentable;
import net.neoforged.neoforge.fluids.FluidStack;

public record FluidRequirement(double minKelvin,double maxKelvin,double minPascal,double maxPascal,Phase phase) {
    public enum Phase implements StringRepresentable {
        ANY, LIQUID, GAS;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    private static final Codec<Integer> LEGACY_LEVEL=Codec.intRange(0,LegacyFluidLevels.MAX);
    private static final double TOLERANCE_K=0.01;
    public static final FluidRequirement ANY=new FluidRequirement(0,FluidState.MAX_K,0,FluidState.MAX_PA,Phase.ANY);
    public static final MapCodec<FluidRequirement> CODEC=RecordCodecBuilder.<FluidRequirement>mapCodec(i->i.group(
        Codec.DOUBLE.optionalFieldOf("min_temperature_k").forGetter(range->Optional.of(range.minKelvin)),
        Codec.DOUBLE.optionalFieldOf("max_temperature_k").forGetter(range->Optional.of(range.maxKelvin)),
        Codec.DOUBLE.optionalFieldOf("min_pressure_pa").forGetter(range->Optional.of(range.minPascal)),
        Codec.DOUBLE.optionalFieldOf("max_pressure_pa").forGetter(range->Optional.of(range.maxPascal)),
        LEGACY_LEVEL.optionalFieldOf("min_temperature").forGetter(range->Optional.empty()),
        LEGACY_LEVEL.optionalFieldOf("max_temperature").forGetter(range->Optional.empty()),
        LEGACY_LEVEL.optionalFieldOf("min_pressure").forGetter(range->Optional.empty()),
        LEGACY_LEVEL.optionalFieldOf("max_pressure").forGetter(range->Optional.empty()),
        StringRepresentable.fromEnum(Phase::values).optionalFieldOf("phase",Phase.ANY).forGetter(FluidRequirement::phase)
    ).apply(i,FluidRequirement::decode)).validate(range->range.minKelvin<=range.maxKelvin && range.minPascal<=range.maxPascal
        ? DataResult.success(range) : DataResult.error(()->"An upper fluid state bound must be at least its lower bound"));

    private static FluidRequirement decode(Optional<Double> minK,Optional<Double> maxK,Optional<Double> minPa,Optional<Double> maxPa,
            Optional<Integer> minLevel,Optional<Integer> maxLevel,Optional<Integer> minPressureLevel,Optional<Integer> maxPressureLevel,Phase phase) {
        return new FluidRequirement(
            minK.orElseGet(()->minLevel.map(level->level==0 ? 0 : LegacyFluidLevels.kelvin(level)).orElse(0d)),
            maxK.orElseGet(()->maxLevel.map(level->level==LegacyFluidLevels.MAX ? FluidState.MAX_K : LegacyFluidLevels.kelvin(level)).orElse(FluidState.MAX_K)),
            minPa.orElseGet(()->minPressureLevel.map(level->level==0 ? 0 : LegacyFluidLevels.pascal(level)).orElse(0d)),
            maxPa.orElseGet(()->maxPressureLevel.map(level->level==LegacyFluidLevels.MAX ? FluidState.MAX_PA : LegacyFluidLevels.pascal(level)).orElse(FluidState.MAX_PA)),
            phase);
    }

    public boolean matches(FluidStack stack) {
        if(stack.isEmpty())return false;
        double kelvin=FluidState.kelvin(stack),pascal=FluidState.pascal(stack);
        return kelvin>=minKelvin-TOLERANCE_K && kelvin<=maxKelvin+TOLERANCE_K && pascal>=minPascal*(1-1e-4) && pascal<=maxPascal*(1+1e-4)
            && (phase==Phase.ANY || FluidState.gas(stack)==(phase==Phase.GAS));
    }

    public FluidStack example(FluidStack nominal) {
        if(matches(nominal))return nominal;
        double kelvin=Math.clamp(FluidState.kelvin(nominal),minKelvin,maxKelvin),pascal=Math.clamp(FluidState.pascal(nominal),minPascal,maxPascal);
        if(phase!=Phase.ANY)kelvin=FluidState.kelvinInPhase(nominal,kelvin,pascal,phase==Phase.GAS);
        var example=FluidState.with(nominal,kelvin,pascal);
        return matches(example) ? example : FluidStack.EMPTY;
    }
}
