package net.createkombinat.client;

import java.util.ArrayList;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

public final class PlantWarningSounds {
    private record Alert(SoundInstance sound, int priority) { }
    private static final List<Alert> active = new ArrayList<>();
    private static int recovery;

    private PlantWarningSounds() { }

    public static void onSound(PlaySoundEvent event) {
        var sound = event.getSound();
        if (sound == null || !sound.getLocation().getNamespace().equals(CreateKombinat.MOD_ID)) return;
        int priority = switch (sound.getLocation().getPath()) {
            case "machine.burst", "machine.relief" -> 3;
            case "machine.vent", "machine.knock" -> 2;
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
            case "machine.strain" -> 16;
            case "machine.valve" -> 8;
            default -> 24;
        };
        if (distance >= range * range) {
            event.setSound(null);
            return;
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
