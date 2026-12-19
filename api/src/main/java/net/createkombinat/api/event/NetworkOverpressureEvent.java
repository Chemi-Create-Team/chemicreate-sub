package net.createkombinat.api.event;

import net.createkombinat.api.capability.IPressureFluidNode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Fired on the game bus each tick a node is above its design pressure. Cancel it after relieving the pressure to prevent the burst. */
public class NetworkOverpressureEvent extends Event implements ICancellableEvent {
    private final Level level;
    private final BlockPos pos;
    private final IPressureFluidNode node;

    public NetworkOverpressureEvent(Level level,BlockPos pos,IPressureFluidNode node) { this.level=level;this.pos=pos;this.node=node; }

    public Level getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public IPressureFluidNode getNode() { return node; }
}
