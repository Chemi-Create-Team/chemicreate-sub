package net.createkombinat.api.capability;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** A measuring point for gauges, controllers and computer mods. */
public interface IProcessSensor {
    enum Quantity { TEMPERATURE_K, PRESSURE_PA, DIFF_PRESSURE_PA, VOLUME_FLOW_M3S, MASS_FLOW_KGS, MOLE_FRACTION }

    /** The current value, or NaN when this sensor does not measure it. MOLE_FRACTION needs a species. */
    double measure(Quantity quantity,@Nullable ResourceLocation speciesId);
}
