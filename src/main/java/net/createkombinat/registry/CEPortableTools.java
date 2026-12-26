package net.createkombinat.registry;

import net.createkombinat.CreateKombinat;
import net.createkombinat.safety.DazedEffect;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEPortableTools {
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(Registries.MOB_EFFECT,CreateKombinat.MOD_ID);
    public static final Holder<MobEffect> DAZED=EFFECTS.register("dazed",DazedEffect::new);

    private CEPortableTools() { }
    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
    }
}
