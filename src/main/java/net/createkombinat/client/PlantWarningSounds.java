package net.createkombinat.client;

import java.util.ArrayList;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

public final class PlantWarningSounds {
    private record Alert(SoundInstance sound, int priority) { }
    private static final List<Alert> active = new ArrayList<>();
    private static int recovery;

    private PlantWarningSounds() { }

    // Server refreshes are six ticks apart. Bridge uneven transfers without restarting the sample.
    private static final class Jet extends AbstractTickableSoundInstance {
        private int quietTicks;
        private float target;

        Jet(SoundInstance source) {
            super(SoundEvent.createVariableRangeEvent(source.getLocation()), source.getSource(), SoundInstance.createUnseededRandom());
            x = source.getX();
            y = source.getY();
            z = source.getZ();
            pitch = source.getPitch();
            looping = true;
            refresh(source);
            volume = target * .15f;
        }

        boolean matches(SoundInstance source) {
            return !isStopped() && getLocation().equals(source.getLocation())
                && x == source.getX() && y == source.getY() && z == source.getZ();
        }

        void refresh(SoundInstance source) {
            quietTicks = 0;
            target = source.getVolume();
        }

        @Override public void tick() {
            if (++quietTicks <= 13) volume += (target - volume) * .55f;
            else if (quietTicks < 20) volume *= .57f;
            else stop();
        }
    }

    public static void onSound(PlaySoundEvent event) {
        var sound = event.getSound();
        if (sound == null || !sound.getLocation().getNamespace().equals(CreateKombinat.MOD_ID)) return;
        int priority = switch (sound.getLocation().getPath()) {
            case "machine.burst", "machine.relief" -> 3;
            case "machine.vent", "machine.steam_vent", "machine.knock" -> 2;
            case "machine.strain", "machine.surge" -> 1;
            case "machine.valve" -> 0;
            default -> -1;
        };
        if (priority < 0) return;
        var mc = Minecraft.getInstance();
        double distance = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(sound.getX(), sound.getY(), sound.getZ());
        int range = switch (sound.getLocation().getPath()) {
            case "machine.burst" -> 48;
            case "machine.relief" -> 40;
            case "machine.strain", "machine.steam_vent" -> 16;
            case "machine.valve" -> 8;
            default -> 24;
        };
        if (distance >= range * range) {
            event.setSound(null);
            return;
        }
        boolean jet = switch (sound.getLocation().getPath()) {
            case "machine.vent", "machine.steam_vent", "machine.relief" -> true;
            default -> false;
        };
        if (jet) {
            // PlaySoundEvent precedes vanilla resolution of the sound's pitch and volume.
            if (sound.resolve(mc.getSoundManager()) == null) return;
            for (var alert : active) {
                if (alert.sound instanceof Jet existing && existing.matches(sound) && mc.getSoundManager().isActive(existing)) {
                    existing.refresh(sound);
                    event.setSound(null);
                    return;
                }
            }
        }
        if (active.size() >= MachineSounds.MAX_WARNINGS) {
            var weakest = active.getFirst();
            for (var alert : active) if (alert.priority < weakest.priority) weakest = alert;
            if (weakest.priority < priority) {
                mc.getSoundManager().stop(weakest.sound);
                active.remove(weakest);
            } else if (priority < 2 || active.size() >= 8 || active.size() + MachineSounds.activeCount() >= MachineSounds.MAX_LOOPS
                    && !MachineSounds.releaseDistantVoice(mc)) {
                event.setSound(null);
                return;
            }
        }
        if (jet) {
            sound = new Jet(sound);
            event.setSound(sound);
        }
        active.add(new Alert(sound, priority));
        if (priority > 0 && distance <= 24 * 24)
            recovery = 20;
    }

    static int count() { return active.size(); }
    static float gain() { return 1 - recovery * .01f; }

    static void tick(Minecraft mc) {
        if (recovery > 0) recovery--;
        active.removeIf(alert -> !mc.getSoundManager().isActive(alert.sound));
    }

    static void clear(Minecraft mc) {
        for (var alert : active) mc.getSoundManager().stop(alert.sound);
        active.clear();
        recovery = 0;
    }
}
