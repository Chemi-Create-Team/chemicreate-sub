package net.createkombinat.api.fluid;

/** One bucket fills one block, so 1000 mB is 1 m³ and 1 mB is one litre. */
public final class ThermodynamicConstants {
    public static final double GAS_CONSTANT=8.314462618;
    public static final double STANDARD_TEMPERATURE_K=293.15;
    public static final double CELSIUS_OFFSET_K=273.15;
    public static final double STANDARD_PRESSURE_PA=101325.0;
    public static final double CUBIC_METRES_PER_MILLIBUCKET=1e-3;
    /** Fallback for a liquid with no registered species: water. */
    public static final double WATER_MOLAR_MASS_KG_PER_MOL=0.018015,WATER_DENSITY_KG_PER_M3=1000;
    /** Kv in m³/h at 1 bar drop times this gives Cv in US gal/min at 1 psi drop. */
    public static final double CV_PER_KV=1.156;

    private ThermodynamicConstants() { }

    public static double cubicMetres(long millibuckets) { return millibuckets*CUBIC_METRES_PER_MILLIBUCKET; }
}
