package net.createkombinat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.simibubi.create.foundation.ICapabilityProvider;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A cache that NeoForge closed for good (its owner was removed when the target's capability changed) refuses every query; Create never learns of it. It reads as invalid so its owners rebuild it. */
@Mixin(value = ICapabilityProvider.BlockCapabilityCacheProvider.class, remap = false)
public class DeadCapabilityCacheMixin {
    @WrapOperation(method = "getCapability", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/capabilities/BlockCapabilityCache;getCapability()Ljava/lang/Object;"))
    private Object createKombinat$deadCache(BlockCapabilityCache<?, ?> cache, Operation<Object> original) {
        try {
            return original.call(cache);
        } catch (IllegalStateException dead) {
            ((CapabilityProviderAccess) this).createKombinat$setInvalid(true);
            return null;
        }
    }
}
