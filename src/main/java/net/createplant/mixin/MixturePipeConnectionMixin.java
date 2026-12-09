package net.createplant.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.simibubi.create.content.fluids.PipeConnection;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PipeConnection.class, remap = false)
public class MixturePipeConnectionMixin {
    @WrapOperation(method = "manageFlows", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/fluids/FluidStack;isSameFluidSameComponents(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/FluidStack;)Z"))
    private boolean createPlant$carrierFlow(FluidStack a, FluidStack b, Operation<Boolean> original) {
        return original.call(a, b)
            // A tank's gas leaves at its own pressure, which falls as it is drawn, and a boiling stream's vapour share changes as it is drawn: parcels that differ only in kelvin, pascal or vapour share are one stream.
            || net.createplant.thermal.FluidThermal.sameStream(a, b);
    }

    @org.spongepowered.asm.mixin.Shadow java.util.Optional<PipeConnection.Flow> flow;

    // A pump keeps pushing this mod's process streams while their source is drawn dry between ticks (a machine hands its product over in parcels):
    // the stream already in the pipe is not torn down and re-primed again. Create's own fluids keep Create's behaviour.
    @WrapOperation(method = "manageFlows", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/FlowSource;provideFluid(Ljava/util/function/Predicate;)Lnet/neoforged/neoforge/fluids/FluidStack;"))
    private FluidStack createPlant$keepFlow(com.simibubi.create.content.fluids.FlowSource source, java.util.function.Predicate<FluidStack> p, Operation<FluidStack> original) {
        var provided = original.call(source, p);
        if (provided.isEmpty() && flow.isPresent() && flow.get().inbound && source.isEndpoint()
            && net.createplant.CreatePlant.MOD_ID.equals(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(flow.get().fluid.getFluid()).getNamespace()))
            return flow.get().fluid.copy();
        return provided;
    }
}
