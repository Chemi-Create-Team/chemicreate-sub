package net.createkombinat.registry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.createkombinat.thermal.Steam;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.fluids.FluidStack;

/** Repeated transfers through an outlet share a short hiss. Only committed releases call this. */
public final class PlantWarnings {
    private static final Map<ServerLevel, LinkedHashMap<BlockPos, Long>> OUTLETS = new WeakHashMap<>();

    private PlantWarnings() { }

    public static void vent(ServerLevel level, BlockPos pos, FluidStack gas) {
        if (gas.isEmpty()) return;
        if (Steam.is(gas)) steam(level, pos, .58f);
        else discharge(level, pos, CEMachineSounds.VENT.get(), .55f, 16);
    }

    public static void steam(ServerLevel level, BlockPos pos, float volume) {
        discharge(level, pos, CEMachineSounds.STEAM_VENT.get(), volume, 16);
    }

    public static void relief(ServerLevel level, BlockPos pos) {
        discharge(level, pos, CEMachineSounds.RELIEF.get(), .9f, 24);
    }

    private static void discharge(ServerLevel level, BlockPos pos, SoundEvent sound, float volume, int interval) {
        var outlets = OUTLETS.computeIfAbsent(level, ignored -> new LinkedHashMap<>());
        long now = level.getGameTime();
        if (now < outlets.getOrDefault(pos, Long.MIN_VALUE)) return;
        if (outlets.size() >= 1024) outlets.pollFirstEntry();
        outlets.put(pos.immutable(), now + interval);
        level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, .97f + level.random.nextFloat() * .06f);
    }

    public static void play(ServerLevel level, BlockPos pos, SoundEvent event, float volume) {
        level.playSound(null, pos, event, SoundSource.BLOCKS, volume, .92f + level.random.nextFloat() * .22f);
    }
}
