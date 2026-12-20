package net.createkombinat.registry;

import java.util.List;
import net.createkombinat.CreateKombinat;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEBuildingMaterials {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    public static final DeferredItem<Item> CLINKER = ITEMS.registerSimpleItem("cement_clinker");
    public static final DeferredItem<Item> GROUND_CLINKER = ITEMS.registerSimpleItem("ground_clinker");
    public static final List<DeferredItem<Item>> MATERIALS = List.of(CLINKER, GROUND_CLINKER);

    private CEBuildingMaterials() { }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
