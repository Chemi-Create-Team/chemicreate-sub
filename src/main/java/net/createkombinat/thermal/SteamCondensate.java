package net.createkombinat.thermal;

import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEThermal;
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

    /** Steam condenses to water at {@link Steam#ratio()} mB per mB, whole mB of water only; what is left of a mB of water stays steam. The caller chooses how much space is available for water. */
    public static Split separate(FluidStack source, double kelvin, int capacity) {
        var split = separate(source, kelvin, BOILING_KELVIN, capacity);
        if (split.water().isEmpty()) return split;
        var water = new FluidStack(Fluids.WATER, split.water().getAmount());
        water.set(CEThermal.CONDENSATE.get(), true);
        return new Split(split.gas(), withTemperature(water, Math.min(kelvin, CONDENSATE_KELVIN)));
    }

    /** As above for steam under pressure: it condenses at {@code boilingKelvin}, its saturation temperature, and the water leaves just under its own saturation temperature at the steam's pressure. */
    public static Split separate(FluidStack source, double kelvin, double boilingKelvin, int capacity) {
        if (capacity <= 0 || kelvin > boilingKelvin || !vapour(source)) return new Split(source, FluidStack.EMPTY);
        var gasParts = new java.util.ArrayList<FluidStack>();
        int amount = 0, ratio = Steam.ratio();
        for (var part : MixtureHelper.components(source)) {
            int taken = !Steam.is(part) ? 0 : (int) Math.min((long) capacity * ratio - amount, part.getAmount());
            taken -= taken % ratio;
            amount += taken;
            if (taken < part.getAmount()) gasParts.add(part.copyWithAmount(part.getAmount() - taken));
        }
        boolean dried=amount>0 && gasParts.stream().noneMatch(part -> Steam.is(part));
        var gas=FluidStack.EMPTY;
        for (var part:gasParts) {
            if (dried) part.set(CEThermal.CONDENSATE.get(),true);
            gas=MixtureHelper.merge(gas,part,true);
        }
        var water = amount == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, amount / ratio);
        if (!water.isEmpty()) {
            water.set(CEThermal.CONDENSATE.get(), true);
            double pascal = FluidState.pascal(source);
            // Water's own saturation curve decides its phase in a tank, so it leaves just under that, not under the steam's.
            double saturated = Math.min(boilingKelvin, FluidState.boilingKelvin(FluidState.with(water, boilingKelvin, pascal), pascal));
            water = FluidState.with(water, Math.min(kelvin, Math.floor(saturated * 100 - 1) / 100), pascal);
        }
        return new Split(gas, water);
    }

    public static FluidStack withTemperature(FluidStack source, double kelvin) {
        if (source.isEmpty()) return source;
        return FluidState.with(source,kelvin,FluidState.pascal(source));
    }
}
