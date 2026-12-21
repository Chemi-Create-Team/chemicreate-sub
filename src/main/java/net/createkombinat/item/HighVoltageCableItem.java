package net.createkombinat.item;

import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import com.george_vi.electroenergetics.simulation.WireType;
import java.util.function.Supplier;

public final class HighVoltageCableItem extends WireSpoolItem {
    public HighVoltageCableItem(Properties properties, Supplier<WireType> wire) {
        super(properties, wire);
    }

}
