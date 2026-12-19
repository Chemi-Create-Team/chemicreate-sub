package net.createkombinat.thermal;

import java.util.function.ToIntFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The real temperature of one inventory's contents (docs/internal-temperature.md). The stack carries its kelvin to 0.01 K;
 * this holds the exact kelvin, the share of a boiling content that has already changed phase, and the heat left over
 * from rounding when the contents were emptied.
 */
public final class HeatContent {
    /**
     * The mod's heat unit is the kilojoule (and heat flow the kilowatt): heat capacities count a mB of water as a litre, so
     * 1000 mB takes 4180 of them per kelvin, as a real cubic metre takes 4180 kJ. Physical joules times this are heat units.
     */
    public static final double HEAT_UNITS_PER_JOULE=1e-3;
    private static final double EPSILON=1e-9, STORED_ERROR=.1, MINIMUM=FluidState.MIN_K, MAXIMUM=FluidState.MAX_K;
    /** What a heating or cooling step produced; {@code left} is the energy the content could not take. */
    public record Outcome(FluidStack stack,boolean structural,double left) { }

    private double kelvin=Double.NaN,quality=Double.NaN,residual,lastOutKelvin=Double.NaN,lastOutQuality=Double.NaN;
    private Fluid fluid;

    // ponytail: pure arithmetic on doubles, so the heat balance can be checked without a world.
    public static double mix(double capacityA,double kelvinA,double capacityB,double kelvinB) {
        double total=capacityA+capacityB;
        return total<=0 ? kelvinB : (capacityA*kelvinA+capacityB*kelvinB)/total;
    }
    public static double remainder(double capacityAll,double kelvinAll,double capacityOut,double kelvinOut,double capacityLeft) {
        return capacityLeft<=0 ? Double.NaN : (capacityAll*kelvinAll-capacityOut*kelvinOut)/capacityLeft;
    }
    public static double cap(double residual,double limit) { return Math.clamp(residual,-Math.abs(limit),Math.abs(limit)); }
    public static double clampKelvin(double kelvin) { return Math.clamp(kelvin,MINIMUM,MAXIMUM); }

    private boolean valid(FluidStack stack) {
        return !Double.isNaN(kelvin) && !stack.isEmpty() && (fluid==null || fluid==stack.getFluid()) && Math.abs(FluidState.kelvin(stack)-kelvin)<STORED_ERROR;
    }
    /** The real temperature, or the stack's own temperature when the contents were changed from outside. */
    public double kelvin(FluidStack stack) {
        return stack.isEmpty() ? FluidState.AMBIENT_K : valid(stack) ? kelvin : FluidState.kelvin(stack);
    }
    /** Share of the content that is gas: 0 to 1. Only a content at its boiling point holds a value between. */
    public double quality(FluidStack stack) {
        return valid(stack) && !Double.isNaN(quality) ? quality : TwoPhase.shareOrPhase(stack);
    }
    public double residual() { return residual; }
    /** The real temperature and gas share the contents had when the last amount left them. */
    public double lastOutKelvin() { return lastOutKelvin; }
    public double lastOutQuality() { return lastOutQuality; }
    public void set(FluidStack stack,double newKelvin,double newQuality) {
        if(stack.isEmpty()) { kelvin=Double.NaN;quality=Double.NaN;fluid=null;return; }
        kelvin=clampKelvin(newKelvin);quality=newQuality;fluid=stack.getFluid();
    }
    public void set(FluidStack stack,double newKelvin) { set(stack,newKelvin,Double.NaN); }
    public void forget() { kelvin=Double.NaN;quality=Double.NaN;fluid=null;residual=0; }
    public static double capacity(FluidStack stack) { return FluidThermal.heatCapacity(stack); }

    record BoilingBlend(double kelvin,double quality) { }

