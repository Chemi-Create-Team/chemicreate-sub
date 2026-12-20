package net.createkombinat.thermal;

import net.createkombinat.block.entity.ProductionMonitor;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.registry.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Two finite streams converted together; their inlet positions determine the direction of heat exchange. */
public final class ThermalEquipment {
    private final ReactorMachineBlockEntity owner;
    /** Share of the best-case heat that opposing flow moves, and the smallest temperature difference worth exchanging. */
    public static final double COUNTERFLOW_EFFICIENCY=.9, MINIMUM_DELTA=.5;
    /** The fluid heat exchanger: mB per step through its bore, m² of tube surface per block (about 120 tubes of 19 mm, 1 m long) and film coefficients in W/m²K. */
    public static final int SHELL_FLOW=1000;
    public static final double TUBE_AREA=7, BOILING_FILM=10000, LIQUID_FILM=3000, GAS_FILM=100, STEP_SECONDS=.25;
    private final ThermalFluidTank[] tanks=new ThermalFluidTank[4];
    private final ThermalFluidTank[] condensate=new ThermalFluidTank[2];
    private final int[] rowInlet={-1,-1};
    private final int[] outletKelvin={0,0};
    private int coolantRow=-1;
    /** Frost (water ice + dry ice, in amount_mB*ppm/1e6) plugging the passages; the flow shrinks to nothing at FROST_LIMIT. */
    public static final double FROST_LIMIT=200;
    private double frost;
    private long lastExchangeTick=-1;
    private int clock,lastCold,lastHot,creditA,creditB;
    public ThermalEquipment(ReactorMachineBlockEntity owner) {
        this.owner=owner;
        for(int i=0;i<4;i++)tanks[i]=new ThermalFluidTank(8000,f->owner.thermalChanged()) {
            @Override protected boolean mixesGases() { return true; }
        };
        for(int i=0;i<2;i++)condensate[i]=new ThermalFluidTank(8000,f->owner.thermalChanged());
    }
    public double frost(){return frost;}
    public void setFrost(double value){frost=Math.max(0,value);}
    public Component frostReading(){return Component.translatable("grade.create_kombinat.exchange.frost",String.format("%.0f",Math.min(100,frost/FROST_LIMIT*100)));}
    /** Frost point of CO2 (K) from Clausius-Clapeyron for sublimation, anchored at 194.7 K / 101325 Pa. */
    public static double co2FrostKelvin(int co2Ppm,double pascal) {
        return 1/(1/194.7-8.314/25200*Math.log(Math.max(1e-9,co2Ppm*1e-6*pascal)/101325));
    }
    public int coldFlow(){return lastCold;}
    public int hotFlow(){return lastHot;}
    /** ponytail: a rated flow and constant film coefficients; the bore, not the length, limits throughput, and no fouling or pressure drop is modelled. */
    /** The tubular reactor (PFR), whose tube-side stream (row 0) reacts on its way through. */
    private boolean reactor(){return owner.exchanger()==net.createkombinat.block.ExchangerStructure.Kind.REACTOR;}
    /** mB of tube volume per block of a tubular reactor: half the block, the rest is shell, tube sheets and heads. */
    public static final int REACTOR_TUBE_VOLUME=500;
    public int flowPerStep(){return SHELL_FLOW;}
    public void stop(){lastCold=lastHot=0;lastExchangeTick=-1;}
    public long lastExchangeTick(){return lastExchangeTick;}
    public Component outletReading(int row) {
        double kelvin=outletKelvin[row]/100d;
        return Component.translatable("grade.create_kombinat.exchange.outlet",
            Component.translatable("grade.create_kombinat.exchange."+(coolantRow<0 ? "circuit" : coolantRow==row ? "coolant" : "process")),
            kelvin==0 ? Component.literal("--") : FluidState.temperatureText(kelvin),
            (row==0 ? lastCold : lastHot)/5d);
    }
    public boolean counterflow(){return rowInlet[0]>=0 && rowInlet[1]>=0 && rowInlet[0]!=rowInlet[1];}
    public Component exchangeMode(){return Component.translatable("counterflow.create_kombinat."+(counterflow() ? "counter" : "parallel"));}
    public static double fuelValue(FluidStack stack) {
        double mapped=FuelValues.of(stack.getFluid());
        if (mapped>0) return mapped;
        return 0;
    }
    public ThermalFluidTank tank(int index) { return tanks[index]; }
    private static boolean supported(FluidStack stack){return !stack.isEmpty();}

