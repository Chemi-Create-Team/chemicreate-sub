package net.createkombinat.client;

import com.simibubi.create.AllPartialModels;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createkombinat.CreateKombinat;

public final class IronSpoutModels {
    private static final PartialModel TOP = part("top"), MIDDLE = part("middle"), BOTTOM = part("bottom");

    private static PartialModel part(String name) {
        return PartialModel.of(CreateKombinat.location("block/iron_spout/" + name));
    }

    public static void init() { }

    public static PartialModel iron(PartialModel original) {
        if (original == AllPartialModels.SPOUT_TOP) return TOP;
        if (original == AllPartialModels.SPOUT_MIDDLE) return MIDDLE;
        return original == AllPartialModels.SPOUT_BOTTOM ? BOTTOM : original;
    }
}