    /** A partly changed phase contributes latent heat as well as sensible heat when another parcel joins it. */
    BoilingBlend blendBoiling(FluidStack stored,FluidStack incoming,int amount,double incomingKelvin,double incomingQuality,double pressure) {
        double storedQuality=quality(stored);
        if(!partial(storedQuality) && !partial(incomingQuality))return null;
        double boil=FluidState.boilingKelvin(stored,pressure);
        if(!Double.isFinite(boil))return null;
        var portion=incoming.copyWithAmount(amount);
        double storedCapacity=capacity(stored), incomingCapacity=capacity(portion);
        double storedLatent=latent(stored), incomingLatent=latent(portion);
        double totalLatent=storedLatent+incomingLatent, totalCapacity=storedCapacity+incomingCapacity;
        if(totalLatent<=0 || totalCapacity<=0)return null;
        double incomingTemperature=Double.isNaN(incomingKelvin) ? FluidState.kelvin(incoming) : incomingKelvin;
        double q=Double.isNaN(incomingQuality) ? (FluidState.gas(incoming) ? 1 : 0) : incomingQuality;
        double energy=storedCapacity*(kelvin(stored)-boil)+incomingCapacity*(incomingTemperature-boil)
            +storedLatent*storedQuality+incomingLatent*q;
        if(energy<0)return new BoilingBlend(clampKelvin(boil+energy/totalCapacity),0);
        if(energy>totalLatent)return new BoilingBlend(clampKelvin(boil+(energy-totalLatent)/totalCapacity),1);
        return new BoilingBlend(boil,energy/totalLatent);
    }

    private static boolean partial(double quality) { return quality>EPSILON && quality<1-EPSILON; }

    /** Temperature after {@code amount} mB of {@code incoming} (at {@code incomingKelvin}, or its own when NaN) joins {@code stored}. */
    public double enter(FluidStack stored,FluidStack incoming,int amount,double incomingKelvin,boolean commit) {
        double ti=Double.isNaN(incomingKelvin) ? FluidState.kelvin(incoming) : incomingKelvin;
        double ci=capacity(incoming.copyWithAmount(amount));
        boolean empty=stored.isEmpty();
        double cs=empty ? 0 : capacity(stored), ts=empty ? 0 : kelvin(stored);
        double energy=cs*ts+ci*ti+(empty ? residual : 0), total=cs+ci;
        double t=total<=0 ? ti : energy/total;
        t=clampKelvin(t);
        if(commit && empty)residual=total<=0 ? residual : energy-total*t;
        return t;
    }

    /** Called after {@code out} left {@code before}; moves the remaining contents to the temperature that keeps the heat balance. Returns whether their temperature changed. */
    public boolean leave(FluidStack before,FluidStack out,FluidStack left) {
        double all=capacity(before), tAll=kelvin(before), cOut=capacity(out), tOut=FluidState.kelvin(out);
        double q=quality(before);
        // Part way through boiling or condensing, what leaves is the same mix of liquid and gas at the boiling point, so the rest
        // keeps its temperature and its share, and the share of the latent heat that leaves is the share of the amount.
        if(partial(q))tOut=tAll;
        lastOutKelvin=tAll;lastOutQuality=q;
        if(left.isEmpty()) {
            residual=cap(residual+all*tAll-cOut*tOut,all*.005);
            kelvin=Double.NaN;quality=Double.NaN;fluid=null;
            return false;
        }
        double t=clampKelvin(remainder(all,tAll,cOut,tOut,capacity(left)));
        if(Double.isNaN(t))t=tAll;
        // A liquid never ends above its boiling point or a gas below it.
        if(FluidState.phaseSensitive(left)) {
            double boil=FluidState.boilingKelvin(left,FluidState.pascal(left));
            if(Double.isFinite(boil))t=FluidState.gas(left) ? Math.max(t,boil) : Math.min(t,boil);
        }
        double stored=FluidState.kelvin(left);
        FluidState.setKelvin(left,inPhase(left,t,FluidState.gas(left)));
        boolean changed=Math.abs(FluidState.kelvin(left)-stored)>1e-6;
        set(left,t,q);
        return changed;
    }

