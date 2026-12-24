package net.createkombinat.registry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Repeated transfers through an outlet share a short hiss. Only committed releases call this. */
public final class PlantWarnings {
    private static final Map<ServerLevel, LinkedHashMap<BlockPos, Long>> OUTLETS = new WeakHashMap<>();

    private PlantWarnings() { }

    public static void discharge(ServerLevel level, BlockPos pos, boolean relief) {
        var outlets = OUTLETS.computeIfAbsent(level, ignored -> new LinkedHashMap<>());
        long now = level.getGameTime();
        if (now < outlets.getOrDefault(pos, Long.MIN_VALUE)) return;
        if (outlets.size() >= 1024) outlets.pollFirstEntry();
        outlets.put(pos.immutable(), now + (relief ? 20 : 12));
        play(level, pos, relief ? CEMachineSounds.RELIEF.get() : CEMachineSounds.VENT.get(), relief ? .9f : .72f);
    }

    public static void play(ServerLevel level, BlockPos pos, SoundEvent event, float volume) {
        level.playSound(null, pos, event, SoundSource.BLOCKS, volume, .92f + level.random.nextFloat() * .22f);
    }
}
