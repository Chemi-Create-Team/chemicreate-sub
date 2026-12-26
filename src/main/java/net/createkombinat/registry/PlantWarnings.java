package net.createkombinat.registry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.createkombinat.thermal.Steam;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.fluids.FluidStack;

/** Refresh a single client loop per outlet while material is escaping. */
public final class PlantWarnings {
    private static final Map<ServerLevel, LinkedHashMap<Vec3, Long>> OUTLETS = new WeakHashMap<>();

    private PlantWarnings() { }

    public static void vent(ServerLevel level, BlockPos pos, FluidStack gas) {
        if (gas.isEmpty()) return;
        if (Steam.is(gas)) steam(level, pos, .58f);
        else discharge(level, pos, CEMachineSounds.VENT.get(), .55f);
    }

    public static void steam(ServerLevel level, BlockPos pos, float volume) {
        discharge(level, pos, CEMachineSounds.STEAM_VENT.get(), volume);
    }

    public static void relief(ServerLevel level, BlockPos pos) {
        discharge(level, pos, CEMachineSounds.RELIEF.get(), .9f);
    }

    private static void discharge(ServerLevel level, BlockPos pos, SoundEvent sound, float volume) {
        discharge(level, Vec3.atCenterOf(pos), sound, volume);
    }

    public static boolean pipe(ServerLevel level, Vec3 mouth, FluidStack gas) {
        boolean steam = Steam.is(gas);
        return discharge(level, mouth, steam ? CEMachineSounds.STEAM_VENT.get() : CEMachineSounds.VENT.get(), steam ? .58f : .55f);
    }

    private static boolean discharge(ServerLevel level, Vec3 pos, SoundEvent sound, float volume) {
        var outlets = OUTLETS.computeIfAbsent(level, ignored -> new LinkedHashMap<>());
        long now = level.getGameTime();
        if (now < outlets.getOrDefault(pos, Long.MIN_VALUE)) return false;
        if (outlets.size() >= 1024) outlets.pollFirstEntry();
        outlets.put(pos, now + 6);
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.BLOCKS, volume, .97f + level.random.nextFloat() * .06f);
        return true;
    }

    public static void play(ServerLevel level, BlockPos pos, SoundEvent event, float volume) {
        level.playSound(null, pos, event, SoundSource.BLOCKS, volume, .92f + level.random.nextFloat() * .22f);
    }
}