    public IFluidHandler port(int index,boolean input,boolean output,boolean live) {
        long generation=owner.portGeneration();
        return new IFluidHandler() {
            private boolean valid() { return live && owner.thermalReady() && generation==owner.portGeneration(); }
            private ThermalFluidTank storage() { return tanks[index]; }
            @Override public int getTanks() { return 1; }
            @Override public int getTankCapacity(int slot) { return slot==0 ? 8000 : 0; }
            @Override public FluidStack getFluidInTank(int slot) { return slot==0 && generation==owner.portGeneration() && !owner.isRemoved() ? storage().getFluidInTank(0).copy() : FluidStack.EMPTY; }
            @Override public boolean isFluidValid(int slot,FluidStack stack) { return valid() && input && slot==0 && !stack.isEmpty() && supported(stack) && storage().isFluidValid(stack); }
            @Override public int fill(FluidStack stack,FluidAction action) { return valid() && input && supported(stack) ? storage().fill(stack,action) : 0; }
            @Override public FluidStack drain(int amount,FluidAction action) { return valid() && output ? storage().drain(amount,action) : FluidStack.EMPTY; }
            @Override public FluidStack drain(FluidStack request,FluidAction action) { return valid() && output ? storage().drain(request,action) : FluidStack.EMPTY; }
        };
    }
    /** Each row chooses its direction from an accepted fill; simulations never reserve it. */
    public IFluidHandler rowPort(int row,int end) {
        int index=row*2;long generation=owner.portGeneration();
        return new IFluidHandler() {
            private boolean valid() { return owner.thermalReady() && generation==owner.portGeneration(); }
            private boolean empty() { return tanks[index].isEmpty() && tanks[index+1].isEmpty() && condensate[row].isEmpty(); }
            private boolean input() { return rowInlet[row]<0 || rowInlet[row]==end || empty(); }
            private boolean output() { return valid() && rowInlet[row]>=0 && rowInlet[row]!=end; }
            private boolean drainingWater() { return output() && !condensate[row].isEmpty(); }
            @Override public int getTanks() { return 2; }
            @Override public int getTankCapacity(int slot) { return slot==0 ? tanks[index].getCapacity() : slot==1 ? condensate[row].getCapacity() : 0; }
            @Override public FluidStack getFluidInTank(int slot) {
                if (!valid()) return FluidStack.EMPTY;
                if (drainingWater()) return slot==0 ? condensate[row].getFluidInTank(0).copy() : slot==1 ? tanks[index+1].getFluidInTank(0).copy() : FluidStack.EMPTY;
                return slot==0 ? tanks[index+(rowInlet[row]==end ? 0 : 1)].getFluidInTank(0).copy() : FluidStack.EMPTY;
            }
            @Override public boolean isFluidValid(int slot,FluidStack fluid) { return slot==0 && valid() && input() && supported(fluid) && net.createkombinat.transport.PipeMaterial.STAINLESS.carries(fluid) && tanks[index].isFluidValid(fluid); }
            @Override public int fill(FluidStack fluid,FluidAction action) {
                if (!isFluidValid(0,fluid)) return 0;
                int accepted=tanks[index].fill(fluid,action);
                if (action.execute() && accepted>0 && rowInlet[row]!=end) { rowInlet[row]=end;owner.thermalChanged(); }
                return accepted;
            }
            @Override public FluidStack drain(int amount,FluidAction action) {
                return !output() ? FluidStack.EMPTY : (drainingWater() ? condensate[row] : tanks[index+1]).drain(amount,action);
            }
            @Override public FluidStack drain(FluidStack fluid,FluidAction action) {
                if (!output()) return FluidStack.EMPTY;
                return fluid.is(Fluids.WATER) && !condensate[row].isEmpty() ? condensate[row].drain(fluid,action) : tanks[index+1].drain(fluid,action);
            }
        };
    }

