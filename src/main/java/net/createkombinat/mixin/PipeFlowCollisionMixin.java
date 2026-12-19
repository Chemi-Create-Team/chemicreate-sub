package net.createkombinat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FluidTransportBehaviour.class, remap = false)
public class PipeFlowCollisionMixin {
    /** Two flows of one stream that differ only in kelvin, pascal or vapour share meet in a junction as one stream, not as two fluids that react and destroy the pipe. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/fluids/FluidStack;isSameFluidSameComponents(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/FluidStack;)Z"))
    private boolean createKombinat$oneStream(FluidStack a, FluidStack b, Operation<Boolean> original) {
        return original.call(a, b) || net.createkombinat.thermal.FluidThermal.sameStream(a, b);
    }
}
