package net.createkombinat.cloud;

import java.util.List;
import java.util.WeakHashMap;
import net.createkombinat.registry.CESafety;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;

public final class GasClouds {
    public static final int DETECTOR_REACH = 4;
    private static final int MAX_PER_CHUNK = 8;
    /** A new leak builds its cloud at once so it can merge and be sensed; scheduled rebuilds share a smaller budget. */
    private static final int REBUILDS_PER_TICK = 4, FIRST_BUILDS_PER_TICK = 64;
    private static final WeakHashMap<ServerLevel, RebuildBudget> REBUILDS = new WeakHashMap<>(), FIRST_BUILDS = new WeakHashMap<>();

    private static final class RebuildBudget {
        long tick = Long.MIN_VALUE;
        int used;
    }

    private GasClouds() { }

    // Harmless vents need only a short tracer, not a persistent gas entity.
    private static final WeakHashMap<ServerLevel, java.util.Map<Long, Long>> TRACERS = new WeakHashMap<>();

    public static void traceRelease(ServerLevel level, BlockPos pos) {
        var vents = TRACERS.computeIfAbsent(level, ignored -> new java.util.HashMap<>());
        long now = level.getGameTime();
        long key = pos.asLong();
        if (now < vents.getOrDefault(key, Long.MIN_VALUE)) return;
        if (vents.size() >= 256) vents.values().removeIf(until -> until <= now);
        if (vents.size() >= 256) return;
        vents.put(key, now + 5);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, GasCloudStyles.COLORLESS_PARTICLE),
            pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 2, .16, .12, .16, .015);
    }

    public static boolean supported(FluidStack stack) {
        return !stack.isEmpty() && net.createkombinat.thermal.FluidState.gas(stack) && GasCloudStyles.find(GasCloudStyles.id(stack)) != null;
    }

    public static void release(ServerLevel level, BlockPos pos, FluidStack stack) { release(level, pos, stack, false); }

    /** {@code inert} marks gas that has already burnt in a flare: its cloud keeps the gas but cannot ignite. */
    public static void release(ServerLevel level, BlockPos pos, FluidStack stack, boolean inert) {
        if (net.createkombinat.mixture.MixtureHelper.isMixture(stack)) {
            for (var component : net.createkombinat.mixture.MixtureHelper.components(stack)) release(level, pos, component, inert);
            return;
        }
        if (stack.isEmpty() || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) return;
        if (!supported(stack)) {
            if (net.createkombinat.thermal.FluidState.gas(stack)) traceRelease(level, pos);
            return;
        }

        for (var cloud : in(level, new AABB(pos).inflate(1))) {
            if (cloud.compatible(stack, inert) && cloud.touchesSource(pos)) {
                cloud.merge(stack);
                return;
            }
        }

        var chunk = new ChunkPos(pos);
        var area = new AABB(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
            chunk.getMaxBlockX() + 1, level.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1);
        var local = level.getEntitiesOfClass(GasCloud.class, includeAnchors(area), cloud -> chunk.equals(cloud.chunkPosition()) && cloud.isAlive());
        if (local.size() >= MAX_PER_CHUNK) {
            GasCloud nearest = null;
            double closest = Double.MAX_VALUE;
            for (var cloud : local) {
                double distance = cloud.blockPosition().distSqr(pos);
                if (distance < closest && cloud.compatible(stack, inert)) {
                    nearest = cloud;
                    closest = distance;
                }
            }
            if (nearest != null) nearest.merge(stack);
            return;
        }

        var cloud = new GasCloud(CESafety.GAS_CLOUD.get(), level);
        cloud.initialize(pos, stack, inert);
        if (level.addFreshEntity(cloud) && takeSlot(FIRST_BUILDS, level, FIRST_BUILDS_PER_TICK)) cloud.rebuild();
    }

    static boolean takeRebuildSlot(ServerLevel level) { return takeSlot(REBUILDS, level, REBUILDS_PER_TICK); }

    private static boolean takeSlot(WeakHashMap<ServerLevel, RebuildBudget> budgets, ServerLevel level, int limit) {
        var budget = budgets.computeIfAbsent(level, ignored -> new RebuildBudget());
        long time = level.getGameTime();
        if (budget.tick != time) {
            budget.tick = time;
            budget.used = 0;
        }
        if (budget.used >= limit) return false;
        budget.used++;
        return true;
    }

    public static List<GasCloud> in(Level level, AABB area) {
        return level.getEntitiesOfClass(GasCloud.class, includeAnchors(area),
            cloud -> cloud.isAlive() && cloud.getBoundingBox().intersects(area));
    }

    private static AABB includeAnchors(AABB box) {
        // Entity sections are indexed by the release position even when the visible cloud extends past it.
        return box.inflate(CloudVolume.HORIZONTAL_REACH, CloudVolume.VERTICAL_REACH, CloudVolume.HORIZONTAL_REACH)
            .expandTowards(0, CloudVolume.DOWNWARD_REACH - CloudVolume.VERTICAL_REACH, 0);
    }

    public static int signal(ServerLevel level, BlockPos detector) {
        var clouds = in(level, new AABB(detector).inflate(DETECTOR_REACH));
        if (clouds.isEmpty()) return 0;
        var reachable = CloudVolume.reachable(level, detector, DETECTOR_REACH);
        int signal = 0;
        for (var cloud : clouds) {
            var pos = cloud.volume().nearest(detector, reachable);
            if (pos == null) continue;
            double distance = Math.sqrt(detector.distSqr(pos));
            signal = Math.max(signal, (int) Math.ceil(15 * cloud.charge() * (1 - distance / (DETECTOR_REACH + 1))));
        }
        return signal;
    }

    public static FluidStack collect(ServerLevel level, BlockPos intake, FluidStack stored, int limit) {
        if (limit <= 0) return FluidStack.EMPTY;
        var clouds = in(level, new AABB(intake).inflate(DETECTOR_REACH));
        if (clouds.isEmpty()) return FluidStack.EMPTY;
        var reachable = CloudVolume.reachable(level, intake, DETECTOR_REACH);
        GasCloud nearest = null;
        double closest = Double.MAX_VALUE;
        for (var cloud : clouds) {
            if (!stored.isEmpty() && !cloud.compatible(stored)) continue;
            var cell = cloud.volume().nearest(intake, reachable);
            if (cell == null) continue;
            double distance = intake.distSqr(cell);
            if (distance < closest) {
                nearest = cloud;
                closest = distance;
            }
        }
        return nearest == null ? FluidStack.EMPTY : nearest.extract(limit);
    }
}
