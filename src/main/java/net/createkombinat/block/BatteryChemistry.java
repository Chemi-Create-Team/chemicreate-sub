package net.createkombinat.block;

import java.util.function.Supplier;
import net.createkombinat.registry.CEMetals;
import net.minecraft.world.level.material.Fluid;

/** Storage battery parameters: open-circuit volts when full, internal resistance, stored energy and electrolyte per cell. */
public enum BatteryChemistry {
    LEAD_ACID("lead_acid", 200, 5, 800_000, .90, .12, () -> CEMetals.DILUTE_SULFURIC_ACID.get());

    public static final int ELECTROLYTE_PER_BANK = 500;
    public final String id;
    public final double fullVolts, ohms, capacityJoules, efficiency, sag;
    private final Supplier<Fluid> electrolyte;

    BatteryChemistry(String id, double fullVolts, double ohms, double capacityJoules, double efficiency, double sag, Supplier<Fluid> electrolyte) {
        this.id = id;this.fullVolts = fullVolts;this.ohms = ohms;this.capacityJoules = capacityJoules;this.efficiency = efficiency;this.sag = sag;
        this.electrolyte = electrolyte;
    }

    public Fluid electrolyte() { return electrolyte.get(); }
    /** Open-circuit voltage: it falls by {@code sag} of the full voltage as the charge runs out, and is zero when empty. */
    public double volts(double stateOfCharge) { return stateOfCharge <= 0 ? 0 : fullVolts * (1 - sag * (1 - Math.min(stateOfCharge, 1))); }
}
