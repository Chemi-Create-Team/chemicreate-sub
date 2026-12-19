package net.createkombinat.thermal;

import java.util.LinkedHashMap;
import java.util.Map;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.api.capability.ChemiCreateCapabilities;
import net.createkombinat.api.capability.IPressureFluidNode;
import net.createkombinat.api.capability.IProcessSensor;
import net.createkombinat.api.capability.IThermalNode;
import net.createkombinat.api.fluid.FluidMixture;
import net.createkombinat.api.fluid.PhaseState;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.chemistry.ChemicalSpeciesRegistry;
import net.createkombinat.chemistry.Moles;
import net.createkombinat.mixture.MixtureHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.jetbrains.annotations.Nullable;

/** The thermal, pressure and sensor view of one tank or vessel inventory, for the pressure network and other mods. */
public final class VesselNode implements IThermalNode, IPressureFluidNode, IProcessSensor {
    /** W/(m²·K) of the vessel wall to its surroundings. */
    public static final double WALL_CONDUCTANCE=25;
    /** The temperature the enthalpy of {@link #getMixture()} is counted from. */
    public static final double REFERENCE_KELVIN=298.15;
    /** What a stirred tank or stirred tank holds: only a pressure, no temperature range, and no fluid it refuses. */
    public static final double VESSEL_RATING_PA=20e5;
    private static final Rating VESSEL_RATING=new Rating(0,FluidState.MAX_K,VESSEL_RATING_PA);
    private final ThermalFluidTank tank;
    private final @Nullable Rating rating;
    private final @Nullable Level level;
    private final @Nullable BlockPos pos;

    public VesselNode(ThermalFluidTank tank,@Nullable Rating rating,@Nullable Level level,@Nullable BlockPos pos) {
        this.tank=tank;this.rating=rating;this.level=level;this.pos=pos;
    }

    public ThermalFluidTank tank() { return tank; }
    public @Nullable Rating rating() { return rating; }
    public @Nullable Level level() { return level; }
    public @Nullable BlockPos pos() { return pos; }

    @Override public double getTemperatureKelvin() { return tank.kelvin(); }
    @Override public double getHeatCapacity() { return HeatContent.capacity(tank.getFluid()); }
    @Override public double getThermalConductance() { return WALL_CONDUCTANCE; }

    /** Heat goes through the tank's HeatContent, so a boiling or condensing content takes its latent heat; the result stays within 4 K and 3000 K. */
    @Override public double transferHeat(double joules,boolean simulate) {
        var stack=tank.getFluid();
        if(stack.isEmpty() || !Double.isFinite(joules) || joules==0)return 0;
        var heat=tank.heat();
        var work=heat;
        if(simulate) {work=new HeatContent();work.set(stack,heat.kelvin(stack),heat.quality(stack));}
        var outcome=work.add(stack,joules,FluidState.MIN_K,FluidState.MAX_K,tank::capacityFor);
        if(!simulate) {
            var next=outcome.stack();
            stack.setAmount(next.getAmount());
            stack.applyComponents(next.getComponentsPatch());
            FluidState.setKelvin(stack,FluidState.kelvin(next));
            FluidState.setPascal(stack,FluidState.pascal(next));
            heat.set(stack,heat.kelvin(next),heat.quality(next));
            tank.setFluid(stack.copy());
        }
        return joules-outcome.left();
    }

    @Override public double getInternalVolumeM3() { return tank.volumeCapacity()*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET; }
    /** A liquid tank holding gas is rated for the gas pressure (2 bar), not its liquid rating. */
    @Override public double getMaxDesignPressurePa() { return rating==null ? FluidState.MAX_PA : tank instanceof GradeFluidTank grade && grade.gasStored() ? Math.min(rating.maxPascal(),grade.ratingPascal(grade.getFluid())) : rating.maxPascal(); }

    /** A rated tank reports the pressure of its contents; any other vessel reports its liquid's stack pressure, and stored gas follows n·R·T/V. */
    @Override public double getPressurePa() {
        if(tank instanceof GradeFluidTank grade && grade.holdsPressure())return grade.pressure();
        var stack=tank.getFluid();
        if(stack.isEmpty())return FluidState.ATMOSPHERIC_PA;
        if(!tank.storedGas(stack))return FluidState.pascal(stack);
        return TankPressure.gasPascal(TankPressure.moles(stack),getTemperatureKelvin(),getInternalVolumeM3());
    }

    /** Moles by species, with the enthalpy counted as heat capacity · (T − 298.15 K). */
    @Override public FluidMixture getMixture() {
        var stack=tank.getFluid();
        double kelvin=getTemperatureKelvin(),quality=tank.heat().quality(stack);
        boolean gas=tank.storedGas(stack);
        var phase=stack.isEmpty() ? PhaseState.GAS : quality>1e-9 && quality<1-1e-9 ? PhaseState.TWO_PHASE : gas ? PhaseState.GAS : PhaseState.LIQUID;
        return new FluidMixture(ChemicalSpeciesRegistry.moles(stack,gas),kelvin,getPressurePa(),getHeatCapacity()*(kelvin-REFERENCE_KELVIN),phase);
    }

