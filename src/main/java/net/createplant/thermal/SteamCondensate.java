package net.createplant.thermal;

import net.createplant.mixture.MixtureHelper;
import net.createplant.registry.CEThermal;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class SteamCondensate {
    public static final double BOILING_KELVIN = 373.15, CONDENSATE_KELVIN = 366.9;

    private SteamCondensate() { }

    public static boolean water(FluidStack stack) {
        return FluidState.liquidWater(stack) && stack.getOrDefault(CEThermal.CONDENSATE.get(), false);
    }

    public static boolean vapour(FluidStack stack) {
        return Steam.is(stack) || MixtureHelper.isMixture(stack) && MixtureHelper.gas(stack)
            && MixtureHelper.components(stack).stream().anyMatch(part -> Steam.is(part));
    }

    public record Split(FluidStack gas, FluidStack water) { }

    /** Steam and water use the same mB basis as the turbine. The caller chooses how much space is available for water. */
    public static Split separate(FluidStack source, double kelvin, int capacity) {
        if (capacity <= 0 || kelvin > BOILING_KELVIN || !vapour(source)) return new Split(source, FluidStack.EMPTY);
        var gasParts = new java.util.ArrayList<FluidStack>();
        int amount = 0;
        for (var part : MixtureHelper.components(source)) {
            int taken = !Steam.is(part) ? 0 : Math.min(capacity - amount, part.getAmount());
            amount += taken;
            if (taken < part.getAmount()) gasParts.add(part.copyWithAmount(part.getAmount() - taken));
        }
        boolean dried=amount>0 && gasParts.stream().noneMatch(part -> Steam.is(part));
        var gas=FluidStack.EMPTY;
        for (var part:gasParts) {
            if (dried) part.set(CEThermal.CONDENSATE.get(),true);
            gas=MixtureHelper.merge(gas,part,true);
        }
        var water = amount == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, amount);
        if (!water.isEmpty()) {
            water.set(CEThermal.CONDENSATE.get(), true);
            water = withTemperature(water, Math.min(kelvin, CONDENSATE_KELVIN));
        }
        return new Split(gas, water);
    }

    public static FluidStack withTemperature(FluidStack source, double kelvin) {
        if (source.isEmpty()) return source;
        return FluidState.with(source,kelvin,FluidState.pascal(source));
    }
}