    public static double latent(FluidStack stack) {
        double mass=FluidMaterials.mass(stack), molar=FluidMaterials.molarMass(stack);
        return molar<=0 ? 0 : mass/molar*FluidState.latentMolar(stack);
    }

    /** The temperature the stack stores for a real {@code t}: on the wanted side of its boiling point, which 0.01 K rounding could otherwise cross. */
    static double inPhase(FluidStack stack,double t,boolean gas) {
        if(!FluidState.phaseSensitive(stack))return t;
        double boil=FluidState.boilingKelvin(stack,FluidState.pascal(stack));
        return !Double.isFinite(boil) ? t : gas ? Math.max(t,boil+.01) : Math.min(t,boil-.01);
    }

    private static FluidStack retemper(FluidStack stack,double t,boolean gas) {
        var result=stack.copy();FluidState.setKelvin(result,inPhase(stack,t,gas));return result;
    }

    private static FluidStack convert(FluidStack stack,double t,boolean toGas,ToIntFunction<FluidStack> room) {
        double pascal=FluidState.pascal(stack);
        var change=PhaseChange.transfer(stack,inPhase(stack,t,toGas),pascal);
        int batches=change.batches(stack.getAmount());
        if(batches*change.consumed()!=stack.getAmount() || (long)batches*change.produced()>room.applyAsInt(change.prototype()))return null;
        var result=stack.copy();
        result.setAmount(batches*change.produced());
        result.applyComponents(change.prototype().getComponentsPatch());
        // A state back at the substance's own is stored by removing the data, which a patch does not carry.
        FluidState.setKelvin(result,FluidState.kelvin(change.prototype()));
        FluidState.setPascal(result,FluidState.pascal(change.prototype()));
        return result;
    }

    /**
     * Adds (positive) or removes (negative) heat. A liquid stops at its boiling point and takes the latent heat before it turns to
     * gas, a gas does the same when cooled. Heat beyond {@code ceiling} or below {@code floor} is not taken.
     */
    public Outcome add(FluidStack input,double joules,double floor,double ceiling,ToIntFunction<FluidStack> room) {
        FluidStack stack=input.copy();
        boolean structural=false;
        double t=kelvin(input), q=quality(input);
        boolean gas=FluidState.gas(input);
        for(int guard=0;guard<16 && Math.abs(joules)>1e-6 && !stack.isEmpty();guard++) {
            double c=capacity(stack);
            if(c<=0)break;
            boolean heating=joules>0;
            double boil=FluidState.phaseSensitive(stack) ? FluidState.boilingKelvin(stack,FluidState.pascal(stack)) : Double.POSITIVE_INFINITY;
            boolean returningToOwnPhase=heating ? gas && q<1-EPSILON : !gas && q>EPSILON;
            boolean boiling=boil>floor && boil<ceiling && (heating!=gas || returningToOwnPhase);
            double stop=boiling ? boil : heating ? ceiling : floor;
            if(heating ? t<stop-EPSILON : t>stop+EPSILON) {
                double step=Math.min(Math.abs(joules)/c,Math.abs(stop-t));
                t+=heating ? step : -step;
                joules-=Math.signum(joules)*step*c;
                stack=retemper(stack,t,gas);
                continue;
            }
            if(!boiling)break;
            double latent=latent(stack);
            if(latent<=0)break;
            double goal=heating ? 1 : 0, use=Math.min(Math.abs(joules),Math.abs(goal-q)*latent);
            q+=heating ? use/latent : -use/latent;
            joules-=Math.signum(joules)*use;
            if(Math.abs(goal-q)>EPSILON)break;
            q=goal;
            if(returningToOwnPhase)continue;
            // Without a room function nothing limits the converted amount; an amount that does not convert whole stays at its boiling point.
            var converted=convert(stack,t,heating,room==null ? ignored->Integer.MAX_VALUE : room);
            if(converted==null)break;
            stack=converted;structural=true;gas=heating;
        }
        set(stack,t,q);
        return new Outcome(stack,structural,joules);
    }

