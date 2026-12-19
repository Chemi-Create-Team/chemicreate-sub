package net.createkombinat.block.entity;

import java.util.ArrayList;
import java.util.List;
import net.createkombinat.block.LargeAbsorptionTowerBlock;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.mixture.GasMixturePort;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CEReactor;
import net.createkombinat.registry.CEThermal;
import net.createkombinat.registry.CEWaterTreatment;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.Steam;
import net.createkombinat.thermal.SteamCondensate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * A counter-current absorption tower of four to eight storeys, a 3 × 3 octagon across. Gas rises from the bottom and water falls
 * from the top: the bottom storey takes the gas and gives the acid, the top storey takes the water and gives what the water did not hold.
 * Every storey runs one batch.
 */
public class AbsorptionTowerBlockEntity extends StackedReactorBlockEntity {
    public static final int MAX_STOREYS = 8;
    private long lastWash = Long.MIN_VALUE;
    /** Steam (gas mB) taken out of washed gas that is still short of a whole mB of water: it stays as droplets in the packing until it is. */
    private int heldSteam;

    public AbsorptionTowerBlockEntity(BlockPos pos, BlockState state) { super(CEReactor.ABSORPTION_ENTITY.get(), pos, state); }

    @Override public ReactorModule module() { return ReactorModule.TOWER; }
    @Override protected void write(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup, boolean packet) { super.write(tag, lookup, packet); if (heldSteam > 0) tag.putInt("HeldSteam", heldSteam); }
    @Override protected void read(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup, boolean packet) { super.read(tag, lookup, packet); heldSteam = tag.getInt("HeldSteam"); }
    @Override protected int minStoreys() { return ReactorModule.TOWER.minSections; }
    @Override protected int maxSections() { return MAX_STOREYS; }
    @Override public float rotationSpeed() { return formed() ? 32 : 0; }
    @Override public float calculateStressApplied() { return lastStressApplied = 0; }

    @Override public void tickProcess() {
        if (level!=null && !level.isClientSide && ready() && !level.hasNeighborSignal(worldPosition)
            && lastWash>=level.getGameTime()-5) thermalStatus("washing",true);
        else super.tickProcess();
    }