    /** The outlets of two streams that pass each other; {@code first} is the hotter when {@code firstHot}. */
    public record Exchange(HeatContent.Shift first,HeatContent.Shift second,double firstKelvin,double secondKelvin,boolean firstHot) { }

    /**
     * The outlets of 1000 mB of each stream, counting the latent heat of a stream that boils or condenses on the way: parallel flow
     * ends both at one temperature, counterflow moves 0.9 of the most either stream could give or take between the two inlet
     * temperatures. For streams that keep their phase these are {@code C1C2/(C1+C2)·ΔT} and {@code 0.9·Cmin·ΔT}.
     */
    public static Exchange exchange(FluidStack first,double kelvinA,FluidStack second,double kelvinB,boolean counterflow) {
        return exchange(first,kelvinA,TwoPhase.shareOrPhase(first),1000,second,kelvinB,TwoPhase.shareOrPhase(second),1000,counterflow,Double.NaN);
    }

    /** The same for {@code amountA} mB of the first and {@code amountB} mB of the second stream, which pass independently of each other. */
    private static Exchange exchange(FluidStack first,double kelvinA,double qualityA,int amountA,FluidStack second,double kelvinB,double qualityB,int amountB,boolean counterflow,double areaM2) {
        boolean firstHot=kelvinA>kelvinB;
        var hot=(firstHot ? first : second).copyWithAmount(firstHot ? amountA : amountB);var cold=(firstHot ? second : first).copyWithAmount(firstHot ? amountB : amountA);
        double hotKelvin=Math.max(kelvinA,kelvinB), coldKelvin=Math.min(kelvinA,kelvinB);
        double hotQuality=firstHot ? qualityA : qualityB, coldQuality=firstHot ? qualityB : qualityA;
        double limit=Math.min(HeatContent.heatBetween(hot,hotKelvin,coldKelvin,hotQuality),HeatContent.heatBetween(cold,coldKelvin,hotKelvin,coldQuality));
        double moved;
        if(counterflow)moved=counterflowCap(areaM2)*limit;
        else if(hotQuality>0 && boilingBetween(hot,coldKelvin,hotKelvin)
                || coldQuality<1 && boilingBetween(cold,coldKelvin,hotKelvin)) {
            // Search for the first thermal equilibrium. Two streams at the same boiling point have no driving difference.
            double low=0, high=limit;
            for(int step=0;step<=32;step++) {
                double middle=step==0 ? limit : (low+high)/2;
                if(HeatContent.shift(hot,hotKelvin,hotQuality,-middle,FluidState.MIN_K).kelvin()
                    >HeatContent.shift(cold,coldKelvin,coldQuality,middle,FluidState.MIN_K).kelvin()) {
                    low=middle;
                    if(step==0)break;
                }
                else high=middle;
            }
            moved=low;
        } else {
            double low=coldKelvin, high=hotKelvin;
            for(int step=0;step<32;step++) {
                double middle=(low+high)/2;
                if(HeatContent.heatBetween(hot,hotKelvin,middle,hotQuality)>HeatContent.heatBetween(cold,coldKelvin,middle,coldQuality))low=middle;
                else high=middle;
            }
            moved=HeatContent.heatBetween(cold,coldKelvin,(low+high)/2,coldQuality);
        }
        if(!Double.isNaN(areaM2))moved=Math.min(moved,effectiveness(hot,hotKelvin,hotQuality,cold,coldKelvin,coldQuality,counterflow,areaM2)*limit);
        var shiftA=HeatContent.shift(first.copyWithAmount(amountA),kelvinA,qualityA,firstHot ? -moved : moved,FluidState.MIN_K);
        var shiftB=HeatContent.shift(second.copyWithAmount(amountB),kelvinB,qualityB,firstHot ? moved : -moved,FluidState.MIN_K);
        return new Exchange(shiftA,shiftB,outletKelvin(first,shiftA),outletKelvin(second,shiftB),firstHot);
    }

    /**
     * The best share of the possible heat a counterflow pass moves: 90 % for three blocks of tubes or fewer, and a longer run as the same
     * exchangers in series (nine blocks as three of three: 1 - 0.1^3), so one long exchanger does what a chain of short ones does.
     */
    public static double counterflowCap(double areaM2) {
        return Double.isNaN(areaM2) ? COUNTERFLOW_EFFICIENCY : 1-Math.pow(1-COUNTERFLOW_EFFICIENCY,Math.max(1,areaM2/(3*TUBE_AREA)));
    }

