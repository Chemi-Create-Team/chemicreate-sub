package net.createkombinat.control;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.Fluid;

/**
 * The PID loop shared by a smart control pipe controlling alone and by an instrument panel commanding one. Values are in the units of the {@link Mode}.
 * A level loop on a vessel whose capacity is known is tuned to it (an integrating process: the bigger the vessel, the harder the valve must act for the
 * same change of level); the integral stops while the valve is pinned at an end, so it does not wind up and overshoot; the derivative acts on the
 * measurement, so a level starting to fall opens the valve before the error has grown.
 */
public final class ControlLoop {
    public static final float KP=4,KI=0.02f,DAMPING=0.1f,ALARM_BAND=0.25f,ADJUST_BAND=0.02f;
    /** The level loop's closed-loop time and the derivative time, in ticks; the integral time is four times the loop's (SIMC for an integrating process). */
    public static final float LEVEL_TICKS=24,DERIVATIVE_TICKS=4;
    /** Share of a ratio follower's flow error added to its trim each control step. */
    public static final float FOLLOW_TRIM=0.5f;
    public static final int PERIOD=2,ALARM_TICKS=200;

    public enum Mode {
        LEVEL(100,100,1,50,"%"),RATIO(100,100,1,50,"%"),TEMP(1000,1000,1,25,"℃"),PRESS(30,300,10,1,"MPa");
        /** Span in display units, largest stored setting, stored steps per unit, default stored setting. */
        public final float span;public final int max,perUnit,defaultSv;public final String unit;
        Mode(float span,int max,int perUnit,int defaultSv,String unit) { this.span=span;this.max=max;this.perUnit=perUnit;this.defaultSv=defaultSv;this.unit=unit; }
        public float units(int stored) { return stored/(float)perUnit; }
        /** The process value of this mode; a mode that reads a composition needs the fluid to watch. */
        public float read(ProcessMeasurable m,Fluid fluid) {
            return switch (this) {
                case LEVEL -> m.getFillLevelRatio()*100;
                case RATIO -> fluid==null ? 0 : m.getFluidCompositionRatio(fluid)*100;
                case TEMP -> m.getCurrentTemperature();
                case PRESS -> m.getCurrentPressure();
            };
        }
        public Mode next() { var all=values();return all[(ordinal()+1)%all.length]; }
    }
    /** DIRECT opens when the value is above the setting, REVERSE when it is below. A panel's TEMP mode picks one: DIRECT cools, REVERSE heats. */
    public enum Action { AUTO,DIRECT,REVERSE }
    public enum Status { STABLE,ADJUSTING,ALARM,LINK_BROKEN,TRIPPED;public boolean alarming() { return this==ALARM || this==LINK_BROKEN || this==TRIPPED; } }

    private float integral,lastPv=Float.NaN;
    private int deviationTicks;

    /** AUTO resolved by the valve's place in the line: a supply fills up to the setting (a coolant line opens above it), a discharge opens above it. */
    public static Action resolve(Mode mode,Action selected,boolean supply) {
        if (selected!=Action.AUTO) return selected;
        return !supply || mode==Mode.TEMP ? Action.DIRECT : Action.REVERSE;
    }
    /** Before any flow is seen a valve is taken to be a supply, except a coolant line. */
    public static boolean defaultSupply(Mode mode) { return mode!=Mode.TEMP; }
    /** One control step: the opening the valve should head for, 0..1. */
    public float target(Mode mode,Action resolved,float pv,float sv) { return target(mode,resolved,pv,sv,0); }

    /** As above, for a level in a vessel of {@code capacity} mB (0 unknown) fed through a valve passing {@link SmartControlPipeBlockEntity#BASE_FLOW} mB/t fully open. */
    public float target(Mode mode,Action resolved,float pv,float sv,int capacity) {
        float kp=KP,ki=KI;
        if (mode==Mode.LEVEL && capacity>0) {
            // Ticks for a fully open valve to fill the vessel: a 1 % change of level takes that many hundredths of a tick of full flow.
            float fill=capacity/(float)net.createkombinat.block.entity.SmartControlPipeBlockEntity.BASE_FLOW;
            kp=fill/LEVEL_TICKS;ki=kp*PERIOD/(4*LEVEL_TICKS);
        }
        float e=error(mode,resolved,pv,sv);
        float d=Float.isNaN(lastPv) ? 0 : kp*DERIVATIVE_TICKS/PERIOD*(e-error(mode,resolved,lastPv,sv));
        lastPv=pv;
        float raw=kp*e+integral;
        // Anti-windup: integrate only inside the proportional band, and never further into an end the valve is already pinned at.
        if (Math.abs(kp*e)<0.5f && !(raw>=1 && e>0 || raw<=0 && e<0)) integral=Mth.clamp(integral+ki*e,0,1);
        return Mth.clamp(kp*e+integral+d,0,1);
    }
    /**
     * A ratio follower's step: the opening that passes {@code want} (a share of the full flow), fed forward, with an integral trimming what the line's
     * pressure takes off; the trim stops while the valve is pinned at an end.
     */
    public float follow(float want,float flow) {
        float e=want-flow,raw=want+integral;
        if (!(raw>=1 && e>0 || raw<=0 && e<0)) integral=Mth.clamp(integral+FOLLOW_TRIM*e,-1,1);
        lastPv=Float.NaN;
        return Mth.clamp(want+integral,0,1);
    }
    public static float error(Mode mode,Action resolved,float pv,float sv) { return (resolved==Action.REVERSE ? sv-pv : pv-sv)/mode.span; }
    /** The opening moves toward the target by at most {@link #DAMPING} per control step. */
    public static float damp(float opening,float target) { return opening+Mth.clamp(target-opening,-DAMPING,DAMPING); }
    /** Call once per control step, after {@link #target}. */
    public Status status(Mode mode,float pv,float sv,float target,float opening) {
        float off=Math.abs(pv-sv)/mode.span;
        deviationTicks=off>ALARM_BAND ? deviationTicks+PERIOD : 0;
        if (deviationTicks>=ALARM_TICKS) return Status.ALARM;
        return Math.abs(target-opening)>DAMPING || off>ADJUST_BAND ? Status.ADJUSTING : Status.STABLE;
    }
    public void reset() { integral=0;deviationTicks=0;lastPv=Float.NaN; }
    public void save(CompoundTag tag) { tag.putFloat("integral",integral);tag.putInt("deviation",deviationTicks); }
    public void load(CompoundTag tag) { integral=Mth.clamp(tag.getFloat("integral"),-1,1);deviationTicks=Math.max(0,tag.getInt("deviation")); }
}
