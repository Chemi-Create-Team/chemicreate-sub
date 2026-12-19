package net.createkombinat.mixin;

import com.simibubi.create.foundation.ICapabilityProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ICapabilityProvider.BlockCapabilityCacheProvider.class, remap = false)
public interface CapabilityProviderAccess {
    @Accessor("invalid") boolean createKombinat$invalid();
    @Accessor("invalid") void createKombinat$setInvalid(boolean invalid);
}
