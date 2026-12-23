package net.createkombinat.client;

import java.util.Map;
import java.util.WeakHashMap;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.minecraft.util.Mth;

/** Presentation only: the connected electrolyte shares one damped sample. */
final class ElectrolysisDisplayState {
    static final int FEED = 0;
    private static final Map<ElectrolysisControllerBlockEntity, ElectrolysisDisplayState> STATES = new WeakHashMap<>();
    private final float[] values = new float[1];
    private float time = Float.NaN;

    static ElectrolysisDisplayState sample(ElectrolysisControllerBlockEntity owner, float time) {
        var state = STATES.computeIfAbsent(owner, key -> new ElectrolysisDisplayState());
        if (time == state.time) return state;
        float dt = time - state.time;
        float chase = !Float.isFinite(dt) || dt < 0 || dt > 100 ? 1 : 1 - (float) Math.exp(-Mth.clamp(dt, 0, 5) / 3.5f);
        int capacity = Math.max(1, owner.cells().size() * net.createkombinat.block.entity.ElectrolysisCellBlockEntity.CAPACITY);
        state.chase(FEED, owner.stored(0) / (float) capacity, chase);
        state.time = time;
        return state;
    }

    private void chase(int index, float target, float amount) { values[index] += (Mth.clamp(target, 0, 1) - values[index]) * amount; }
    float value(int index) { return values[index]; }
}
