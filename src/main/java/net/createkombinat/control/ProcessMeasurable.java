package net.createkombinat.control;

import net.minecraft.world.level.material.Fluid;

/** What a control loop reads from a vessel, column or tank: fill and composition as 0..1, temperature in degrees C, pressure in MPa. */
public interface ProcessMeasurable {
    float getFillLevelRatio();
    float getFluidCompositionRatio(Fluid targetFluid);
    float getCurrentTemperature();
    float getCurrentPressure();
    /** The capacity in mB the fill level is read against; 0 when unknown. */
    default int capacity() { return 0; }
}
