package net.createplant.mixin;

import java.lang.ref.WeakReference;
import com.simibubi.create.content.fluids.FlowSource;
import com.simibubi.create.foundation.ICapabilityProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The handler cache lives and dies with the pipe block entity that built it. Swapping a pipe's block (wrench, glass, encasing) moves its connections to a new block entity, and a cache of the removed one is closed by the next change of the tank beside it. */
@Mixin(value = FlowSource.FluidHandler.class, remap = false)
public class FlowSourceHandlerMixin {
    @Shadow ICapabilityProvider<IFluidHandler> fluidHandlerCache;
    @Unique private WeakReference<BlockEntity> createPlant$owner;

    @Inject(method = "manageSource", at = @At("HEAD"))
    private void createPlant$rebuildForOwner(Level level, BlockEntity networkBE, CallbackInfo ci) {
        if (fluidHandlerCache != null && (createPlant$owner == null || createPlant$owner.get() != networkBE || createPlant$closed(fluidHandlerCache))) fluidHandlerCache = null;
        createPlant$owner = new WeakReference<>(networkBE);
    }

    @Unique private static boolean createPlant$closed(ICapabilityProvider<IFluidHandler> cache) {
        return cache instanceof ICapabilityProvider.BlockCapabilityCacheProvider<?, ?> provider && ((CapabilityProviderAccess) provider).createPlant$invalid();
    }
}
