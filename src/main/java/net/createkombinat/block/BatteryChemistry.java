package net.createkombinat.block;

import java.util.function.Supplier;
import net.createkombinat.registry.CEBattery;
import net.createkombinat.registry.CEMetals;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

/** Storage battery parameters: open-circuit volts when full, ohms of one casing (casings are in parallel), joules per casing and electrolyte per bank. */
public enum BatteryChemistry {
    LEAD_ACID("lead_acid", 200, 40, 100_000, .90, .12, () -> CEBattery.LEAD_ACID_CASING.get(), () -> CEMetals.DILUTE_SULFURIC_ACID.get());

    public static final int ELECTROLYTE_PER_BANK = 500;
    public final String id;
    public final double fullVolts, ohmsPerCasing, joulesPerCasing, efficiency, sag;
    private final Supplier<Block> casing;
    private final Supplier<Fluid> electrolyte;

    BatteryChemistry(String id, double fullVolts, double ohmsPerCasing, double joulesPerCasing, double efficiency, double sag, Supplier<Block> casing, Supplier<Fluid> electrolyte) {
        this.id = id;this.fullVolts = fullVolts;this.ohmsPerCasing = ohmsPerCasing;this.joulesPerCasing = joulesPerCasing;this.efficiency = efficiency;this.sag = sag;
        this.casing = casing;this.electrolyte = electrolyte;
    }

    public Block casing() { return casing.get(); }
    public Fluid electrolyte() { return electrolyte.get(); }
    /** Open-circuit voltage: it falls by {@code sag} of the full voltage as the charge runs out, and is zero when empty. */
    public double volts(double stateOfCharge) { return stateOfCharge <= 0 ? 0 : fullVolts * (1 - sag * (1 - Math.min(stateOfCharge, 1))); }
}
