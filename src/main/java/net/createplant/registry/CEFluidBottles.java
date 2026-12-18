package net.createplant.registry;

import java.util.function.Supplier;
import net.createplant.CreatePlant;
import net.createplant.item.FluidBottleHandler;
import net.createplant.item.FluidBottleItem;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A glass bottle takes 250 mB of any fluid that has no bottle of its own, and gives it back as a glass bottle. */
public final class CEFluidBottles {
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(CreatePlant.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,CreatePlant.MOD_ID);
    public static final Supplier<DataComponentType<SimpleFluidContent>> CONTENTS=COMPONENTS.register("fluid_bottle_contents",()->DataComponentType.<SimpleFluidContent>builder()
        .persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());
    public static final DeferredItem<FluidBottleItem> FLUID_BOTTLE=ITEMS.register("fluid_bottle",()->new FluidBottleItem(new Item.Properties().stacksTo(16)));

    private CEFluidBottles() { }
    public static void register(IEventBus bus) {
        ITEMS.register(bus);COMPONENTS.register(bus);
        bus.addListener(CEFluidBottles::capabilities);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM,(stack,context)->new FluidBottleHandler(stack),FLUID_BOTTLE.get(),Items.GLASS_BOTTLE);
    }
}