    /**
     * Adds (positive) or removes (negative) moles per species, each at the vessel's own temperature, and then delivers {@code deltaEnthalpyJ}
     * (the heat the moved moles carry beyond that) through {@link #transferHeat}. Amounts round toward zero in mB, so no mass is made;
     * the moles actually applied are returned. With simulate, several added species are each checked against the room on their own.
     */
    @Override public Map<ResourceLocation,Double> applyMassAndEnthalpyFlow(Map<ResourceLocation,Double> deltaMoles,double deltaEnthalpyJ,boolean simulate) {
        var applied=new LinkedHashMap<ResourceLocation,Double>();
        deltaMoles.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(entry->{
            double moles=entry.getValue();
            if(!(Math.abs(moles)>0) || !Double.isFinite(moles))return;
            double done=moles<0 ? remove(entry.getKey(),-moles,simulate) : add(entry.getKey(),moles,simulate);
            if(done!=0)applied.merge(entry.getKey(),moles<0 ? -done : done,Double::sum);
        });
        if(deltaEnthalpyJ!=0)transferHeat(deltaEnthalpyJ,simulate);
        return applied;
    }

    private static int millibuckets(net.createkombinat.api.chemistry.ChemicalSpecies species,boolean gas,double moles) {
        return (int)Math.min(Integer.MAX_VALUE,Moles.millibuckets(species,gas,moles)+1e-6);
    }

    private double add(ResourceLocation id,double moles,boolean simulate) {
        var species=ChemicalSpeciesRegistry.species(id);var fluid=ChemicalSpeciesRegistry.fluidFor(id);
        if(species==null || fluid==null)return 0;
        var stored=tank.getFluid();
        boolean gas=tank.storedGas(new FluidStack(fluid,1));
        if(!stored.isEmpty() && tank.storedGas(stored)!=gas)return 0;
        int amount=millibuckets(species,gas,moles);
        if(amount<=0)return 0;
        var action=simulate ? FluidAction.SIMULATE : FluidAction.EXECUTE;
        var stack=new FluidStack(fluid,amount);
        int taken=stored.isEmpty() ? tank.fill(stack,action) : tank.fillAt(stack,tank.kelvin(),action);
        return Moles.of(species,gas,taken);
    }

    private double remove(ResourceLocation id,double moles,boolean simulate) {
        var species=ChemicalSpeciesRegistry.species(id);var fluid=ChemicalSpeciesRegistry.fluidFor(id);
        var stored=tank.getFluid();
        if(species==null || fluid==null || stored.isEmpty())return 0;
        boolean gas=tank.storedGas(stored);
        int amount=Math.min(millibuckets(species,gas,moles),MixtureHelper.extractContents(stored).amounts().getOrDefault(BuiltInRegistries.FLUID.getKey(fluid),0));
        if(amount<=0)return 0;
        if(!MixtureHelper.composite(stored)) {
            var out=tank.drain(amount,simulate ? FluidAction.SIMULATE : FluidAction.EXECUTE);
            return Moles.of(species,gas,out.getAmount());
        }
        var removal=MixtureHelper.removeComponent(stored,new FluidStack(fluid,1),amount);
        if(!simulate && !removal.sample().isEmpty())tank.setFluid(removal.remaining());
        return Moles.of(species,gas,removal.sample().getAmount());
    }

    @Override public double measure(Quantity quantity,@Nullable ResourceLocation speciesId) {
        return switch(quantity) {
            case TEMPERATURE_K -> getTemperatureKelvin();
            case PRESSURE_PA -> getPressurePa();
            case MOLE_FRACTION -> speciesId==null ? Double.NaN : getMixture().moleFraction(speciesId);
            default -> Double.NaN;
        };
    }

    /** The node of the tank behind a block entity (a Create tank part or a stirred tank), or null when it holds no thermal inventory. */
    public static @Nullable VesselNode of(BlockEntity be) {
        if(be instanceof FluidTankBlockEntity part) {
            var owner=part.getControllerBE();
            return owner!=null && owner.getTankInventory() instanceof ThermalFluidTank tank ? new VesselNode(tank,rating(owner),owner.getLevel(),owner.getBlockPos()) : null;
        }
        if(be instanceof StirredTankBlockEntity part) {
            var owner=part.getControllerBE();
            return owner!=null && owner.getTank(0) instanceof ThermalFluidTank tank ? new VesselNode(tank,VESSEL_RATING,owner.getLevel(),owner.getBlockPos()) : null;
        }
        return null;
    }

    private static @Nullable Rating rating(FluidTankBlockEntity owner) {
        var grade=TankGrade.of(owner);
        return grade==null ? null : grade.rating;
    }

    /** Gives every Create tank and stirred tank block entity (this mod's tanks included) the thermal, pressure and sensor capabilities. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        var done=new java.util.HashSet<BlockEntityType<?>>();
        for(var block:BuiltInRegistries.BLOCK) {
            if(!(block instanceof com.simibubi.create.foundation.block.IBE<?> ibe))continue;
            var owner=ibe.getBlockEntityClass();
            if(!FluidTankBlockEntity.class.isAssignableFrom(owner) && !StirredTankBlockEntity.class.isAssignableFrom(owner))continue;
            BlockEntityType<?> type=ibe.getBlockEntityType();
            if(!done.add(type))continue;
            event.registerBlockEntity(ChemiCreateCapabilities.THERMAL_NODE,type,(be,side)->of(be));
            event.registerBlockEntity(ChemiCreateCapabilities.PRESSURE_FLUID_NODE,type,(be,side)->of(be));
            event.registerBlockEntity(ChemiCreateCapabilities.PROCESS_SENSOR,type,(be,side)->of(be));
        }
    }
}