    /** Every storey shows the tower that its bottom storey runs. */
    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) {
        var owner = bottomStorey();
        return owner == null || owner == this ? super.addToGoggleTooltip(text, sneaking) : owner.addToGoggleTooltip(text, sneaking);
    }

    @Override protected void structureTooltip(List<Component> text) {
        text.add(Component.translatable("reactor.create_kombinat.tower_structure", sections(), MAX_STOREYS, CAPACITY, CAPACITY * 64));
    }

    @Override protected List<BlockPos> storeyCells(BlockPos centre) {
        List<BlockPos> cells = new ArrayList<>(9);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) cells.add(centre.offset(x, 0, z));
        return cells;
    }

    /**
     * The tower joins pipes only at its half pipes, all on the FACING side, and at the top of its top storey: the bottom storey gives the wash
     * liquid, the storey above it takes the gas, the top storey gives the spent gas and takes water on top. No other face connects.
     */
    @Override protected IFluidHandler storeyPort(StackedReactorBlockEntity bottom, BlockPos cell, Direction side) {
        // The level's state, not the cached one: restacking changes PART and FACING without replacing this block entity.
        var state = level == null ? getBlockState() : level.getBlockState(worldPosition);
        if (!state.hasProperty(LargeAbsorptionTowerBlock.PART)) return null;
        var part = state.getValue(LargeAbsorptionTowerBlock.PART);
        if (cell.equals(worldPosition)) return side == Direction.UP && part == LargeAbsorptionTowerBlock.Part.TOP ? bottom.processPort(1, 1, true, false) : null;
        var facing = state.getValue(LargeAbsorptionTowerBlock.FACING);
        if (side != facing || !cell.equals(worldPosition.relative(facing))) return null;
        return switch (part) {
            case BOTTOM -> bottom.processPort(2, 1, false, true);
            case INLET -> washingInlet(bottom, GasMixturePort.inlet(bottom.processPort(0, 1, true, false), bottom));
            case TOP -> GasMixturePort.outlet(bottom.processPort(3, 1, false, true), bottom);
            case MIDDLE -> null;
        };
    }

    /** A cold gas the wash takes whole: steam with the gases that do not dissolve into the water, or a gas mixture holding an acid gas for the caustic. */
    private static boolean washedFeed(FluidStack stack) {
        if (!MixtureHelper.gas(stack)) return false;
        var components=MixtureHelper.components(stack);
        if (!components.stream().allMatch(part -> steam(part) || acid(part) || part.is(CEProcessFluids.CARBON_MONOXIDE.get())
            || part.is(CEFluids.HYDROGEN_GAS.get()) || part.is(CEFluids.NITROGEN_GAS.get())) || components.stream().allMatch(AbsorptionTowerBlockEntity::steam)) return false;
        return stack.getOrDefault(CEThermal.CONDENSATE.get(),false)
            || components.stream().anyMatch(part -> steam(part) || part.getOrDefault(CEThermal.CONDENSATE.get(),false))
            || MixtureHelper.composite(stack) && components.stream().anyMatch(AbsorptionTowerBlockEntity::acid);
    }

    /** Steam, or the water a gas carries, which reads as liquid once the gas is cold. */
    private static boolean steam(FluidStack part) { return Steam.is(part) || part.is(Fluids.WATER); }

    /** The acid gases the caustic soda takes out of any mixture: 250 mB of caustic soda solution for each 1000 mB of them, hydrogen sulfide first. */
    private static boolean acid(FluidStack part) { return part.is(CEProcessFluids.HYDROGEN_SULFIDE.get()) || part.is(CEProcessFluids.CARBON_DIOXIDE.get()); }
    private static final int ACID_PER_CAUSTIC = 4;

    /** The washed gas, the water or scrubber liquor, the steam still held short of a whole mB of water and the caustic soda the acid gases took. */
    private record Wash(SteamCondensate.Split split, int held, int caustic) { }

    private SteamCondensate.Split washed(StackedReactorBlockEntity bottom, FluidStack feed, int amount) { return wash(bottom, feed, amount).split(); }

    /** The cold water condenses all the steam: whole mB of water leave, the rest of a mB is held until more steam makes it whole. The caustic soda in the tower then takes the acid gases. */
    private Wash wash(StackedReactorBlockEntity bottom, FluidStack feed, int amount) {
        double kelvin=FluidThermal.kelvin(feed);
        // The water of a cold gas is read at the boiling point, as the vapour it rides as, and the washed gas is given back the feed's own temperature.
        var portion=FluidState.with(MixtureHelper.portion(feed,amount),Math.max(kelvin,SteamCondensate.BOILING_KELVIN+1),FluidState.pascal(feed));
        var steam=MixtureHelper.components(portion).stream().filter(Steam::is).findFirst().orElse(FluidStack.EMPTY);
        if (heldSteam>0 && !steam.isEmpty()) portion=MixtureHelper.merge(portion,steam.copyWithAmount(heldSteam),true);
        var split=SteamCondensate.separate(portion,kelvin,Integer.MAX_VALUE);
        int held=steam.isEmpty() ? heldSteam : 0;
        var gas=split.gas();
        if (!steam.isEmpty()) {
            gas=FluidStack.EMPTY;
            for (var part:MixtureHelper.components(split.gas())) {
                if (Steam.is(part)) { held+=part.getAmount();continue; }
                gas=MixtureHelper.merge(gas,part,true);
            }
        }
        int budget=bottom.processStock(1,CEChlorAlkali.CAUSTIC_SODA.get())*ACID_PER_CAUSTIC,removed=0;
        var parts=new ArrayList<>(MixtureHelper.components(gas));
        parts.sort(java.util.Comparator.comparing((FluidStack part) -> !part.is(CEProcessFluids.HYDROGEN_SULFIDE.get())));
        var clean=FluidStack.EMPTY;
        for (var part:parts) {
            if (acid(part) && budget>0) {
                int taken=Math.min(budget,part.getAmount());
                budget-=taken;removed+=taken;
                part=part.copyWithAmount(part.getAmount()-taken);
                if (part.isEmpty()) continue;
            }
            part.remove(CEThermal.CONDENSATE.get());
            clean=MixtureHelper.merge(clean,part,true);
        }
        if (!clean.isEmpty()) clean=FluidState.with(clean,kelvin,FluidState.pascal(feed));
        int caustic=(removed+ACID_PER_CAUSTIC-1)/ACID_PER_CAUSTIC;
        var water=split.water();
        if (caustic>0) water=SteamCondensate.withTemperature(new FluidStack(CEWaterTreatment.SULFUR_SCRUBBER_LIQUOR.get(),caustic+water.getAmount()),kelvin);
        return new Wash(new SteamCondensate.Split(clean,water),held,caustic);
    }

    private boolean hasWashCapacity(StackedReactorBlockEntity bottom, SteamCondensate.Split output) {
        return bottom.storeProcessOutput(2,output.water(),IFluidHandler.FluidAction.SIMULATE)==output.water().getAmount()
            && bottom.storeProcessOutput(3,output.gas(),IFluidHandler.FluidAction.SIMULATE)==output.gas().getAmount();
    }

    private IFluidHandler washingInlet(StackedReactorBlockEntity bottom, IFluidHandler legacy) {
        int generation=portGeneration();
        return new IFluidHandler() {
            @Override public int getTanks() { return legacy.getTanks(); }
            @Override public int getTankCapacity(int tank) { return legacy.getTankCapacity(tank); }
            @Override public FluidStack getFluidInTank(int tank) { return legacy.getFluidInTank(tank); }
            @Override public boolean isFluidValid(int tank, FluidStack stack) {
                return tank==0 && (SteamCondensate.water(stack) || washedFeed(stack)) ? fill(stack,FluidAction.SIMULATE)>0 : legacy.isFluidValid(tank,stack);
            }
            @Override public int fill(FluidStack feed, FluidAction action) {
                boolean water=SteamCondensate.water(feed);
                if (!water && !washedFeed(feed)) return legacy.fill(feed,action);
                if (level==null || action.execute() && level.isClientSide || generation!=portGeneration() || level.hasNeighborSignal(worldPosition)
                    || !water && FluidThermal.kelvin(feed)>SteamCondensate.BOILING_KELVIN) return 0;
                if (water) {
                    int accepted=bottom.storeProcessOutput(2,feed,action);
                    if (accepted>0 && action.execute()) lastWash=level.getGameTime();
                    return accepted;
                }
                int amount=feed.getAmount();
                var done=wash(bottom,feed,amount);
                while (!hasWashCapacity(bottom,done.split()) && amount>1) {
                    amount/=2;done=wash(bottom,feed,amount);
                }
                if (!hasWashCapacity(bottom,done.split())) return 0;
                if (action.execute()) {
                    heldSteam=done.held();
                    bottom.takeProcessStock(1,done.caustic());
                    bottom.storeProcessOutput(2,done.split().water(),action);bottom.storeProcessOutput(3,done.split().gas(),action);
                    lastWash=level.getGameTime();
                }
                return amount;
            }
            @Override public FluidStack drain(int amount, FluidAction action) { return legacy.drain(amount,action); }
            @Override public FluidStack drain(FluidStack fluid, FluidAction action) { return legacy.drain(fluid,action); }
        };
    }
}