    /** The ε-NTU effectiveness of a tube bundle of {@code areaM2} for the amounts of {@code hot} and {@code cold} that pass in one step. */
    private static double effectiveness(FluidStack hot,double hotKelvin,double hotQuality,FluidStack cold,double coldKelvin,double coldQuality,boolean counterflow,double areaM2) {
        double scale=1/STEP_SECONDS/(hotKelvin-coldKelvin);
        double hotRate=HeatContent.heatBetween(hot,hotKelvin,coldKelvin,hotQuality)*scale, coldRate=HeatContent.heatBetween(cold,coldKelvin,hotKelvin,coldQuality)*scale;
        double min=Math.min(hotRate,coldRate), max=Math.max(hotRate,coldRate);
        if(min<=0)return 0;
        double u=1/(1/film(hot,hotKelvin,hotQuality,coldKelvin,hotKelvin)+1/film(cold,coldKelvin,coldQuality,coldKelvin,hotKelvin));
        // The film coefficients are W/m2K and the rates kJ/s/K (kW/K): divide by 1000 so the units match.
        double units=u*areaM2/1000/min, ratio=min/max;
        if(!counterflow)return (1-Math.exp(-units*(1+ratio)))/(1+ratio);
        if(1-ratio<1e-9)return units/(1+units);
        double decay=Math.exp(-units*(1-ratio));
        return (1-decay)/(1-ratio*decay);
    }

    private static double film(FluidStack stream,double kelvin,double quality,double low,double high) {
        if(quality>0 && quality<1 || boilingBetween(stream,low,high))return BOILING_FILM;
        return FluidState.gas(stream,kelvin,FluidState.pascal(stream)) ? GAS_FILM : LIQUID_FILM;
    }

    private static double outletKelvin(FluidStack stream,HeatContent.Shift shift) {
        boolean gas=shift.quality()<=0 || shift.quality()>=1 ? shift.gas() : FluidState.gas(stream);
        return HeatContent.inPhase(stream,shift.kelvin(),gas);
    }

    private static boolean boilingBetween(FluidStack stack,double low,double high) {
        if(!FluidState.phaseSensitive(stack))return false;
        double boiling=FluidState.boilingKelvin(stack,FluidState.pascal(stack));
        return boiling>=low && boiling<=high;
    }

    /** mB of {@code stream} that may pass in one step: the rated flow, which for a gas counts standard mB of the actual volume the bore passes. */
    private int streamRate(FluidStack stream){return net.createkombinat.transport.GasTransport.scale(flowPerStep(),stream);}
    /** A gas that condenses needs a whole batch, which may be more than one step's flow, so unused flow accumulates up to one batch beyond the rate. */
    private static int allowance(int credit,int rate,FluidStack stream) {
        long batch=FluidState.gas(stream) ? PhaseChange.ratio(stream) : 1;
        return (int)Math.min(Integer.MAX_VALUE,Math.min(batch+rate-1,credit+(long)rate));
    }
    /** What a stream of {@code amount} mB passes after whole batches (and, if it keeps its phase, the rate) are taken. */
    private static int whole(PhaseChange.Transfer change,int amount,int rate) {
        return change.batches(change.consumed()>1 ? amount : Math.min(amount,rate))*change.consumed();
    }

