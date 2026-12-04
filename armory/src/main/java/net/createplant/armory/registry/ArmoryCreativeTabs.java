package net.createplant.armory.registry;

import net.createplant.armory.CreateRnrArmory;
import net.createplant.registry.CECreativeModeTabs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Gives the armory addon its own creative tab and places its items within the core groups. */
public final class ArmoryCreativeTabs {
    private ArmoryCreativeTabs() { }

    private static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateRnrArmory.MOD_ID);

    public static void register(IEventBus modEventBus) {
        CECreativeModeTabs.addonTab(TABS, CreateRnrArmory.MOD_ID, "itemGroup.%s.base".formatted(CreateRnrArmory.MOD_ID),
            () -> CEArmory.STEAM_GUN.toStack());
        TABS.register(modEventBus);
        CECreativeModeTabs.insertAfter("fire_extinguisher", "flamethrower", "chemical_sprayer", "steam_gun", "steam_hammer");
    }
}