    /** What a stream of {@code sample} (at {@code kelvin}) is like after taking {@code joules}, without touching any inventory. */
    public record Shift(double kelvin,boolean gas,double quality,double joules) { }
    public static Shift shift(FluidStack sample,double kelvin,double joules) { return shift(sample,kelvin,joules,MINIMUM); }
    /** As above, but the stream is not cooled below {@code floor}. */
    public static Shift shift(FluidStack sample,double kelvin,double joules,double floor) {
        return shift(sample,kelvin,TwoPhase.shareOrPhase(sample),joules,floor);
    }

    /** A calculation models a continuous stream, so use whole conversion batches and scale the heat to that amount. */
    private static FluidStack simulationSample(FluidStack sample) {
        if(!FluidState.phaseSensitive(sample) || !FluidState.gas(sample))return sample;
        int ratio=PhaseChange.ratio(sample);
        if(sample.getAmount()%ratio==0)return sample;
        return sample.copyWithAmount(Math.max(1,sample.getAmount()/ratio)*ratio);
    }

    public static Shift shift(FluidStack sample,double kelvin,double quality,double joules,double floor) {
        var parcel=simulationSample(sample);
        var scratch=new HeatContent();
        scratch.set(parcel,kelvin,quality);
        var outcome=scratch.add(parcel,parcel==sample ? joules : joules*parcel.getAmount()/sample.getAmount(),floor,MAXIMUM,null);
        double used=parcel==sample ? joules-outcome.left() : joules-outcome.left()*sample.getAmount()/parcel.getAmount();
        return new Shift(scratch.kelvin(outcome.stack()),scratch.quality(outcome.stack())>=.5,scratch.quality(outcome.stack()),used);
    }

    /** The heat (always positive) {@code sample} at {@code from} gives or takes on the way to {@code to}, latent heat included. */
    public static double heatBetween(FluidStack sample,double from,double to) {
        return heatBetween(sample,from,to,TwoPhase.shareOrPhase(sample));
    }

    static double heatBetween(FluidStack sample,double from,double to,double quality) {
        if(Math.abs(to-from)<EPSILON)return 0;
        boolean heating=to>from;
        double big=1e9;
        var parcel=simulationSample(sample);
        var scratch=new HeatContent();
        scratch.set(parcel,from,quality);
        var outcome=scratch.add(parcel,heating ? big : -big,heating ? MINIMUM : to,heating ? to : MAXIMUM,null);
        double moved=big-Math.abs(outcome.left());
        return parcel==sample ? moved : moved*sample.getAmount()/parcel.getAmount();
    }

    public void write(CompoundTag tag) {
        if(!Double.isNaN(kelvin)) {
            tag.putDouble("Kelvin",kelvin);
            if(!Double.isNaN(quality))tag.putDouble("Quality",quality);
        }
        if(residual!=0)tag.putDouble("ResidualHeat",residual);
    }

    /** The saved temperature applies to whatever is in the inventory while its stack still carries it; an old "Level" is ignored. */
    public void read(CompoundTag tag) {
        forget();
        if(tag.contains("ResidualHeat") && Double.isFinite(tag.getDouble("ResidualHeat")))residual=tag.getDouble("ResidualHeat");
        if(tag.contains("Kelvin") && Double.isFinite(tag.getDouble("Kelvin"))) {
            kelvin=clampKelvin(tag.getDouble("Kelvin"));
            quality=tag.contains("Quality") && Double.isFinite(tag.getDouble("Quality")) ? Math.clamp(tag.getDouble("Quality"),0,1) : Double.NaN;
        }
    }
}