    public void tick() {
        if(++clock%5!=0)return;
        lastCold=lastHot=0;
        // Deriming: with no stream colder than 273 K the frost sublimates or melts away with the warm flow (1 per tick, this runs every 5th).
        boolean freezing=(!tanks[0].isEmpty() && tanks[0].kelvin()<273.15) || (!tanks[2].isEmpty() && tanks[2].kelvin()<273.15);
        if(!freezing && frost>0){frost=Math.max(0,frost-5);owner.thermalChanged();}
        FluidStack first=tanks[0].getFluid(), second=tanks[2].getFluid();
        // Without a shell-side medium the tubular reactor still runs, adiabatically.
        if(reactor() && !first.isEmpty() && second.isEmpty()) {
            creditA=creditB=0;
            adiabatic(first);
            return;
        }
        if(first.isEmpty() || second.isEmpty()) {
            creditA=creditB=0;
            owner.thermalStatus("two_streams",false);
            return;
        }
        double kelvinA=tanks[0].kelvin(), kelvinB=tanks[2].kelvin();
        if(Math.abs(kelvinA-kelvinB)<MINIMUM_DELTA) {
            creditA=creditB=0;
            owner.thermalStatus("temperature_delta",false);
            return;
        }
        double open=Math.max(0,1-frost/FROST_LIMIT);
        if(open<=0) {
            creditA=creditB=0;
            lastExchangeTick=-1;
            owner.thermalStatus("frozen",false);
            return;
        }
        int rateA=(int)(streamRate(first)*open), rateB=(int)(streamRate(second)*open);
        int allowA=allowance(creditA,rateA,first), allowB=allowance(creditB,rateB,second);
        int amountA=Math.min(allowA,first.getAmount()), amountB=Math.min(allowB,second.getAmount());
        double qualityA=tanks[0].heat().quality(first), qualityB=tanks[2].heat().quality(second);
        ProductionMonitor.plan(owner,flowPerStep()*8d,0,0);
        // Whole batches and the room in the outlet buffers shrink the amounts, which changes the outlets: repeat until both settle.
        Exchange exchange;
        PhaseChange.Transfer changeA, changeB;
        boolean limited=false;
        for(int pass=0;;pass++) {
            exchange=exchange(first,kelvinA,qualityA,amountA,second,kelvinB,qualityB,amountB,counterflow(),TUBE_AREA*owner.sections());
            changeA=PhaseChange.transfer(first,exchange.firstKelvin(),FluidState.pascal(first));
            changeB=PhaseChange.transfer(second,exchange.secondKelvin(),FluidState.pascal(second));
            var shiftA=exchange.first();var shiftB=exchange.second();
            int wholeA=whole(changeA,amountA,rateA), wholeB=whole(changeB,amountB,rateB);
            // Cut back to the rate, a stream that kept its phase may now condense and need a whole batch: give it that batch from its credit instead of nothing.
            if(wholeA==0 && amountA<changeA.consumed() && changeA.consumed()<=Math.min(allowA,first.getAmount()) && pass<3){amountA=changeA.consumed();continue;}
            if(wholeB==0 && amountB<changeB.consumed() && changeB.consumed()<=Math.min(allowB,second.getAmount()) && pass<3){amountB=changeB.consumed();continue;}
            int fitA=changeA.fitting(wholeA/changeA.consumed(),stack->tanks[1].fillAt(stack,shiftA.kelvin(),shiftA.quality(),SIMULATE))*changeA.consumed();
            int fitB=changeB.fitting(wholeB/changeB.consumed(),stack->tanks[3].fillAt(stack,shiftB.kelvin(),shiftB.quality(),SIMULATE))*changeB.consumed();
            limited|=fitA<wholeA || fitB<wholeB;
            if(fitA==amountA && fitB==amountB)break;
            if(fitA==0 || fitB==0 || pass==3) {
                creditA=allowA;creditB=allowB;
                owner.thermalStatus(limited ? "output" : "materials",false);
                return;
            }
            amountA=fitA;amountB=fitB;
        }
        boolean firstHot=exchange.firstHot();
        var shiftA=exchange.first();var shiftB=exchange.second();
        double outA=exchange.firstKelvin(), outB=exchange.secondKelvin();
        FluidStack productA=changeA.output(amountA/changeA.consumed()), productB=changeB.output(amountB/changeB.consumed());
        // Steam in a hot gas that cools to or below boiling leaves as water through the hot row's condensate tank.
        int hotRow=firstHot ? 0 : 1;
        var hotProduct=hotRow==0 ? productA : productB;
        double hotKelvin=hotRow==0 ? outA : outB;
        var hotInlet=hotRow==0 ? first : second;
        var split=SteamCondensate.separate(hotProduct,hotKelvin,FluidState.boilingKelvin(hotInlet,FluidState.pascal(hotInlet)),condensate[hotRow].getSpace());
        hotProduct=split.gas().isEmpty() ? split.gas() : FluidState.with(split.gas(),hotRow==0 ? outA : outB,FluidState.pascal(split.gas()));
        if(hotProduct.is(CEProcessFluids.WATER_GAS.get()) && hotKelvin<=SteamCondensate.BOILING_KELVIN)hotProduct.set(CEThermal.CONDENSATE.get(),true);
        // Air cooled with water or CO2 in it: what exceeds the outlet's capacity leaves the gas. Below 273.15 K water deposits as frost (above it
        // it condenses as a few microlitres of liquid, dropped without a tank); CO2 deposits as dry ice below its frost point.
        if(hotProduct.is(CEFluids.AIR_GAS.get()) && !hotProduct.isEmpty() && !AirImpurities.of(hotInlet).equals(AirImpurities.NONE)) {
            var in=AirImpurities.of(hotInlet);double pascal=FluidState.pascal(hotInlet);
            int water=Math.min(in.waterPpm(),AirImpurities.saturationWaterPpm(hotKelvin,pascal));
            int co2=in.co2Ppm()>0 && hotKelvin<co2FrostKelvin(in.co2Ppm(),pascal) ? 0 : in.co2Ppm();
            int hotAmount=hotRow==0 ? amountA : amountB;
            if(hotKelvin<273.15)frost+=hotAmount*(in.waterPpm()-water)/1e6;
            frost+=hotAmount*(in.co2Ppm()-co2)/1e6;
            hotProduct=AirImpurities.with(hotProduct,new AirImpurities.Content(water,co2));
        }
        if(hotRow==0)productA=hotProduct;else productB=hotProduct;
        var tube=reactor() ? react(productA,shiftA.kelvin(),shiftA.quality(),rateA) : new Reacted(productA,shiftA.kelvin(),shiftA.quality());
        if(tanks[1].fillAt(tube.stack(),tube.kelvin(),tube.quality(),SIMULATE)<tube.stack().getAmount()) {
            creditA=creditB=0;
            owner.thermalStatus("output",false);
            return;
        }
        tanks[0].drain(amountA,EXECUTE);
        tanks[2].drain(amountB,EXECUTE);
        // The outlet buffers take the streams at their real outlet temperature, so rounding loses no heat.
        tanks[1].fillAt(tube.stack(),tube.kelvin(),tube.quality(),EXECUTE);
        tanks[3].fillAt(productB,shiftB.kelvin(),shiftB.quality(),EXECUTE);
        if(!split.water().isEmpty())condensate[hotRow].fill(split.water(),EXECUTE);
        creditA=limited || changeA.consumed()==1 ? 0 : Math.min(allowA,first.getAmount())-amountA;
        creditB=limited || changeB.consumed()==1 ? 0 : Math.min(allowB,second.getAmount())-amountB;
        coolantRow=firstHot ? 1 : 0;
        outletKelvin[0]=(int)Math.round(tube.kelvin()*100);
        outletKelvin[1]=(int)Math.round(outB*100);
        lastCold=amountA;lastHot=amountB;
        ProductionMonitor.limitedBy(owner,limited ? "output" : amountA<rateA || amountB<rateB ? "feed" : "rated");
        ProductionMonitor.produced(owner,productA.getAmount()+(double)productB.getAmount(),0,0);
        lastExchangeTick=owner.getLevel().getGameTime();
        owner.thermalStatus("exchange",true);
        owner.thermalChanged();
    }
    /** A tube-side batch after its pass through the reactor's tubes: what it became, its outlet temperature and vapour quality. */
    private record Reacted(FluidStack stack,double kelvin,double quality) { }

