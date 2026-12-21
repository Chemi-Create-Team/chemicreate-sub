package net.createkombinat.client;

import java.util.WeakHashMap;
import net.createkombinat.block.entity.SuspensionField;
import net.minecraft.world.level.block.entity.BlockEntity;

record SuspensionView(SuspensionField from, SuspensionField to, float fraction) {
    private record Frame(SuspensionField previous, SuspensionField current, long tick) { }
    private static final WeakHashMap<BlockEntity, Frame> FRAMES = new WeakHashMap<>();

    static SuspensionView of(BlockEntity owner, SuspensionField field, float partial) {
        if (field == null || owner.getLevel() == null) {
            FRAMES.remove(owner);
            return null;
        }
        long tick = owner.getLevel().getGameTime();
        Frame frame = FRAMES.get(owner);
        if (frame == null || frame.current != field) {
            frame = new Frame(frame == null || tick - frame.tick > 40 ? field : frame.current, field, tick);
            FRAMES.put(owner, frame);
        }
        return new SuspensionView(frame.previous, field, Math.clamp((tick - frame.tick + partial) / 20, 0f, 1f));
    }

    float density(float x, float z) {
        return from.concentration(x, z) * (1 - fraction) + to.concentration(x, z) * fraction;
    }

    float bed(float x, float z) {
        return from.sludgeDepth(x, z) * (1 - fraction) + to.sludgeDepth(x, z) * fraction;
    }
}
