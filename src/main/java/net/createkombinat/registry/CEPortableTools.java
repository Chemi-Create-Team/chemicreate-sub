package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.item.PipeConfiguratorItem;
import net.createkombinat.item.PortableToolFluidHandler;
import net.createkombinat.item.SprayToolItem;
import net.createkombinat.safety.DazedEffect;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEPortableTools {
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(Registries.MOB_EFFECT,CreateKombinat.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,CreateKombinat.MOD_ID);
    public static final Supplier<DataComponentType<SimpleFluidContent>> CONTENTS=COMPONENTS.register("spray_tool_contents",()->DataComponentType.<SimpleFluidContent>builder()
        .persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());
    public static final DeferredItem<SprayToolItem> FIRE_EXTINGUISHER=tool("fire_extinguisher",SprayToolItem.Kind.EXTINGUISHER);
    public static final DeferredItem<PipeConfiguratorItem> PIPE_CONFIGURATOR=ITEMS.register("pipe_configurator",()->new PipeConfiguratorItem(new Item.Properties().stacksTo(1)));
    public static final Holder<MobEffect> DAZED=EFFECTS.register("dazed",DazedEffect::new);

    private CEPortableTools() { }
    private static DeferredItem<SprayToolItem> tool(String id,SprayToolItem.Kind kind) {
        return ITEMS.register(id,()->new SprayToolItem(kind,new Item.Properties().stacksTo(1)));
    }
    public static void register(IEventBus bus) {
        ITEMS.register(bus);EFFECTS.register(bus);COMPONENTS.register(bus);
        bus.addListener(CEPortableTools::capabilities);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM,(stack,context)->new PortableToolFluidHandler(stack),
            FIRE_EXTINGUISHER.get());
    }
}
