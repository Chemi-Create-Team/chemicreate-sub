package net.createplant.thermal;

import java.util.function.*;
import net.createplant.mixture.MixtureHelper;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.api.fluid.ThermodynamicConstants;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Rated native tank inventory, including Create's gas merge/split bookkeeping. */
public class GradeFluidTank extends ThermalFluidTank {
    private final SmartBlockEntity owner;
    private net.minecraft.world.level.material.Fluid satFluid;
    private double satKelvin,satPascal;
    public GradeFluidTank(int capacity,Consumer<FluidStack> changed,SmartBlockEntity owner){super(capacity,changed);this.owner=owner;}
    /** A tank whose gas follows its pressure rating and whose pressure follows its contents; a constant-pressure store (gas holder) says no and keeps the fixed gas ratio. */
    protected boolean pressureRated(){return true;}
    public final boolean holdsPressure(){return pressureRated();}
    /** An open lidded vessel stands at the atmosphere and holds no pressure. */
    private boolean open(){return owner instanceof net.createplant.block.entity.LiddedVesselBlockEntity vessel && vessel.open();}
    @Override protected int storageRatio(){var grade=TankGrade.of(owner);return grade==null ? 16 : grade.gasRatio();}
    private double ratingPascal(){if(open())return FluidState.ATMOSPHERIC_PA;var grade=TankGrade.of(owner);return grade==null ? VesselNode.VESSEL_RATING_PA : grade.rating.maxPascal();}
    private double volumeM3(){return volumeCapacity()*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET;}
    /** The rated pressure's worth of gas at the content's temperature, never colder than ambient: a hotter gas takes fewer mB. */
    @Override protected long gasCapacity(FluidStack stack) {
        if(!pressureRated())return super.gasCapacity(stack);
        double kelvin=Math.max(fluid.isEmpty() ? FluidState.kelvin(stack) : kelvin(),FluidState.AMBIENT_K);
        return Math.max(0,(long)Math.floor(TankPressure.molesAt(ratingPascal(),kelvin,volumeM3())/TankPressure.molesPerMb(stack)));
    }
    @Override public int gasCapacity(){if(!pressureRated())return super.gasCapacity();return (int)Math.min(Integer.MAX_VALUE,gasCapacity(gasStored() ? fluid : FluidStack.EMPTY));}
    private net.createplant.block.entity.LiddedVesselBlockEntity vessel(){return owner instanceof net.createplant.block.entity.LiddedVesselBlockEntity vessel ? vessel : null;}
    /** The gas beside the stored gas in the vessel's volume, in mB of the stack: a pressure-rated tank counts it in moles, so a mB of steam is not taken for a litre. */
    @Override protected long sharedGas(FluidStack stack){
        var vessel=vessel();
        if(vessel==null)return 0;
        return pressureRated() ? (long)Math.ceil(vessel.gasOutsideStorageMoles()/TankPressure.molesPerMb(stack)) : vessel.gasOutsideStorage();
    }
    @Override protected boolean mixesGases(){return owner instanceof net.createplant.block.entity.LiddedVesselBlockEntity || TankGrade.of(owner)!=null;}
    @Override public boolean isFluidValid(FluidStack stack){var grade=TankGrade.of(owner);return super.isFluidValid(stack) && (grade==null || grade.storable(stack));}
    public boolean gasStored(){return storedGas(fluid);}
    public int gasVolume() {
        if(!gasStored())return getFluidAmount();
        if(!pressureRated()){int ratio=storageRatio(fluid);return (int)Math.min(volumeCapacity(),((long)getFluidAmount()+ratio-1)/ratio);}
        long full=gasCapacity(fluid);
        return full<=0 ? volumeCapacity() : (int)Math.min(volumeCapacity(),Math.round((double)volumeCapacity()*getFluidAmount()/full));
    }
    /**
     * What presses on the walls: stored gas by nRT/V, a liquid by its vapour pressure, at least the atmosphere. In a closed vessel the gas
     * outside the stored fluid (boiled steam) sits in the space above the liquid beside the air that was there, so the vessel holds the higher of that and the vapour pressure.
     */
    public double pressure() {
        var vessel=vessel();
        if(open() || fluid.isEmpty() && vessel==null)return FluidState.ATMOSPHERIC_PA;
        double moles=vessel==null ? 0 : vessel.gasOutsideStorageMoles();
        if(gasStored())return TankPressure.gasPascal(TankPressure.moles(fluid)+moles,kelvin(),volumeM3());
        if(vessel==null)return Math.max(FluidState.ATMOSPHERIC_PA,saturation());
        double headspace=Math.max(volumeM3()*.05,volumeM3()-getFluidAmount()*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET);
        double air=FluidState.ATMOSPHERIC_PA+(moles>0 ? TankPressure.gasPascal(moles,kelvin(),headspace) : 0);
        return fluid.isEmpty() ? air : Math.max(air,saturation());
    }
    private double saturation() {
        double kelvin=kelvin();
        if(satFluid!=fluid.getFluid() || satKelvin!=kelvin){satFluid=fluid.getFluid();satKelvin=kelvin;satPascal=TankPressure.saturationPascal(fluid,kelvin);}
        return satPascal;
    }
    /** The pressure the stack carries: a liquid just above its saturation and a gas just below it, and a stored gas keeps whichever phase the stack already reads as. */
    private double carried(double pascal) {
        if(!gasStored())return pascal>FluidState.ATMOSPHERIC_PA && FluidState.phaseSensitive(fluid) ? pascal*1.001 : Math.min(pascal,FluidState.pascal(fluid));
        if(!FluidState.phaseSensitive(fluid))return pascal;
        boolean gas=FluidState.gas(fluid);
        if(FluidState.gas(fluid,kelvin(),pascal)==gas || saturation()<=0)return pascal;
        return gas ? Math.min(pascal,saturation()*0.999) : Math.max(pascal,saturation()*1.001);
    }
    /** Writes the pressure into the stored stack; false when it stays as it was. */
    private boolean refreshPressure() {
        var level=owner==null || !pressureRated() ? null : owner.getLevel();
        double quality=fluid.isEmpty() ? 0 : heat().quality(fluid);
        if(level==null || level.isClientSide() || fluid.isEmpty() || quality>1e-9 && quality<1-1e-9)return false;
        double before=FluidState.pascal(fluid),target=carried(pressure());
        if(Math.abs(target-before)<1)return false;
        var next=fluid.copy();
        FluidState.setPascal(next,target);
        if(FluidState.pascal(next)==before)return false;
        fluid=next;
        return true;
    }
    /** Called each tick by the controller: the stack follows the pressure, and clients hear of a change of 1 % or one across the rating. */
    public void updatePressure() {
        double before=FluidState.pascal(fluid),rating=ratingPascal();
        if(!refreshPressure())return;
        owner.setChanged();
        double after=FluidState.pascal(fluid);
        if(Math.abs(after-before)>=before*.01 || (before>rating)!=(after>rating))owner.sendData();
    }
    @Override protected void onContentsChanged(){refreshPressure();super.onContentsChanged();}
    @Override public void setFluid(FluidStack stack){super.setFluid(stack);refreshPressure();}
    public boolean absorbGas(FluidStack added) {
        if (!storedGas(added) || !isFluidValid(added)) return false;
        FluidStack combined;
        if (fluid.isEmpty()) combined = added.copy();
        else if (MixtureHelper.isMixture(fluid) || MixtureHelper.isMixture(added)) {
            try { combined = MixtureHelper.merge(fluid, added, true); }
            catch (IllegalArgumentException error) { return false; }
        } else if (FluidThermal.compatible(fluid, added)) combined = FluidThermal.mix(fluid, added, added.getAmount());
        else return false;
        setFluid(combined);
        return true;
    }
    @Override public int fill(FluidStack incoming,FluidAction action){
        if (!fluid.isEmpty() && MixtureHelper.isMixableLiquid(incoming) && MixtureHelper.isMixableLiquid(fluid)
            && !FluidThermal.mixable(fluid, incoming) && layersLiquids(incoming))
            return net.createplant.mixture.MixtureTransfer.fill(this, incoming, action, true);
        return super.fill(incoming,action);
    }
    private boolean layersLiquids(FluidStack incoming) {
        if (owner instanceof net.createplant.block.entity.LiddedVesselBlockEntity vessel)
            return !vessel.stirred() || TankGrade.STAINLESS.accepts(incoming);
        return false;
    }
    private boolean layered(Direction side) { return side != null && side.getAxis().isVertical() && MixtureHelper.isMixture(fluid) && !MixtureHelper.gas(fluid); }
    public FluidStack layer(Direction side) {
        if (!layered(side)) return fluid.copy();
        var layers = TankLayers.ordered(java.util.List.of(fluid));
        return side == Direction.UP ? layers.getLast() : layers.getFirst();
    }
    public FluidStack drainLayer(Direction side, FluidStack request, int amount, FluidAction action) {
        if (!layered(side)) return request.isEmpty() ? drain(amount, action) : drain(request, action);
        var layer = layer(side);
        if (amount <= 0 || !request.isEmpty() && !FluidThermal.compatible(layer, request)) return FluidStack.EMPTY;
        var removal = MixtureHelper.removeComponent(fluid, layer, amount);
        if (action.execute() && !removal.sample().isEmpty()) setFluid(removal.remaining());
        return removal.sample();
    }
    public static IFluidHandler port(SmartBlockEntity part,Direction side,IFluidHandler fallback){return port(part,side,fallback,()->true,()->true);}
    public static IFluidHandler port(SmartBlockEntity part,Direction side,IFluidHandler fallback,BooleanSupplier available){return port(part,side,fallback,available,()->true);}
    public static IFluidHandler port(SmartBlockEntity part,Direction side,IFluidHandler fallback,BooleanSupplier available,BooleanSupplier filling){
        return new IFluidHandler(){
            private boolean live(){return !part.isRemoved() && part.getLevel()!=null && available.getAsBoolean();}
            private GradeFluidTank tank(){if(!live() || !(part instanceof IMultiBlockEntityContainer.Fluid vessel))return null;var owner=vessel.getControllerBE();if(owner instanceof FluidTankBlockEntity tank && tank.boiler.isActive())return null;return owner instanceof IMultiBlockEntityContainer.Fluid root && root.getTank(0) instanceof GradeFluidTank tank ? tank : null;}
            public int getTanks(){return 1;}
            public FluidStack getFluidInTank(int index){if(!live() || index!=0)return FluidStack.EMPTY;var tank=tank();return tank==null ? fallback.getFluidInTank(index) : tank.layer(side);}
            public int getTankCapacity(int index){if(!live() || index!=0)return 0;var tank=tank();return tank==null ? fallback.getTankCapacity(index) : tank.getCapacity();}
            public boolean isFluidValid(int index,FluidStack stack){if(!live() || index!=0 || !filling.getAsBoolean())return false;var tank=tank();return tank==null ? fallback.isFluidValid(index,stack) : tank.isFluidValid(stack);}
            public int fill(FluidStack stack,FluidAction action){if(!live() || !filling.getAsBoolean())return 0;var tank=tank();return tank==null ? fallback.fill(stack,action) : tank.fill(stack,action);}
            public FluidStack drain(int count,FluidAction action){if(!live())return FluidStack.EMPTY;var tank=tank();return tank==null ? fallback.drain(count,action) : tank.drainLayer(side,FluidStack.EMPTY,count,action);}
            public FluidStack drain(FluidStack request,FluidAction action){if(!live() || request.isEmpty())return FluidStack.EMPTY;var tank=tank();return tank==null ? fallback.drain(request,action) : tank.drainLayer(side,request,request.getAmount(),action);}
        };
    }
}
