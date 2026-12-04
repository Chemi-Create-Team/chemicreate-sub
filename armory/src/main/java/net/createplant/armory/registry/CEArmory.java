package net.createplant.armory.registry;

import net.createplant.CreatePlant;
import net.createplant.armory.item.SteamGunAction;
import net.createplant.armory.item.SteamGunItem;
import net.createplant.armory.item.SteamHammerAction;
import net.createplant.armory.item.SteamHammerItem;
import net.createplant.item.PortableToolFluidHandler;
import net.createplant.item.SprayToolItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The portable armory: the flamethrower and liquid sprayer share the core spray tool; the steam tools are their own items. */
public final class CEArmory {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreatePlant.MOD_ID);

    public static final DeferredItem<SprayToolItem> FLAMETHROWER = spray("flamethrower", SprayToolItem.Kind.FLAME);
    public static final DeferredItem<SprayToolItem> CHEMICAL_SPRAYER = spray("chemical_sprayer", SprayToolItem.Kind.LIQUID);
    public static final DeferredItem<SteamGunItem> STEAM_GUN = ITEMS.register("steam_gun", () -> new SteamGunItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<SteamHammerItem> STEAM_HAMMER = ITEMS.register("steam_hammer", () -> new SteamHammerItem(new Item.Properties().stacksTo(1)));

    private CEArmory() { }

    private static DeferredItem<SprayToolItem> spray(String id, SprayToolItem.Kind kind) {
        return ITEMS.register(id, () -> new SprayToolItem(kind, new Item.Properties().stacksTo(1)));
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(CEArmory::capabilities);
        modEventBus.addListener(SteamGunAction::register);
        modEventBus.addListener(SteamHammerAction::register);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new PortableToolFluidHandler(stack),
            FLAMETHROWER.get(), CHEMICAL_SPRAYER.get(), STEAM_GUN.get(), STEAM_HAMMER.get());
    }
}
