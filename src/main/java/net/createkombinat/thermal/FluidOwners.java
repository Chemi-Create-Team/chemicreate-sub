package net.createkombinat.thermal;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Lets an addon name the machine that owns a fluid inventory at a pipe end, so pipe flow shares one budget per machine. */
public final class FluidOwners {
    private static final List<BiFunction<Level, BlockPos, Object>> RESOLVERS = new CopyOnWriteArrayList<>();
    private FluidOwners() { }

    public static void register(BiFunction<Level, BlockPos, Object> resolver) { RESOLVERS.add(resolver); }

    /** The owning machine at the position, or null when no addon claims it. */
    public static Object at(Level level, BlockPos pos) {
        for (var resolver : RESOLVERS) {
            var owner = resolver.apply(level, pos);
            if (owner != null) return owner;
        }
        return null;
    }
}
