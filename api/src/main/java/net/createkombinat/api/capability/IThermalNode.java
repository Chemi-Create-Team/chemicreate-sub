package net.createkombinat.api.capability;

/** A block that exchanges heat: boilers, heaters, cooling jackets, exchangers. */
public interface IThermalNode {
    double getTemperatureKelvin();
    /** J/K */
    double getHeatCapacity();
    /** W/(m²·K) */
    double getThermalConductance();
    /** Adds heat in J (negative cools) and returns what was actually moved. */
    double transferHeat(double joules,boolean simulate);
}
