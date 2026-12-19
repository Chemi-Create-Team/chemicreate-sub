package net.createkombinat.control;

/** A controller whose loop can be shown on a display link: the mode's units, the opening 0..1. */
public interface ControlReadout {
    boolean linked();
    ControlLoop.Mode mode();
    float pv();
    float sv();
    float opening();
}
