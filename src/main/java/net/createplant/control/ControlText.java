package net.createplant.control;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/** Goggle and action-bar wording shared by the valve and the panel. */
public final class ControlText {
    public static final String KEY="instrument.create_refinery_n_reactors.";
    private ControlText() { }
    public static Component value(ControlLoop.Mode mode,float value) {
        return Component.literal(String.format(Locale.ROOT,mode==ControlLoop.Mode.PRESS ? "%.1f %s" : mode==ControlLoop.Mode.TEMP ? "%.0f %s" : "%.1f %s",value,mode.unit));
    }
    public static Component mode(ControlLoop.Mode mode) { return Component.translatable(KEY+"mode."+mode.name().toLowerCase(Locale.ROOT)); }
    public static Component status(ControlLoop.Status status) { return Component.translatable(KEY+"status."+status.name().toLowerCase(Locale.ROOT)); }
    public static int percent(float opening) { return Math.round(opening*100); }
    /** The machine's name and coordinates; a master that is not loaded shows its coordinates only. */
    public static Component machine(Level level,BlockPos master) {
        var name=level!=null && level.hasChunkAt(master) ? level.getBlockState(master).getBlock().getName() : Component.translatable(KEY+"unloaded");
        return Component.translatable(KEY+"machine",name,master.getX(),master.getY(),master.getZ());
    }
}
