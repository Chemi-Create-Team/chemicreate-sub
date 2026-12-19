package net.createkombinat.api.capability;

import net.createkombinat.api.fluid.ThermodynamicConstants;

/** A final control element such as a diaphragm control valve or a variable-speed pump. */
public interface IControlElement {
    /** 0 closed, 1 fully open. */
    double getActualOpening();
    double getTargetOpening();
    /** The actuator follows with its own lag. */
    void setTargetOpening(double ratio);
    /** Fully open, in m³/h of water at 1 bar drop. */
    double getFlowCoefficientKv();
    /** Fully open, in US gal/min of water at 1 psi drop. */
    default double getFlowCoefficientCv() { return getFlowCoefficientKv()*ThermodynamicConstants.CV_PER_KV; }
}
