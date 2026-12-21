package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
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
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(Registries.MOB_EFFECT,CreateKombinat.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,CreateKombinat.MOD_ID);
    public static final Supplier<DataComponentType<SimpleFluidContent>> CONTENTS=COMPONENTS.register("spray_tool_contents",()->DataComponentType.<SimpleFluidContent>builder()
        .persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());
    public static final Holder<MobEffect> DAZED=EFFECTS.register("dazed",DazedEffect::new);

    private CEPortableTools() { }
    public static void register(IEventBus bus) {
        EFFECTS.register(bus);COMPONENTS.register(bus);
    }
}
