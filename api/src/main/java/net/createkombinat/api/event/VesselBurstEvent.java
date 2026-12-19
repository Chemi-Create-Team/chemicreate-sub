package net.createkombinat.api.event;

import net.createkombinat.api.fluid.FluidMixture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;

/** Fired on the game bus when an overpressure was not relieved and the vessel bursts, with the contents it releases. */
public class VesselBurstEvent extends Event {
    private final Level level;
    private final BlockPos pos;
    private final FluidMixture released;

    public VesselBurstEvent(Level level,BlockPos pos,FluidMixture released) { this.level=level;this.pos=pos;this.released=released; }

    public Level getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public FluidMixture getReleased() { return released; }
}
