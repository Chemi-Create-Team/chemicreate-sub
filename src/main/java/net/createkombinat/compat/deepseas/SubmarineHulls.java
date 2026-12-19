package net.createkombinat.compat.deepseas;

import java.util.Map;

/**
 * The pressure hulls of Create: Deep Seas submarines, as block id to base depth and implosion chance. No Kombinat block is a hull now;
 * the Deep Seas mixin still reads this table. Referenced only by that mixin, so nothing here needs Deep Seas loaded.
 */
public final class SubmarineHulls {
    public record Hull(int maxWaterDepth, float implosionChance) { }
    public static final Map<String, Hull> HULLS = Map.of();
    private SubmarineHulls() { }
}
