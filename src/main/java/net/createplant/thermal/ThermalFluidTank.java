package net.createplant.thermal;

import java.util.function.Consumer;
import com.simibubi.create.foundation.fluid.SmartFluidTank;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.fluids.FluidStack;

/** Opt-in tank: preserves all other component distinctions and the native callback/save contract. */
public class ThermalFluidTank extends SmartFluidTank {
    private final HeatContent heat=new HeatContent();
    /** The kelvin of the incoming stack during {@link #fillAt}; NaN means the stack's own. */
    private double entryKelvin=Double.NaN, entryQuality=Double.NaN;
    public ThermalFluidTank(int capacity,Consumer<FluidStack> changed) { super(capacity,changed); }
    /** The real temperature, heat balance and boiling share of the contents. */
    public HeatContent heat(){return heat;}
    public double kelvin(){return heat.kelvin(fluid);}
    /** Fills a stream that carries a real temperature instead of its level's; the tank takes it with its heat. */
    public int fillAt(FluidStack resource,double kelvin,FluidAction action) { return fillAt(resource,kelvin,Double.NaN,action); }
    /** As above, for a stream that is partly through boiling or condensing; an empty tank keeps the gas share. */
    public int fillAt(FluidStack resource,double kelvin,double quality,FluidAction action) {
        entryKelvin=kelvin;entryQuality=quality;
        try { return fill(resource,action); } finally { entryKelvin=Double.NaN;entryQuality=Double.NaN; }
    }
    /**
     * Moves up to {@code amount} to another tank with its real temperature and gas share, so a part-way boiling or condensing
     * content keeps its latent heat. Returns what the other tank took.
     */
    public int transferTo(ThermalFluidTank target,int amount) {
        double kelvin=kelvin(), quality=heat.quality(fluid);
        var offered=drain(amount,FluidAction.SIMULATE);
        int fit=offered.isEmpty() ? 0 : target.fillAt(offered,kelvin,quality,FluidAction.SIMULATE);
        if(fit<=0)return 0;
        return target.fillAt(drain(fit,FluidAction.EXECUTE),kelvin,quality,FluidAction.EXECUTE);
    }
    @Override public void setFluid(FluidStack stack) {
        super.setFluid(stack);
        // Emptying the tank from outside (a rebuilt structure, a cleared machine) leaves no heat behind.
        if(stack.isEmpty())heat.forget();
    }
    @Override public CompoundTag writeToNBT(HolderLookup.Provider lookup,CompoundTag tag) {
        super.writeToNBT(lookup,tag);
        heat.write(tag);
        return tag;
    }
    @Override public net.neoforged.neoforge.fluids.capability.templates.FluidTank readFromNBT(HolderLookup.Provider lookup,CompoundTag tag) {
        super.readFromNBT(lookup,tag);
        heat.read(tag);
        return this;
    }
    @Override public FluidStack getFluidInTank(int slot) {
        return slot==0 ? TwoPhase.mark(fluid,heat.quality(fluid)) : FluidStack.EMPTY;
    }
    @Override public FluidStack drain(int maxDrain,FluidAction action) {
        if(fluid.isEmpty())return super.drain(maxDrain,action);
        double quality=heat.quality(fluid);
        if(action.simulate())return TwoPhase.mark(super.drain(maxDrain,action),quality);
        var before=fluid.copy();
        var out=super.drain(maxDrain,action);
        if(!out.isEmpty() && heat.leave(before,out,fluid))onContentsChanged();
        return TwoPhase.mark(out,quality);
    }
    public int volumeCapacity(){return capacity;}
    /** How much gas at 1 bar the tank holds when it holds gas. */
    public int gasCapacity(){return (int)Math.min(Integer.MAX_VALUE,gasCapacity(storedGas(fluid) ? fluid : FluidStack.EMPTY));}
    /** How much of this gas the whole volume takes, before the gas held elsewhere in it: the rated pressure's worth by pV=nRT at the content's temperature, never colder than ambient, so a hotter gas takes fewer mB. */
    protected long gasCapacity(FluidStack stack){
        double kelvin=fluid.isEmpty() ? FluidState.kelvin(stack) : kelvin();
        return Math.max(0,(long)Math.floor(capacity*gasPerVolume(ratingPascal(stack),kelvin)));
    }
    /** The pressure the tank holds its gas at; a machine says its working pressure. */
    protected double ratingPascal(){return VesselNode.VESSEL_RATING_PA;}
    /** The pressure the tank holds this fluid at; a liquid tank holds a gas lower. */
    protected double ratingPascal(FluidStack stack){return ratingPascal();}
    /** mB of gas (1 mB = 1 L at 1 atm, 20 °C) one mB of volume holds at {@code pascal} and {@code kelvin}, never colder than ambient. */
    public static double gasPerVolume(double pascal,double kelvin){
        return TankPressure.molesAt(pascal,Math.max(kelvin,FluidState.AMBIENT_K),net.createplant.api.fluid.ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET)/net.createplant.chemistry.Moles.PER_GAS_MILLIBUCKET;
    }
    protected boolean storedGas(FluidStack stack){return !stack.isEmpty() && (net.createplant.mixture.MixtureHelper.isMixture(stack) ? net.createplant.mixture.MixtureHelper.gas(stack) : net.createplant.transport.FluidHazards.of(stack).gas());}
    @Override public int getCapacity(){return storedGas(fluid) ? (int)Math.min(Integer.MAX_VALUE,gasCapacity(fluid)) : capacity;}
    @Override public int getSpace(){return Math.max(0,getCapacity()-getFluidAmount());}
    @Override public ThermalFluidTank setCapacity(int next){var kept=fluid.copy();super.setCapacity(next);if(storedGas(kept))fluid=kept;return this;}
    /** A two-phase stream enters as its single phase and keeps its gas share as the content's boiling share, at its boiling point. */
    @Override public int fill(FluidStack resource,FluidAction action) {
        if(!TwoPhase.is(resource))return fillSingle(resource,action);
        double savedKelvin=entryKelvin, savedQuality=entryQuality;
        var plain=TwoPhase.plain(resource);
        if(Double.isNaN(entryQuality))entryQuality=TwoPhase.share(resource);
        if(Double.isNaN(entryKelvin)) {
            double boil=FluidState.boilingKelvin(plain,FluidState.pascal(plain));
            if(Double.isFinite(boil))entryKelvin=boil;
        }
        try { return fillSingle(plain,action); } finally { entryKelvin=savedKelvin;entryQuality=savedQuality; }
    }
    private int fillSingle(FluidStack resource,FluidAction action) {
        if (mixesGases() && storedGas(resource) && (fluid.isEmpty() || storedGas(fluid)) && (net.createplant.mixture.MixtureHelper.isMixture(resource)
            || net.createplant.mixture.MixtureHelper.isMixture(fluid) || !fluid.isEmpty() && !FluidThermal.mixable(fluid,resource)))
            return fillGasMixture(resource,action);
        if (net.createplant.mixture.MixtureHelper.isMixture(resource) || net.createplant.mixture.MixtureHelper.isMixture(fluid))
            return net.createplant.mixture.MixtureTransfer.fill(this, resource, action, false);
        if(resource.isEmpty() || !FluidThermal.valid(resource) || !isFluidValid(resource)
            || !fluid.isEmpty() && !FluidThermal.mixable(fluid,resource))return 0;
        int accepted;
        FluidStack result;
        if(fluid.isEmpty()) {
            accepted=Math.min(resource.getAmount(),capacityFor(resource));
            if(accepted<=0)return 0;
            result=resource.copyWithAmount(accepted);
        } else {
            accepted=mixAmount(resource);
            if(accepted<=0)return 0;
            result=mixed(resource,accepted);
        }
        if(action.execute()) {
            boolean wasEmpty=fluid.isEmpty(), stayGas=!wasEmpty && FluidState.gas(fluid) && FluidState.gas(resource);
            var blend=wasEmpty ? null : heat.blendBoiling(fluid,resource,accepted,entryKelvin,entryQuality,FluidState.pascal(result));
            double kelvin=blend==null ? heat.enter(fluid,resource,accepted,entryKelvin,true) : blend.kelvin();
            fluid=result;
            FluidState.setKelvin(fluid,HeatContent.inPhase(fluid,kelvin,blend==null && stayGas || FluidState.gas(fluid)));
            heat.set(fluid,kelvin,blend!=null ? blend.quality() : wasEmpty ? entryQuality : Double.NaN);
            net.createplant.safety.RadiationHooks.get().stamp(fluid);
            onContentsChanged();
        }
        return accepted;
    }

