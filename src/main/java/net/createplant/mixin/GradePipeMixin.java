package net.createplant.mixin;

import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import net.createplant.transport.PipeMaterial;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps Create's routing and filters for every fluid. A fluid the pipe is not rated for still flows and wears the pipe (see ContainmentWear). */
@Mixin(value = FluidTransportBehaviour.class, remap = false)
abstract class GradePipeMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/fluids/FluidStack;isSameFluidSameComponents(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/FluidStack;)Z"))
    private boolean createPlant$carrierFlow(FluidStack a, FluidStack b, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        if (net.createplant.mixture.MixtureHelper.isMixture(a) && net.createplant.mixture.MixtureHelper.isMixture(b) || original.call(a, b)) return true;
        // Two parcels that differ only in kelvin, pascal, vapour share or an impurity share are one stream to Create's pipes, which would otherwise stall on every small difference.
        return net.createplant.thermal.FluidThermal.sameStream(a, b) || net.createplant.transport.GasJunction.joins(a, b);
    }

    // Different gases flowing into a junction leave as one mixture instead of colliding.
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/PipeConnection;getProvidedFluid()Lnet/neoforged/neoforge/fluids/FluidStack;"))
    private FluidStack createPlant$joinGases(com.simibubi.create.content.fluids.PipeConnection connection, com.llamalad7.mixinextras.injector.wrapoperation.Operation<FluidStack> original,
                                             @com.llamalad7.mixinextras.sugar.Local(ordinal = 0) FluidStack available) {
        return net.createplant.transport.GasJunction.join(available, original.call(connection), ((FluidTransportBehaviour) (Object) this).blockEntity);
    }

    @Inject(method = "canPullFluidFrom", at = @At("HEAD"), cancellable = true)
    private void createPlant$refuseUnsuitable(FluidStack fluid, BlockState state, Direction side, CallbackInfoReturnable<Boolean> result) {
        if (PipeMaterial.pipe(state) != null && net.createplant.mixture.MixtureHelper.isMixture(fluid) && !net.createplant.mixture.MixtureHelper.isMixableLiquid(fluid)
            && !net.createplant.mixture.MixtureHelper.isMixableGas(fluid))
            result.setReturnValue(false);
    }
}
