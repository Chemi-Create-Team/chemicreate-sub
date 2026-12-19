package net.createkombinat.api.event;

import net.createkombinat.api.fluid.PhaseState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;

/** Fired on the game bus when flash boiling or condensation in a vessel moves more than the threshold within one tick. */
public class PhaseTransitionEvent extends Event {
    private final Level level;
    private final BlockPos pos;
    private final ResourceLocation species;
    private final PhaseState from,to;
    private final double moles;

    public PhaseTransitionEvent(Level level,BlockPos pos,ResourceLocation species,PhaseState from,PhaseState to,double moles) {
        this.level=level;this.pos=pos;this.species=species;this.from=from;this.to=to;this.moles=moles;
    }

    public Level getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public ResourceLocation getSpecies() { return species; }
    public PhaseState getFrom() { return from; }
    public PhaseState getTo() { return to; }
    public double getMoles() { return moles; }
}
