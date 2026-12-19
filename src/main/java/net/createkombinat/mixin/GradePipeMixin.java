package net.createkombinat.mixin;

import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import net.createkombinat.transport.PipeMaterial;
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
    private boolean createKombinat$carrierFlow(FluidStack a, FluidStack b, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        if (net.createkombinat.mixture.MixtureHelper.isMixture(a) && net.createkombinat.mixture.MixtureHelper.isMixture(b) || original.call(a, b)) return true;
        // Two parcels that differ only in kelvin, pascal, vapour share or an impurity share are one stream to Create's pipes, which would otherwise stall on every small difference.
        return net.createkombinat.thermal.FluidThermal.sameStream(a, b) || net.createkombinat.transport.GasJunction.joins(a, b);
    }

    // Different gases flowing into a junction leave as one mixture instead of colliding.
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/PipeConnection;getProvidedFluid()Lnet/neoforged/neoforge/fluids/FluidStack;"))
    private FluidStack createKombinat$joinGases(com.simibubi.create.content.fluids.PipeConnection connection, com.llamalad7.mixinextras.injector.wrapoperation.Operation<FluidStack> original,
                                             @com.llamalad7.mixinextras.sugar.Local(ordinal = 0) FluidStack available) {
        return net.createkombinat.transport.GasJunction.join(available, original.call(connection), ((FluidTransportBehaviour) (Object) this).blockEntity);
    }

    @Inject(method = "canPullFluidFrom", at = @At("HEAD"), cancellable = true)
    private void createKombinat$refuseUnsuitable(FluidStack fluid, BlockState state, Direction side, CallbackInfoReturnable<Boolean> result) {
        if (PipeMaterial.pipe(state) != null && net.createkombinat.mixture.MixtureHelper.isMixture(fluid) && !net.createkombinat.mixture.MixtureHelper.isMixableLiquid(fluid)
            && !net.createkombinat.mixture.MixtureHelper.isMixableGas(fluid))
            result.setReturnValue(false);
    }
}
