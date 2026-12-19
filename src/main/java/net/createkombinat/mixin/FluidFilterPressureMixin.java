package net.createkombinat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.logistics.filter.FilterItemStack;
import net.createkombinat.registry.CEThermal;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A tank's gas leaves at the pressure it holds, so a bucket filter matches the fluid at any pressure, as it did when every stack kept its pressure. */
@Mixin(value=FilterItemStack.class,remap=false)
public abstract class FluidFilterPressureMixin {
    @WrapOperation(method="test(Lnet/minecraft/world/level/Level;Lnet/neoforged/neoforge/fluids/FluidStack;Z)Z",
        at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/fluids/FluidStack;isSameFluidSameComponents(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/FluidStack;)Z"))
    private boolean createKombinat$ignorePressure(FluidStack filter,FluidStack stack,Operation<Boolean> original) {
        var left=filter.copy();var right=stack.copy();
        left.remove(CEThermal.PASCAL.get());right.remove(CEThermal.PASCAL.get());
        return original.call(left,right);
    }
}