    public int capacityFor(FluidStack result) {
        return !storedGas(result) ? capacity : (int)Math.clamp(gasCapacity(result)-sharedGas(result),0,Integer.MAX_VALUE);
    }

    /** The stored fluid at the temperature and pressure it has once {@code amount} of the resource has joined it. */
    private FluidStack mixedState(FluidStack resource,int amount) {
        double pascal=FluidState.average(FluidState.pascal(fluid),getFluidAmount(),FluidState.pascal(resource),amount);
        var blend=heat.blendBoiling(fluid,resource,amount,entryKelvin,entryQuality,pascal);
        var state=fluid.copy();
        FluidState.setPascal(state,pascal);
        // A gas joining a gas stays gas, as it does once it is stored, so a stream at its boiling point never reads as condensing here.
        if(blend==null)FluidState.setKelvin(state,FluidState.gas(fluid) && FluidState.gas(resource) ? HeatContent.inPhase(state,heat.enter(fluid,resource,amount,entryKelvin,false),true) : heat.enter(fluid,resource,amount,entryKelvin,false));
        else FluidState.setKelvin(state,HeatContent.inPhase(state,blend.kelvin(),blend.quality()>=1 || blend.quality()>0 && FluidState.gas(fluid)));
        return state;
    }

    /** How much of at most {@code maximum} fits when the merged contents have the state of {@code amount}. */
    private int fitting(FluidStack resource,int amount,long stored,int addedUnit,int ratio) {
        var result=mixedState(resource,amount);
        int resultUnit=storedGas(result) ? 1 : ratio;
        int fit=(int)Math.clamp(((long)capacityFor(result)*resultUnit-stored)/addedUnit,0,amount);
        long remainder=(stored+(long)fit*addedUnit)%resultUnit;
        return remainder==0 ? fit : addedUnit==1 ? fit-(int)remainder : 0;
    }

