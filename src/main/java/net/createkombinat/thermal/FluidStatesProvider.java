package net.createkombinat.thermal;

import net.createkombinat.api.fluid.FluidStates;
import net.createkombinat.api.fluid.PhaseState;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** The implementation behind {@link FluidStates}, installed by the mod constructor. */
public final class FluidStatesProvider implements FluidStates.Provider {
    private record FormPreset(FluidForm form) implements FluidStates.Preset {
        @Override public Fluid fluid() { return form.fluid(); }
        @Override public double kelvin() { return form.kelvin(); }
        @Override public double pascal() { return form.pascal(); }
        @Override public FluidStack stack(int amount) { return form.stack(amount); }
        @Override public boolean matches(FluidStack stack) { return form.matches(stack); }
        @Override public String name() { return form.id(); }
    }

    public static void install() { FluidStates.install(new FluidStatesProvider()); }

    @Override public double kelvin(FluidStack stack) { return FluidState.kelvin(stack); }
    @Override public double pascal(FluidStack stack) { return FluidState.pascal(stack); }
    @Override public boolean gas(FluidStack stack) { return FluidState.gas(stack); }
    @Override public PhaseState phase(FluidStack stack) { return TwoPhase.is(stack) ? PhaseState.TWO_PHASE : FluidState.gas(stack) ? PhaseState.GAS : PhaseState.LIQUID; }
    @Override public double boilingKelvin(FluidStack stack,double pascal) { return FluidState.boilingKelvin(stack,pascal); }
    @Override public double nominalKelvin(Fluid fluid) { return FluidState.nominalKelvin(fluid); }
    @Override public double nominalPascal(Fluid fluid) { return FluidState.nominalPascal(fluid); }
    @Override public FluidStack with(FluidStack stack,double kelvin,double pascal) { return FluidState.with(stack,kelvin,pascal); }
    @Override public void setKelvin(FluidStack stack,double kelvin) { FluidState.setKelvin(stack,kelvin); }
    @Override public void setPascal(FluidStack stack,double pascal) { FluidState.setPascal(stack,pascal); }
    @Override public boolean valid(FluidStack stack) { return FluidThermal.valid(stack); }
    @Override public boolean mixable(FluidStack stored,FluidStack incoming) { return FluidThermal.mixable(stored,incoming); }
    @Override public FluidStack mix(FluidStack stored,FluidStack incoming,int amount) { return FluidThermal.add(stored,incoming,amount); }
    @Override public void carryState(FluidStack product,FluidStack source) { FluidThermal.processComponents(source,product); }
    @Override public int phaseRatio(FluidStack liquid) {
        var pair=PhaseChange.ofLiquid(liquid);
        return pair==null ? 0 : pair.ratio();
    }
    @Override public Component describe(FluidStack stack) { return FluidThermal.readout(stack); }
    @Override public void registerThermal(Fluid fluid,double initialKelvin,double kilogramsPerLitre,double joulesPerKilogramKelvin) {
        FluidThermal.register(fluid,new FluidThermal.Properties(initialKelvin,kilogramsPerLitre,joulesPerKilogramKelvin));
    }
    @Override public void registerTransport(Fluid fluid,FluidStates.Corrosion corrosion,boolean gas) {
        net.createkombinat.transport.FluidHazards.register(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid),
            new net.createkombinat.transport.FluidHazards.Properties(ThermodynamicConstants.STANDARD_TEMPERATURE_K,ThermodynamicConstants.STANDARD_PRESSURE_PA,
                net.createkombinat.transport.FluidHazards.Corrosion.valueOf(corrosion.name()),gas));
    }
    @Override @Nullable public FluidStates.Preset preset(String name) {
        for(var form:FluidForm.values())if(form.id().equals(name))return new FormPreset(form);
        return null;
    }
    @Override @Nullable public FluidStates.Preset liquidOf(Fluid fluid) {
        var form=FluidForm.liquidOf(fluid);
        return form==null ? null : new FormPreset(form);
    }
}
