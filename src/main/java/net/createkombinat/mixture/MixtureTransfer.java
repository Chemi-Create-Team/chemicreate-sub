package net.createkombinat.mixture;

import net.createkombinat.mixin.FluidTankAccess;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Shared by opt-in mixers and native tanks already carrying a mixture. */
public final class MixtureTransfer {
    private MixtureTransfer() { }
    public static boolean matches(FluidStack stored, FluidStack request) {
        if (MixtureHelper.isMixture(stored) && MixtureHelper.isMixture(request)) return stored.getFluid().isSame(request.getFluid());
        if (FluidStack.isSameFluidSameComponents(stored, request)) return true;
        // A tank's gas leaves at the pressure it holds, which changes as it is drawn: a request made of an earlier parcel still names the same fluid.
        if (stored.isEmpty() || request.isEmpty() || stored.getFluid() != request.getFluid()) return false;
        var first = stored.copy();var second = request.copy();
        first.remove(net.createkombinat.registry.CEThermal.PASCAL.get());second.remove(net.createkombinat.registry.CEThermal.PASCAL.get());
        return FluidStack.isSameFluidSameComponents(first, second);
    }
    /** Liquids mix with liquids and gases with gases; the two never share a stack. */
    public static int fill(FluidTank tank, FluidStack resource, FluidAction action, boolean unwrap) {
        boolean gas = MixtureHelper.isMixableGas(resource);
        if (!gas && !MixtureHelper.isMixableLiquid(resource) || !tank.isFluidValid(resource)) return 0;
        var stored = tank.getFluid();if (!stored.isEmpty() && !(gas ? MixtureHelper.isMixableGas(stored) : MixtureHelper.isMixableLiquid(stored))) return 0;
        int accepted = Math.min(Math.max(0, tank.getCapacity() - stored.getAmount()), resource.getAmount());if (accepted == 0) return 0;
        var portion = MixtureHelper.portion(resource, accepted);FluidStack result;
        try { result = MixtureHelper.merge(stored, portion, unwrap); }
        catch (IllegalArgumentException error) { return 0; }
        if (action.execute()) {
            var access = (FluidTankAccess) tank;access.createKombinat$setFluid(result);access.createKombinat$contentsChanged();
        }
        return accepted;
    }
}
