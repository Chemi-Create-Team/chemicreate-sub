package net.createkombinat.chemistry;

import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Distillation column of up to 30 layers ({@link #MAX_HEIGHT}). A fraction with two products needs 8 layers, one with three or more 15,
 * and 30 is only the maximum. The cut positions are designed for a 25-layer column ({@link #REFERENCE_HEIGHT}) and stretch in taller ones: there crude oil
 * enters at layer 4 and leaves as heavy oil (layer 1), diesel (9), kerosene (15), gasoline (21) and naphtha (25). An air column needs 15 layers:
 * air enters at layer 3 and splits into liquid oxygen (bottom), crude argon (layer 11 of 15, stretched with taller columns) and nitrogen (top). Amounts are mB per batch and,
 * so that mass is kept, every slot counts gas mB: liquid oxygen leaving is converted at its density ratio.
 */
public final class DistillationProfile {
    // A column is one block wide (drawn as a 40 px octagon); each block does the work of the former 2x2 layer: four batches, 4000 mB buffers.
    public static final int MAX_WIDTH=1, REQUIRED_WIDTH=1, BATCHES=4, MAX_HEIGHT=30, REFERENCE_HEIGHT=25, AIR_HEIGHT=15, PAIR_HEIGHT=8, MULTI_HEIGHT=15, BUFFER_PER_BLOCK=4000, CYCLE_TICKS=100, AIR_BATCH=1000;
    public static final int AIR=0, OXYGEN=1, ARGON=2, NITROGEN=3, SLOTS=6;
    public static final int[] PRODUCT={OXYGEN,ARGON,NITROGEN}, PRODUCT_AMOUNT={210,10,780};
    private static final int[] OUTLET_SLOTS={OXYGEN,ARGON,NITROGEN}, OUTLET_LAYERS={0,10,14};
    private static final int[] INLET_SLOTS={AIR}, INLET_LAYERS={2};
    private DistillationProfile() { }
    public record Fraction(String id,int ticks,FluidStack input,java.util.List<FluidStack> outputs) { }
    private static final java.util.List<Fraction> REGISTERED=new java.util.ArrayList<>();
    private static boolean resolved;
    private static final class Fractions {
        static final java.util.Map<String,Fraction> ALL=resolve();
    }
    private static synchronized java.util.Map<String,Fraction> resolve() {
        resolved=true;
        return java.util.stream.Stream.concat(ProcessRecipe.all().stream().filter(r->r.module()==ProcessModule.FRACTION_SEPARATOR).map(r->new Fraction(r.id(),r.ticks(),r.inputs().getFirst(),r.outputs())),REGISTERED.stream())
            .collect(java.util.stream.Collectors.toUnmodifiableMap(Fraction::id,r->new Fraction(r.id(),r.ticks(),r.input(),r.outputs().stream().sorted(java.util.Comparator.comparingDouble(f->net.createkombinat.thermal.FluidMaterials.boilingOrder(f))).toList())));
    }
    /** A fractionation of another mod: one feed and up to five cuts. Register during common setup, before any column runs. */
    public static synchronized void register(Fraction fraction) {
        if (resolved) throw new IllegalStateException("Register fractionations before the first column runs");
        if (fraction.outputs().isEmpty() || fraction.outputs().size()>SLOTS-1 || fraction.ticks()<=0 || fraction.input().isEmpty()) throw new IllegalArgumentException("Invalid fractionation "+fraction.id());
        REGISTERED.add(fraction);
    }
    public static synchronized java.util.List<Fraction> registered() { return java.util.List.copyOf(REGISTERED); }
    public static Fraction fraction(String id) { return id.startsWith(MIXTURE) ? MIXTURES.computeIfAbsent(id,DistillationProfile::parseMixture) : Fractions.ALL.get(id); }
    public static Fraction fraction(FluidStack feed) { return Fractions.ALL.values().stream().filter(r->net.createkombinat.thermal.ThermalStreams.accepts(feed,r.input())).findFirst().orElseGet(()->mixture(feed)); }
    /** A gas mixture splits into its components: the id names the composition, one cut for each gas, boiling lowest first, of a batch of {@link #MIXTURE_BATCH} mB. */
    private static final String MIXTURE="mixture:";
    private static final int MIXTURE_BATCH=1000, MIXTURE_STEP=50, MIXTURE_TICKS=80;
    private static final java.util.Map<String,Fraction> MIXTURES=new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * The fractionation of a gas mixture that is not air, or null when it has fewer than two or more than five components or is not a mixture of gases. Each component's share is rounded
     * to {@link #MIXTURE_STEP} mB of the batch (at least one step), so streams that differ by less than that go through the same column fill.
     */
    public static Fraction mixture(FluidStack feed) {
        if(feed.isEmpty() || feed.is(CEFluids.AIR_GAS.get()) || !net.createkombinat.mixture.MixtureHelper.composite(feed) || !net.createkombinat.mixture.MixtureHelper.isMixableGas(feed))return null;
        var contents=net.createkombinat.mixture.MixtureHelper.extractContents(feed);
        int total=contents.totalAmount(),steps=MIXTURE_BATCH/MIXTURE_STEP;
        if(contents.amounts().size()<2 || contents.amounts().size()>SLOTS-1)return null;
        var units=new java.util.TreeMap<net.minecraft.resources.ResourceLocation,Integer>();
        int sum=0;
        for(var entry:contents.amounts().entrySet()){int unit=Math.max(1,(int)Math.round((double)entry.getValue()*steps/total));units.put(entry.getKey(),unit);sum+=unit;}
        var largest=java.util.Collections.max(units.entrySet(),java.util.Map.Entry.comparingByValue());
        if(largest.getValue()+steps-sum<1)return null;
        largest.setValue(largest.getValue()+steps-sum);
        var id=new StringBuilder(MIXTURE);
        units.forEach((key,unit)->id.append(id.length()>MIXTURE.length() ? "," : "").append(key).append('*').append(unit*MIXTURE_STEP));
        return fraction(id.toString());
    }
    private static Fraction parseMixture(String id) {
        try {
            var amounts=new java.util.TreeMap<net.minecraft.resources.ResourceLocation,Integer>();
            for(var entry:id.substring(MIXTURE.length()).split(",")){var at=entry.lastIndexOf('*');amounts.put(net.minecraft.resources.ResourceLocation.parse(entry.substring(0,at)),Integer.parseInt(entry.substring(at+1)));}
            if(amounts.size()<2 || amounts.size()>SLOTS-1)return null;
            var input=net.createkombinat.mixture.MixtureHelper.createStack(new net.createkombinat.mixture.MixtureContents(amounts),false);
            if(input.isEmpty() || input.getAmount()!=MIXTURE_BATCH || !net.createkombinat.mixture.MixtureHelper.isMixableGas(input))return null;
            var outputs=net.createkombinat.mixture.MixtureHelper.components(input).stream().map(part->new FluidStack(part.getFluid(),part.getAmount()))
                .sorted(java.util.Comparator.comparingDouble(net.createkombinat.thermal.FluidMaterials::boilingOrder)).toList();
            return new Fraction(id,MIXTURE_TICKS,input,outputs);
        } catch(RuntimeException error) { return null; }
    }
    private static final int[] FRACTION_LAYERS={24,20,14,8,0};
    public static int requiredHeight(String recipe) {
        var fraction=fraction(recipe);
        return fraction==null ? AIR_HEIGHT : fraction.outputs().size()<=2 ? PAIR_HEIGHT : MULTI_HEIGHT;
    }
    /** Layer 3 in short towers, layer 4 in a reference 25-layer tower. */
    public static int feedLayer(int height) { return Math.max(Math.min(2,height-1),3*(height-1)/(REFERENCE_HEIGHT-1)); }
    /** A 25-layer tower draws five cuts at layers 25, 21, 15, 9 and 1; fewer cuts take evenly spread ones of those, and other heights scale them. */
    public static int fractionLayer(int slot,int height,int cuts) {
        if(slot<1 || slot>cuts || cuts>FRACTION_LAYERS.length || height<Math.max(2,cuts) || height>MAX_HEIGHT)return -1;
        // Each cut sits below the one above it and leaves room for the cuts below.
        int layer=Integer.MAX_VALUE;
        // Fewer cuts spread over the same span, so the lightest is drawn at the top and the heaviest at the bottom.
        for(int s=1;s<=slot;s++) {
            int reference=FRACTION_LAYERS[cuts==1 ? 0 : Math.round((s-1)*(FRACTION_LAYERS.length-1)/(float)(cuts-1))];
            layer=Math.max(cuts-s,Math.min(reference*(height-1)/(REFERENCE_HEIGHT-1),layer-1));
        }
        return layer;
    }
    public static int fractionSlot(int layer,int height,int cuts) {
        for(int slot=1;slot<=cuts;slot++)if(layer==fractionLayer(slot,height,cuts))return slot;
        return 0;
    }
    /** The liquid that crosses a port of the slot in place of its gas: liquid oxygen leaves. */
    public static net.createkombinat.thermal.FluidForm liquid(int slot) {
        return slot==OXYGEN ? net.createkombinat.thermal.FluidForm.LIQUID_OXYGEN : null;
    }
    /** Gas mB that carry the mass of one mB of the slot's liquid. */
    public static int gasPerLiquid(int slot) {
        return net.createkombinat.thermal.PhaseChange.ofLiquid(liquid(slot).stack(1)).ratio();
    }
    /** The 1-based outlet number of a layer, or 0 when it has none. */
    public static int outlet(int layer) { return outlet(layer,AIR_HEIGHT); }
    /** The air outlet number of a layer in a column of {@code height}; a taller column stretches the 15-layer positions, a shorter one has none. */
    public static int outlet(int layer,int height) {
        if (height<AIR_HEIGHT) return 0;
        for (int i=0;i<OUTLET_LAYERS.length;i++) if (OUTLET_LAYERS[i]*(height-1)/(AIR_HEIGHT-1)==layer) return i+1;
        return 0;
    }
    public static int inlet(int layer) { return number(INLET_LAYERS,layer); }
    public static int outletSlot(int number) { return OUTLET_SLOTS[number-1]; }
    public static int inletSlot(int number) { return INLET_SLOTS[number-1]; }
    private static int number(int[] layers,int layer) {
        for (int i=0;i<layers.length;i++) if (layers[i]==layer) return i+1;
        return 0;
    }
    /** {@code amount} mB of what the slot holds in air mode; oxygen is the liquid. */
    public static FluidStack stack(int slot,int amount) {
        return slot==OXYGEN ? net.createkombinat.thermal.FluidForm.LIQUID_OXYGEN.stack(amount) : new FluidStack(fluid(slot),amount);
    }
    public static Fluid fluid(int slot) {
        return switch (slot) {
            case AIR -> CEFluids.AIR_GAS.get();
            case OXYGEN -> CEFluids.OXYGEN_GAS.get();
            case ARGON -> CEFluids.ARGON_GAS.get();
            case NITROGEN -> CEFluids.NITROGEN_GAS.get();
            default -> net.minecraft.world.level.material.Fluids.EMPTY;
        };
    }
}