    /**
     * The batch reacts by the datapack's continuous reactions while it stays in the tubes: their volume over the batch's actual volume flow.
     * ponytail: the heat exchange and the reaction run one after the other on the whole batch (exchange first, then the reaction adiabatically),
     * not along the length; slicing the tubes into cells that each exchange and react would give the real temperature profile and hot spot.
     */
    private Reacted react(FluidStack batch,double kelvin,double quality,int rate) {
        if(batch.isEmpty())return new Reacted(batch,kelvin,quality);
        // A gas batch is counted in standard mB; at the bore's rate it fills flowPerStep mB of the tubes, so its actual volume scales the same way.
        int volume=(int)Math.max(1,(long)batch.getAmount()*flowPerStep()/Math.max(1,rate));
        var tube=new ThermalFluidTank(Math.max(batch.getAmount()*4,8000),f->{}) {
            @Override protected boolean mixesGases() { return true; }
            @Override public int volumeCapacity() { return volume; }
        };
        tube.fillAt(batch,kelvin,quality,EXECUTE);
        double seconds=REACTOR_TUBE_VOLUME*owner.sections()/(volume/STEP_SECONDS);
        net.createkombinat.chemistry.ContinuousReactions.step(new VesselNode(tube,null,owner.getLevel(),owner.getBlockPos()),seconds);
        var out=tube.getFluid();
        return new Reacted(out,tube.kelvin(),tube.heat().quality(out));
    }

