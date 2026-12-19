package net.createkombinat.registry;

import java.util.Map;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.item.HazardSuitItem;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredItem;

public final class CEPressureInfrastructure {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, CreateKombinat.MOD_ID);

    private static final Holder<ArmorMaterial> HAZARD = MATERIALS.register("chemical_hazard", () -> new ArmorMaterial(
        Map.of(ArmorItem.Type.BOOTS, 2, ArmorItem.Type.LEGGINGS, 3, ArmorItem.Type.CHESTPLATE, 4, ArmorItem.Type.HELMET, 2, ArmorItem.Type.BODY, 0),
        8, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(CreateKombinat.location("chemical_hazard"))), 0, 0));
    public static final DeferredItem<HazardSuitItem> HELMET = armor("hazard_helmet", ArmorItem.Type.HELMET, 1200);
    public static final DeferredItem<HazardSuitItem> CHEST = armor("hazard_chestplate", ArmorItem.Type.CHESTPLATE, 280);
    public static final DeferredItem<HazardSuitItem> LEGS = armor("hazard_leggings", ArmorItem.Type.LEGGINGS, 260);
    public static final DeferredItem<HazardSuitItem> BOOTS = armor("hazard_boots", ArmorItem.Type.BOOTS, 220);

    private CEPressureInfrastructure() { }

    private static DeferredItem<HazardSuitItem> armor(String id, ArmorItem.Type slot, int durability) {
        return ITEMS.register(id, () -> new HazardSuitItem(HAZARD, slot, new Item.Properties().durability(durability).setNoRepair()));
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        MATERIALS.register(bus);
    }
}
