package net.createplant.atomics.compat.display;

import java.util.List;
import net.createplant.client.GoggleSpec;
import net.createplant.thermal.FluidState;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

/** The pieces the atomics machines share when they build a {@link GoggleSpec.Readout}. */
public final class AtomicsGoggles {
    private static final String SLOT = "goggle_spec.create_refinery_n_reactors.slot.";
    private AtomicsGoggles() { }

    public static GoggleSpec.Slot slot(String key, FluidStack fluid, long capacity) { return slot(key, 1, fluid, capacity); }

    public static GoggleSpec.Slot slot(String key, int number, FluidStack fluid, long capacity) {
        return GoggleSpec.Slot.of(Component.translatable(key.contains(".") ? key : SLOT + key, number), fluid, capacity, FluidStack.EMPTY);
    }

    /** A tank spread over several machines: all their fluids in one slot of the combined capacity. */
    public static GoggleSpec.Slot slot(String key, int number, List<FluidStack> fluids, long capacity) {
        return new GoggleSpec.Slot(Component.translatable(key.contains(".") ? key : SLOT + key, number), fluids, capacity, FluidStack.EMPTY, false);
    }

    /** Parts of one equipment line, in the layout's separator. */
    public static Component join(Component... parts) {
        var line = Component.empty();
        for (int i = 0; i < parts.length; i++) line.append(i == 0 ? Component.empty() : Component.literal(" · ")).append(parts[i]);
        return line;
    }

    /** The temperature of the fluid in kelvin, NaN (shown as "--") when there is none. */
    public static double kelvin(FluidStack fluid) { return fluid.isEmpty() ? Double.NaN : FluidState.kelvin(fluid); }

    /** The absolute pressure of the fluid in pascal, NaN (shown as "--") when there is none. */
    public static double pascal(FluidStack fluid) { return fluid.isEmpty() ? Double.NaN : FluidState.pascal(fluid); }

    /** The first of the fluids that is present, so a machine reads the stream it is working on. */
    public static FluidStack first(FluidStack... fluids) {
        for (var fluid : fluids) if (!fluid.isEmpty()) return fluid;
        return FluidStack.EMPTY;
    }
}
