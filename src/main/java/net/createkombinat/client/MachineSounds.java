package net.createkombinat.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.createkombinat.block.entity.ReciprocatingCompressorBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Client-only, bounded discovery; block entities and server chunks never acquire audio state. */
public final class MachineSounds {
    static final int RANGE = 32, MAX_LOOPS = 24;
    private static final int MAX_PIPE_LOOPS = 4, PIPE_SPACING_SQUARED = 64;
    private static final int CHUNK_RADIUS = 6, SCAN_INTERVAL = 4, ENTITY_BUDGET = 128, CHUNK_BUDGET = 8, NEAR_CHUNKS = 9;
    private static final Map<BlockPos, Voice> VOICES = new LinkedHashMap<>();
    private static final List<ChunkPos> OFFSETS = offsets();
    private static ClientLevel level;
    private static ChunkPos origin;
    private static LevelChunk scanningChunk;
    private static Iterator<BlockEntity> scanning;
    private static int nearIndex, farIndex = NEAR_CHUNKS, ticks;
    private static boolean scanNearby;

    private MachineSounds() { }

    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (level != mc.level) { clear(mc);level = mc.level; }
        if (level == null || mc.player == null || mc.isPaused() || muted(mc)) { clear(mc);return; }
        Vec3 listener = mc.gameRenderer.getMainCamera().getPosition();
        ticks++;
        var iterator = VOICES.values().iterator();
        while (iterator.hasNext()) {
            var voice = iterator.next();
            if (!voice.update(mc, listener)) {
                voice.finish(mc);iterator.remove();
            }
        }
        if (ticks % SCAN_INTERVAL == 0) discover(mc, listener);
    }

    private static boolean muted(Minecraft mc) {
        return mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0 || mc.options.getSoundSourceVolume(SoundSource.BLOCKS) <= 0;
    }

    private static void discover(Minecraft mc, Vec3 listener) {
        var nextOrigin = new ChunkPos(BlockPos.containing(listener));
        if (!nextOrigin.equals(origin)) { resetScan();origin = nextOrigin; }
        int entities = 0, chunks = 0;
        while (entities < ENTITY_BUDGET && chunks < CHUNK_BUDGET) {
            if (scanning == null) {
                var offset = nextOffset();
                scanningChunk = level.getChunkSource().getChunk(origin.x + offset.x, origin.z + offset.z, ChunkStatus.FULL, false);
                chunks++;
                if (scanningChunk == null) continue;
                // The scan resumes on later ticks, so it walks a copy: the chunk's own map may change in between.
                scanning = List.copyOf(scanningChunk.getBlockEntities().values()).iterator();
            }
            if (level.getChunkSource().getChunk(scanningChunk.getPos().x, scanningChunk.getPos().z, ChunkStatus.FULL, false) != scanningChunk) {
                scanning = null;scanningChunk = null;continue;
            }
            if (!scanning.hasNext()) { scanning = null;scanningChunk = null;continue; }
            var be = scanning.next();entities++;
            if (be == null || be.isRemoved() || VOICES.containsKey(be.getBlockPos()) || Vec3.atCenterOf(be.getBlockPos()).distanceToSqr(listener) > 96 * 96) continue;
            var source = MachineSoundSource.find(be);
            if (source == null || VOICES.containsKey(source.owner().getBlockPos()) || !source.active()
                || source.position().distanceToSqr(listener) > source.range() * source.range()) continue;
            if (source.pipe() && !roomForPipe(mc, source, listener)) continue;
            if (VOICES.size() == MAX_LOOPS) {
                if (source.pipe()) continue;
                var farthest = VOICES.values().stream().max(Comparator.<Voice, Boolean>comparing(voice -> voice.source.pipe())
                    .thenComparingDouble(voice -> voice.source.position().distanceToSqr(listener))).orElseThrow();
                if (!farthest.source.pipe() && source.position().distanceToSqr(listener) + 4 >= farthest.source.position().distanceToSqr(listener)) continue;
                stop(mc, farthest);
            }
            var voice = new Voice(source);
            VOICES.put(source.owner().getBlockPos(), voice);
            if (voice.loop != null) mc.getSoundManager().play(voice.loop);
        }
    }

    private static ChunkPos nextOffset() {
        scanNearby = !scanNearby;
        if (scanNearby) {
            var near = OFFSETS.get(nearIndex);
            nearIndex = (nearIndex + 1) % NEAR_CHUNKS;
            return near;
        }
        var far = OFFSETS.get(farIndex++);
        if (farIndex == OFFSETS.size()) farIndex = NEAR_CHUNKS;
        return far;
    }

    private static void resetScan() {
        scanning = null;scanningChunk = null;origin = null;nearIndex = 0;farIndex = NEAR_CHUNKS;scanNearby = false;
    }

    private static boolean roomForPipe(Minecraft mc, MachineSoundSource source, Vec3 listener) {
        Voice nearby = null, farthest = null;
        double distance = source.position().distanceToSqr(listener), farthestDistance = 0;
        int pipes = 0;
        for (Voice voice : VOICES.values()) {
            if (!voice.source.pipe()) continue;
            pipes++;
            double otherDistance = voice.source.position().distanceToSqr(listener);
            if (source.kind() == voice.source.kind() && source.position().distanceToSqr(voice.source.position()) < PIPE_SPACING_SQUARED) {
                if (nearby != null || distance + 4 >= otherDistance) return false;
                nearby = voice;
            }
            if (farthest == null || otherDistance > farthestDistance) {
                farthest = voice;
                farthestDistance = otherDistance;
            }
        }
        if (nearby != null) stop(mc, nearby);
        else if (pipes >= MAX_PIPE_LOOPS) {
            if (distance + 4 >= farthestDistance) return false;
            stop(mc, farthest);
        }
        return true;
    }

    private static void stop(Minecraft mc, Voice voice) {
        voice.finish(mc);
        VOICES.remove(voice.source.owner().getBlockPos());
    }

    static int activeCount() { return VOICES.size(); }
    static boolean contains(BlockPos owner) { return VOICES.containsKey(owner); }
    static SoundInstance instance(BlockPos owner) {
        var voice = VOICES.get(owner);
        return voice == null ? null : voice.instance();
    }

    static void clear(Minecraft mc) {
        for (var voice : VOICES.values()) voice.finish(mc);
        VOICES.clear();resetScan();ticks = 0;
    }

    private static List<ChunkPos> offsets() {
        var result = new ArrayList<ChunkPos>();
        for (int x = -CHUNK_RADIUS; x <= CHUNK_RADIUS; x++) for (int z = -CHUNK_RADIUS; z <= CHUNK_RADIUS; z++) result.add(new ChunkPos(x, z));
        result.sort(Comparator.comparingInt(offset -> offset.x * offset.x + offset.z * offset.z));
        return List.copyOf(result);
    }

    private static final class Voice {
        private final MachineSoundSource source;
        private final int started = ticks;
        private final Loop loop;
        private SoundInstance strike;
        private double phase;

        private Voice(MachineSoundSource source) {
            this.source = source;
            loop = source.kind() == MachineSoundSource.Kind.COMPRESSOR ? null : new Loop(source);
            var pos = source.owner().getBlockPos();
            phase = 1 - Math.floorMod(pos.getX() + pos.getZ(), 3) / 3d;
        }

        private boolean update(Minecraft mc, Vec3 listener) {
            if (loop != null)
                return loop.valid(listener) && (ticks % 20 != 0 || source.intact()
                    && (ticks - started <= 20 || mc.getSoundManager().isActive(loop)));
            if (source.owner().getLevel() != level || source.position().distanceToSqr(listener) > source.range() * source.range()) return false;
            float rpm = source.compressorRpm();
            if (rpm <= 0) return false;
            var compressor = (ReciprocatingCompressorBlockEntity) source.owner();
            // One delivery stroke per connected cylinder per turn. Allow the pitched-down transient to decay.
            phase += Math.min(.25, rpm * Integer.bitCount(compressor.connectedSides()) / 1200d);
            if (phase >= 1) {
                phase -= 1;
                float speed = Mth.sqrt(Mth.clamp(rpm / 192, 0, 1));
                float volume = source.kind().volume * Mth.lerp(speed, .24f, 1) * (compressor.flow() > 0 ? 1 : .45f);
                float pitch = Mth.lerp(speed, .61f, .82f);
                if (strike != null) mc.getSoundManager().stop(strike);
                strike = new SimpleSoundInstance(source.kind().event.get(), SoundSource.BLOCKS, volume, pitch,
                    SoundInstance.createUnseededRandom(), source.owner().getBlockPos());
                mc.getSoundManager().play(strike);
            }
            return true;
        }

        private SoundInstance instance() { return loop == null ? strike : loop; }

        private void finish(Minecraft mc) {
            if (loop != null) loop.finish();
            if (instance() != null) mc.getSoundManager().stop(instance());
        }
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final MachineSoundSource source;

        private Loop(MachineSoundSource source) {
            super(source.kind().event.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.source = source;
            looping = true;delay = 0;relative = false;volume = source.volume();pitch = source.pitch();
            x = source.position().x;y = source.position().y;z = source.position().z;
        }

        private boolean valid(Vec3 listener) {
            return !isStopped() && source.owner().getLevel() == level
                && source.position().distanceToSqr(listener) <= source.range() * source.range() && source.active();
        }

        @Override public void tick() {
            var mc = Minecraft.getInstance();
            if (mc.level != level || mc.player == null || muted(mc) || !valid(mc.gameRenderer.getMainCamera().getPosition())) {
                finish();
                return;
            }
            volume += (source.volume() - volume) * .2f;
            pitch += (source.pitch() - pitch) * .2f;
        }

        private void finish() { stop(); }
    }
}
