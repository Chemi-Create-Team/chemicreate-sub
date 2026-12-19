package net.createkombinat.mixin;

import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEWorldFluids;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FluidBucketWrapper.class, remap = false)
public class FluidBucketWrapperMixin {
    @Shadow protected ItemStack container;

    @Inject(method = "canFillFluidType", at = @At("HEAD"), cancellable = true)
    private void createKombinat$corrosion(FluidStack fluid, CallbackInfoReturnable<Boolean> callback) {
        if (container.is(Items.BUCKET) && CEWorldFluids.isLiquid(fluid.getFluid()) && FluidHazards.of(fluid).corrosive())
            callback.setReturnValue(false);
    }

    @Inject(method="setFluid",at=@At("HEAD"),cancellable=true)
    private void createKombinat$stainlessShell(FluidStack fluid,CallbackInfo ci) {
        if (container.is(Items.BUCKET) && !fluid.isEmpty() && CEChlorAlkali.BRINE.get().isSame(fluid.getFluid())) {
            container = CEWorldFluids.bucket(fluid);
            container.set(CEWorldFluids.IRON_BUCKET_SHELL.get(), net.minecraft.util.Unit.INSTANCE);
            ci.cancel();
        } else if(fluid.isEmpty() && net.createkombinat.item.StainlessBuckets.marked(container)) {
            container=net.createkombinat.item.StainlessBuckets.empty();
            ci.cancel();
        }
    }

    @Inject(method="getFluid",at=@At("RETURN"),cancellable=true)
    private void createKombinat$restoreState(CallbackInfoReturnable<FluidStack> ci) {
        if(container.getItem() instanceof net.minecraft.world.item.BucketItem bucket)
            ci.setReturnValue(net.createkombinat.item.StatefulBuckets.contents(container,bucket.content));
    }
}
