package net.createkombinat.transport;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server-owned grade compatibility and released-gas settings, synchronized by NeoForge. */
public final class TransportConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue GAS_EXPLOSIONS;
    private static final ModConfigSpec.IntValue CLEAN_RPM, DIRTY_RANGE, BOOST;

    public static int cleanRpm() { return SPEC.isLoaded() ? CLEAN_RPM.getAsInt() : 4; }
    public static int dirtyRange() { return SPEC.isLoaded() ? DIRTY_RANGE.getAsInt() : 13; }
    public static int turbulentRpm() { return cleanRpm() + dirtyRange(); }
    public static int flocculantBoost() { return SPEC.isLoaded() ? BOOST.getAsInt() : 2; }

    static {
        var b = new ModConfigSpec.Builder();
        b.push("released_gas");
        GAS_EXPLOSIONS=b.comment("Allow released flammable gas to ignite and explode.").define("flammableGasExplosions",true);
        b.pop();
        b.push("clarifier");
        CLEAN_RPM = b.defineInRange("maxCleanRpm", 4, 1, 255);
        DIRTY_RANGE = b.comment("RPM above maxCleanRpm at which separation stops.").defineInRange("turbulenceOffsetRpm", 13, 1, 255);
        BOOST = b.defineInRange("flocculantSpeedMultiplier", 2, 1, 64);
        b.pop(); SPEC = b.build();
    }
    private TransportConfig() { }
}