    /** The tubular reactor with nothing in its shell: the stream passes at the rated flow and reacts with its own heat. */
    private void adiabatic(FluidStack first) {
        int rate=streamRate(first), amount=Math.min(rate,first.getAmount());
        var tube=react(first.copyWithAmount(amount),tanks[0].kelvin(),tanks[0].heat().quality(first),rate);
        if(tanks[1].fillAt(tube.stack(),tube.kelvin(),tube.quality(),SIMULATE)<tube.stack().getAmount()) {
            owner.thermalStatus("output",false);
            return;
        }
        tanks[0].drain(amount,EXECUTE);
        tanks[1].fillAt(tube.stack(),tube.kelvin(),tube.quality(),EXECUTE);
        outletKelvin[0]=(int)Math.round(tube.kelvin()*100);
        lastCold=amount;lastHot=0;
        ProductionMonitor.plan(owner,flowPerStep()*8d,0,0);
        ProductionMonitor.limitedBy(owner,amount<rate ? "feed" : "rated");
        ProductionMonitor.produced(owner,tube.stack().getAmount(),0,0);
        lastExchangeTick=owner.getLevel().getGameTime();
        owner.thermalStatus("exchange",true);
        owner.thermalChanged();
    }

    public void write(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putIntArray("RowInlets",rowInlet);
        for(int i=0;i<tanks.length;i++)tag.put("Buffer"+i,tanks[i].writeToNBT(lookup,new CompoundTag()));
        tag.putDouble("Frost",frost);
        tag.putInt("LastCold",lastCold);
        tag.putInt("LastHot",lastHot);
        tag.putIntArray("OutletCentikelvin",outletKelvin);
        tag.putInt("CoolantRow",coolantRow);
        for(int row=0;row<condensate.length;row++) {
            if(!condensate[row].isEmpty())tag.put("Condensate"+row,condensate[row].writeToNBT(lookup,new CompoundTag()));
        }
    }

    public void read(CompoundTag tag, HolderLookup.Provider lookup) {
        var inlets=tag.getIntArray("RowInlets");
        var temperatures=tag.getIntArray("OutletCentikelvin");
        for(int row=0;row<rowInlet.length;row++) {
            rowInlet[row]=inlets.length==2 ? Math.clamp(inlets[row],-1,1) : -1;
            outletKelvin[row]=temperatures.length==2 ? Math.clamp(temperatures[row],0,1000000) : 0;
            condensate[row].readFromNBT(lookup,tag.getCompound("Condensate"+row));
        }
        for(int i=0;i<tanks.length;i++)tanks[i].readFromNBT(lookup,tag.getCompound("Buffer"+i));
        frost=Math.max(0,tag.getDouble("Frost"));
        lastCold=Math.max(0,tag.getInt("LastCold"));
        lastHot=Math.max(0,tag.getInt("LastHot"));
        coolantRow=tag.contains("CoolantRow") ? Math.clamp(tag.getInt("CoolantRow"),-1,1) : -1;
    }

    public boolean hasFluid() {
        return java.util.Arrays.stream(tanks).anyMatch(t->!t.isEmpty()) || java.util.Arrays.stream(condensate).anyMatch(t->!t.isEmpty());
    }

    public void clear() {
        for(var tank:tanks)tank.setFluid(FluidStack.EMPTY);
        for(var tank:condensate)tank.setFluid(FluidStack.EMPTY);
        java.util.Arrays.fill(outletKelvin,0);
        coolantRow=-1;
        frost=0;
        stop();
    }
}
