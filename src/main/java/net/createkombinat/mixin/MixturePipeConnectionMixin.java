package net.createkombinat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.simibubi.create.content.fluids.PipeConnection;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PipeConnection.class, remap = false)
public class MixturePipeConnectionMixin {
    @WrapOperation(method = "manageFlows", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/fluids/FluidStack;isSameFluidSameComponents(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/FluidStack;)Z"))
    private boolean createKombinat$carrierFlow(FluidStack a, FluidStack b, Operation<Boolean> original) {
        boolean same = original.call(a, b)
            // A tank's gas leaves at its own pressure, which falls as it is drawn, and a boiling stream's vapour share changes as it is drawn: parcels that differ only in kelvin, pascal or vapour share are one stream.
            || net.createkombinat.thermal.FluidThermal.sameStream(a, b);
        // A gas mixture whose shares moved (the gases meeting upstream changed pace) stays the same flow but carries the new shares on; synced as a change.
        if (same && createKombinat$server && flow.isPresent() && flow.get().fluid == b && net.createkombinat.transport.GasJunction.sharesDiffer(a, b, .01)) { flow.get().fluid = a.copy();createKombinat$reshared = true; }
        return same;
    }
    @org.spongepowered.asm.mixin.Unique private boolean createKombinat$reshared, createKombinat$server;

    @org.spongepowered.asm.mixin.Shadow java.util.Optional<PipeConnection.Flow> flow;
    @org.spongepowered.asm.mixin.Unique private FluidStack createKombinat$flowing = FluidStack.EMPTY;

    @org.spongepowered.asm.mixin.injection.Inject(method = "manageFlows", at = @At("HEAD"))
    private void createKombinat$noteFlow(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos, FluidStack internalFluid, java.util.function.Predicate<FluidStack> extractionPredicate,
                                      org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> result) {
        createKombinat$flowing = flow.isPresent() ? flow.get().fluid : FluidStack.EMPTY;
        createKombinat$reshared = false;
        createKombinat$server = !world.isClientSide;
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "manageFlows", at = @At("RETURN"), cancellable = true)
    private void createKombinat$sendShares(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos, FluidStack internalFluid, java.util.function.Predicate<FluidStack> extractionPredicate,
                                        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> result) {
        if (createKombinat$reshared && !result.getReturnValueZ()) result.setReturnValue(true);
    }

    // A gas stream torn down because the gases that meet at a junction changed (a second gas joined or left): the pumps upstream have walked the old flows, so their networks walk them again.
    @org.spongepowered.asm.mixin.injection.Inject(method = "manageFlows", at = @At("RETURN"))
    private void createKombinat$walkAgain(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos, FluidStack internalFluid, java.util.function.Predicate<FluidStack> extractionPredicate,
                                       org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || flow.isPresent() || !net.createkombinat.mixture.MixtureHelper.gas(createKombinat$flowing)) return;
        for (var side : net.minecraft.core.Direction.values()) com.simibubi.create.content.fluids.FluidPropagator.resetAffectedFluidNetworks(world, pos, side);
    }

    // A pump keeps pushing this mod's process streams while their source is drawn dry between ticks (a machine hands its product over in parcels):
    // the stream already in the pipe is not torn down and re-primed again. Create's own fluids keep Create's behaviour.
    @WrapOperation(method = "manageFlows", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/FlowSource;provideFluid(Ljava/util/function/Predicate;)Lnet/neoforged/neoforge/fluids/FluidStack;"))
    private FluidStack createKombinat$keepFlow(com.simibubi.create.content.fluids.FlowSource source, java.util.function.Predicate<FluidStack> p, Operation<FluidStack> original) {
        var provided = original.call(source, p);
        if (provided.isEmpty() && flow.isPresent() && flow.get().inbound && source.isEndpoint()
            && net.createkombinat.CreateKombinat.MOD_ID.equals(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(flow.get().fluid.getFluid()).getNamespace()))
            return flow.get().fluid.copy();
        return provided;
    }
}