    // The merged state depends on the amount taken, and so does the capacity once the phase changes; settle on an amount that fits its own state.
    private int mixAmount(FluidStack resource) {
        int amount=Math.min(resource.getAmount(),Integer.MAX_VALUE-getFluidAmount());
        int ratio=PhaseChange.ratio(fluid);
        int addedUnit=storedGas(resource) ? 1 : ratio;
        long stored=(long)getFluidAmount()*(storedGas(fluid) ? 1 : ratio);
        for(int guard=0;guard<8 && amount>0;guard++) {
            int fit=fitting(resource,amount,stored,addedUnit,ratio);
            if(fit>=amount)return amount;
            amount=fit;
        }
        return 0;
    }

    private FluidStack mixed(FluidStack resource,int amount) {
        var combined=FluidThermal.mix(fluid,resource,amount);
        var state=mixedState(resource,amount);
        FluidState.setKelvin(combined,FluidState.kelvin(state));FluidState.setPascal(combined,FluidState.pascal(state));
        boolean before=storedGas(fluid), incoming=storedGas(resource), after=storedGas(combined);
        if(before==incoming && incoming==after)return combined;
        int ratio=PhaseChange.ratio(fluid);
        long units=(long)getFluidAmount()*(before ? 1 : ratio)+(long)amount*(incoming ? 1 : ratio);
        combined.setAmount((int)(units/(after ? 1 : ratio)));
        return combined;
    }
    /** Gas held elsewhere in the same volume, such as a working vessel's process buffers. */
    protected long sharedGas(FluidStack stack) { return 0; }
    /** Storage tanks mix gases; a machine's own buffers keep one gas each. */
    protected boolean mixesGases() { return false; }
    /** Different gases share the tank as one mixture that keeps each component's volume. */
    private int fillGasMixture(FluidStack resource,FluidAction action) {
        if (!isFluidValid(resource) || !net.createplant.mixture.MixtureHelper.isMixableGas(resource)) return 0;
        var sample=fluid.isEmpty() ? resource : fluid;
        long room=gasCapacity(sample)-getFluidAmount()-sharedGas(sample);
        int accepted=(int)Math.max(0,Math.min(resource.getAmount(),Math.min(Integer.MAX_VALUE,room)));
        if (accepted==0) return 0;
        FluidStack merged;
        try { merged=net.createplant.mixture.MixtureHelper.merge(fluid,net.createplant.mixture.MixtureHelper.portion(resource,accepted),true); }
        catch (IllegalArgumentException error) { return 0; }
        if (action.execute()) {
            double kelvin=heat.enter(fluid,resource,accepted,entryKelvin,true);
            fluid=merged;
            if(!net.createplant.mixture.MixtureHelper.isMixture(fluid))FluidState.setKelvin(fluid,kelvin);
            heat.set(fluid,kelvin);
            onContentsChanged();
        }
        return accepted;
    }
    @Override public FluidStack drain(FluidStack request,FluidAction action) {
        if (request.isEmpty() || !net.createplant.mixture.MixtureTransfer.matches(getFluidInTank(0),request)) return FluidStack.EMPTY;
        return drain(request.getAmount(),action);
    }



}
