package net.createkombinat.block.entity;

import java.util.List;
import net.createkombinat.chemistry.ProcessModule;
import net.createkombinat.chemistry.ProcessRecipe;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Coolant flashing, condensation of the vapours of a cooled gas mixture, and independent graded water/steam pass-through buffers. */
public class AmmoniaSeparatorBlockEntity extends PlantFluidTankBlockEntity implements net.createkombinat.client.GoggleSpec.Source {
    private final ThermalFluidTank feed=tank(),liquid=tank(),recycle=tank(),water=tank(),steam=tank();
    private double progress;
    private int clock,portEpoch;
    private boolean syncNeeded, separating;
    /** What the drum is doing: condensing, separating, no_feed, warm (nothing in the feed is below its boiling point), thin (too little vapour for a whole millibucket of liquid) or output; with the liquid it makes and, when warm, the boiling point it must get below. */
    private String status="no_feed",refusal="warm";
    private FluidStack condensate=FluidStack.EMPTY;
    /** Vapour already condensed but short of a whole millibucket of liquid, in millibuckets of the vapour. */
    private FluidStack held=FluidStack.EMPTY;
    private float needKelvin,refusedKelvin,refusedPascal;
    private long workedAt=-1000,refusedAt=-1000,thinAt=-1000;
    private static final int LATCH=100;
    /** What the drum last did, held for {@link #LATCH} ticks while the next parcel is on its way: "condensing" or "separating" (a two-phase stream split on arrival). */
    private String worked="condensing";
    private Direction front=Direction.NORTH;
    public AmmoniaSeparatorBlockEntity(BlockPos pos,BlockState state){super(pos,state);}
    private ThermalFluidTank tank(){return new ThermalFluidTank(16000,f->changed()){@Override protected double ratingPascal(){return 200e5;}};}
    @Override protected void addVesselBehaviour(List<com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour> behaviours){ }
    @Override public void updateBoilerState(){ }
    @Override public int getMaxWidth(){return 1;}
    @Override public int getMaxLength(Direction.Axis axis,int width){return axis==Direction.Axis.Y ? 6 : 1;}
    @Override public void toggleWindows(){ }
    @Override public void setWindows(boolean windows){super.setWindows(false);}
    public Direction front(){return getControllerBE() instanceof AmmoniaSeparatorBlockEntity root ? root.front : front;}
    public void face(Direction side){if(side.getAxis().isHorizontal()){front=side;changed();}}
    @Override public void notifyMultiUpdated(){
        super.notifyMultiUpdated();
        if(level!=null){front=front();var state=getBlockState().setValue(net.createkombinat.block.AmmoniaSeparatorBlock.FACING,front).setValue(com.simibubi.create.content.fluids.tank.FluidTankBlock.SHAPE,com.simibubi.create.content.fluids.tank.FluidTankBlock.Shape.PLAIN);if(!state.equals(getBlockState()))level.setBlock(worldPosition,state,2);}
    }
    public float liquidFraction(){return Math.clamp((float)(liquid.getFluidAmount()+water.getFluidAmount())/volume(),0,1);}
    public FluidStack gaugeLiquid(){return liquid.isEmpty() ? water.getFluid().copy() : liquid.getFluid().copy();}
    public static void register(RegisterCapabilitiesEvent event){event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,CETransport.AMMONIA_SEPARATOR_ENTITY.get(),(be,side)->net.createkombinat.mixture.GasMixturePort.both(be.port(side),be));}
    private static final class Recipes { static final List<ProcessRecipe> ALL=ProcessRecipe.all().stream().filter(r->r.module()==ProcessModule.GAS_LIQUID_SEPARATOR).toList(); }
    public static List<ProcessRecipe> recipes(){return Recipes.ALL;}
    private static ProcessRecipe recipe(FluidStack input){return recipes().stream().filter(r->r.accepts(0,input)).findFirst().orElse(null);}
    /** The mixture's vapours that condense at the stream's temperature: those with a liquid form whose boiling point at their partial pressure (the stream's pressure times their share of the moles) is above it. */
    private static List<FluidStack> condensing(FluidStack stream){
        if(!MixtureHelper.isMixableGas(stream))return List.of();
        return MixtureHelper.components(stream).stream().filter(part->{
            var pair=PhaseChange.ofVapour(part);
            return pair!=null && FluidState.kelvin(part)<FluidState.boilingKelvin(part,FluidState.pascal(part)*part.getAmount()/stream.getAmount());
        }).toList();
    }
    /** Whether a gas mixture has a vapour that condenses, so the drum takes it whole and sends what stays gas out of its gas outlet. */
    public boolean condenses(FluidStack stream){
        var root=owner();if(root==null)return false;
        boolean takes=root.takesCondensing(stream);
        if(!takes && root.feed.isEmpty() && root.water.isEmpty() && root.steam.isEmpty())root.refuse(stream); // why a stream is refused, for the goggles
        return takes;
    }
    private boolean takesCondensing(FluidStack stream){return water.isEmpty() && steam.isEmpty() && (feed.isEmpty() || FluidThermal.mixable(feed.getFluid(),stream)) && !condensing(stream).isEmpty();}
    /** Condenses the vapours of the mixture in the feed, taking all of the flow: whole millibuckets of liquid go out as they accumulate, the sub-millibucket remainder is held, and the rest of the gas moves to the gas outlet. */
    private String condense(){
        var stream=feed.getFluid();
        if(stream.isEmpty() || !water.isEmpty() || !steam.isEmpty())return "no_feed";
        refusedKelvin=(float)FluidState.kelvin(stream);refusedPascal=(float)FluidState.pascal(stream);
        var rest=stream;FluidStack made=FluidStack.EMPTY,first=FluidStack.EMPTY,keep=held;
        for(var part:condensing(stream)){
            if(!first.isEmpty() && !FluidThermal.compatible(first,part.copyWithAmount(1)))continue;
            first=part.copyWithAmount(1);
            int ratio=PhaseChange.ofVapour(part).ratio(),total=part.getAmount()+(held.is(part.getFluid()) ? held.getAmount() : 0),whole=total/ratio;
            rest=MixtureHelper.isMixture(rest) ? MixtureHelper.removeComponent(rest,part,part.getAmount()).remaining() : FluidStack.EMPTY;
            // Condensation removes a constituent without restoring its neighbours' pre-cooling state.
            if(!rest.isEmpty()){
                FluidState.setKelvin(rest,FluidState.kelvin(stream));
                FluidState.setPascal(rest,FluidState.pascal(stream));
            }
            keep=part.copyWithAmount(total-whole*ratio);
            if(whole>0)made=made.isEmpty() ? part.copyWithAmount(whole) : MixtureHelper.merge(made,part.copyWithAmount(whole),true);
        }
        if(first.isEmpty())return refuse(stream);
        if(!held.isEmpty() && !held.is(first.getFluid()) && (rest.isEmpty() || MixtureHelper.gas(held)==MixtureHelper.gas(rest)))rest=rest.isEmpty() ? held : MixtureHelper.merge(rest,held,true); // another vapour condenses now: the held one goes on as gas; a held remainder below a millibucket that reads as liquid against the gas is dropped
        if(!made.isEmpty() && this.liquid.fill(made,IFluidHandler.FluidAction.SIMULATE)!=made.getAmount() || !rest.isEmpty() && recycle.fill(rest,IFluidHandler.FluidAction.SIMULATE)!=rest.getAmount())return "output";
        feed.drain(stream.getAmount(),IFluidHandler.FluidAction.EXECUTE);
        held=keep;
        if(!made.isEmpty()){this.liquid.fill(made,IFluidHandler.FluidAction.EXECUTE);condensate=made.copy();}
        if(!rest.isEmpty())recycle.fill(rest,IFluidHandler.FluidAction.EXECUTE);
        ProductionMonitor.produced(this,made.getAmount()+rest.getAmount(),0,0);
        changed();
        return "condensing";
    }
    /** Notes why the drum cannot condense a stream: "warm" when no vapour in it is below its boiling point at its partial pressure (that boiling point of the warmest is what it must get below), "thin" when one is but too little of it makes a whole millibucket of liquid. */
    private String refuse(FluidStack stream){
        boolean cold=false;double boiling=0;
        if(MixtureHelper.isMixableGas(stream))for(var part:MixtureHelper.components(stream)){
            if(PhaseChange.ofVapour(part)==null)continue;
            double point=FluidState.boilingKelvin(part,FluidState.pascal(part)*part.getAmount()/stream.getAmount());
            boiling=Math.max(boiling,point);cold|=FluidState.kelvin(part)<point;
        }
        if(boiling<=0)return "no_feed";
        long now=level.getGameTime();
        if(cold)thinAt=now;
        else if(now-thinAt<LATCH)return refusal; // a lone gas of a stream already refused as too thin
        needKelvin=(float)boiling;refusedKelvin=(float)FluidState.kelvin(stream);refusedPascal=(float)FluidState.pascal(stream);refusedAt=now;refusal=cold ? "thin" : "warm";
        return refusal;
    }
    private void setStatus(String next){if(!status.equals(next)){status=next;syncNeeded=true;}}
    public String status(){return ready() ? status : "unformed";}
    public FluidStack condensate(){return condensate.copy();}
    public FluidStack held(){return held.copy();}
    public float needKelvin(){return needKelvin;}
    /** The temperature and pressure of the stream the drum last worked on or refused. */
    public float refusedKelvin(){return refusedKelvin;}
    public float refusedPascal(){return refusedPascal;}
    public int capacity(){return volume();}
    @Override public net.createkombinat.client.GoggleSpec.Readout readout(){return net.createkombinat.client.GoggleSpec.separator(getControllerBE() instanceof AmmoniaSeparatorBlockEntity root ? root : this);}
    private void changed(){syncNeeded=true;setChanged();}
    public FluidStack feed(){return feed.getFluid().copy();}
    public FluidStack liquid(){return liquid.getFluid().copy();}
    public FluidStack recycle(){return recycle.getFluid().copy();}
    public FluidStack water(){return water.getFluid().copy();}
    public FluidStack steam(){return steam.getFluid().copy();}
    public boolean ready(){return isController() && getHeight()>=2 && !isRemoved() && level!=null;}
    public boolean separating(){return ready() && separating;}
    private boolean chemicalContents(){return !feed.isEmpty() || !liquid.isEmpty() || !recycle.isEmpty() || progress>0;}
    public boolean hasProcessContents(){return chemicalContents() || !water.isEmpty() || !steam.isEmpty();}
    private AmmoniaSeparatorBlockEntity owner(){return getControllerBE() instanceof AmmoniaSeparatorBlockEntity be && be.ready() ? be : null;}
    private int volume(){return Math.max(1,getWidth()*getWidth()*getHeight())*16000;}
    private void resize(){for(var tank:List.of(feed,liquid,recycle,water,steam)){var kept=tank.getFluid().copy();tank.setCapacity(volume());tank.setFluid(kept);}}
    @Override public void setWidth(int width){if(width!=getWidth())portEpoch++;super.setWidth(width);resize();}
    @Override public void setHeight(int height){if(height!=getHeight())portEpoch++;super.setHeight(height);resize();}
    private IFluidHandler port(Direction side){
        var root=owner();if(root==null || side==null)return null;int layer=worldPosition.getY()-root.worldPosition.getY();
        if(side==Direction.UP)return layer==root.getHeight()-1 ? new Port(root,Mode.GAS) : null;
        if(side==Direction.DOWN)return layer==0 ? new Port(root,Mode.LIQUID) : null;
        return layer==root.getHeight()-1 ? new Port(root,Mode.INLET) : null;
    }
    @Override public void tick(){super.tick();if(level==null || level.isClientSide || !ready())return;if(++clock%5==0)process(.25);if(syncNeeded && clock%10==0){syncNeeded=false;sendData();}}
    private FluidStack product(ProcessRecipe recipe,int slot,int count){return product(recipe,slot,count,feed.getFluid());}
    private FluidStack product(ProcessRecipe recipe,int slot,int count,FluidStack source){var result=recipe.outputs().get(slot).copyWithAmount(recipe.outputs().get(slot).getAmount()*count);if(!result.isEmpty() && FluidForm.HOT_REACTOR_COOLANT.matches(source))FluidThermal.processComponents(source,result);return result;}
    public void process(double seconds){
        if(!ready() || !Double.isFinite(seconds) || seconds<=0)return;
        var recipe=water.isEmpty() && steam.isEmpty() ? recipe(feed.getFluid()) : null;
        if(recipe==null){
            ProductionMonitor.plan(this,capacity()*4,0,0); // it takes in its whole feed each step
            var result=condense();
            boolean condensed=result.equals("condensing");
            long now=level.getGameTime();
            if(condensed){workedAt=now;worked="condensing";}
            // A stream arrives in batches and a warm one is refused at the port: hold what it last did while the next is on its way: condensing or splitting, else the reason a stream was refused.
            var shown=!result.equals("no_feed") ? result : now-workedAt<LATCH ? worked : now-refusedAt<LATCH ? refusal : result;
            setStatus(shown);
            ProductionMonitor.limitedBy(this,shown.equals("condensing") || shown.equals("separating") ? "rated" : shown.equals("no_feed") ? "feed" : shown);
            setSeparating(condensed);return;
        }
        int size=getWidth()*getWidth()*getHeight();
        ProductionMonitor.plan(this,ProductionMonitor.batchRate(ProductionMonitor.fluids(recipe.outputs()),size,((recipe.ticks()+4)/5)*5,1),0,0);
        int feedCount=feed.getFluidAmount()/recipe.inputs().getFirst().getAmount();
        int count=Math.min(size,feedCount);
        count=Math.min(count,liquid.fill(product(recipe,0,count),IFluidHandler.FluidAction.SIMULATE)/recipe.outputs().get(0).getAmount());
        count=Math.min(count,recycle.fill(product(recipe,1,count),IFluidHandler.FluidAction.SIMULATE)/recipe.outputs().get(1).getAmount());
        ProductionMonitor.limitedBy(this,count<Math.min(size,feedCount) ? "output" : feedCount<size ? "feed" : "rated");
        setStatus(count>0 ? "separating" : feedCount<=0 ? "no_feed" : "output");
        setSeparating(count>0);
        if(count<=0)return;progress+=Math.min(1,seconds)*20;
        if(progress>=recipe.ticks()){
            var madeLiquid=product(recipe,0,count);var madeGas=product(recipe,1,count);feed.drain(recipe.inputs().getFirst().getAmount()*count,IFluidHandler.FluidAction.EXECUTE);
            liquid.fill(madeLiquid,IFluidHandler.FluidAction.EXECUTE);recycle.fill(madeGas,IFluidHandler.FluidAction.EXECUTE);progress=0;
            ProductionMonitor.produced(this,madeLiquid.getAmount()+madeGas.getAmount(),0,0);
        }changed();
    }
    /** A stream that is both liquid and gas is split here: liquid to the bottom outlet, gas to the top. Returns the amount of the stream taken. */
    private int separateStream(FluidStack stream,IFluidHandler.FluidAction action){
        if(!ready())return 0; // a stream splits on arrival, beside any single-phase feed waiting for its batch
        boolean isWater=stream.is(Fluids.WATER);
        if(isWater ? chemicalContents() : !water.isEmpty() || !steam.isEmpty())return 0;
        var liquidTank=isWater ? water : liquid;var gasTank=isWater ? steam : recycle;
        int taken=TwoPhase.divide(stream,liquidTank,gasTank,action);
        if(taken>0 && action.execute()){workedAt=level.getGameTime();worked="separating";changed();}
        return taken;
    }
    private void setSeparating(boolean active){if(separating!=active){separating=active;syncNeeded=true;}}
    @Override public void removeController(boolean keepFluids){front=front();portEpoch++;super.removeController(keepFluids);}
    public void vent(){
        if(level==null || level.isClientSide)return;
        if(hasProcessContents() && level instanceof ServerLevel server)server.sendParticles(ParticleTypes.CLOUD,worldPosition.getX()+.5,worldPosition.getY()+1,worldPosition.getZ()+.5,24,.6,.8,.6,.03);
        for(var tank:List.of(feed,liquid,recycle,water,steam)){net.createkombinat.safety.ToxicGas.release(level,worldPosition,tank.getFluid().copy());tank.setFluid(FluidStack.EMPTY);}held=FluidStack.EMPTY;progress=0;changed();
    }
    private enum Mode{INLET,GAS,LIQUID}
    private final class Port implements IFluidHandler {
        private final AmmoniaSeparatorBlockEntity root;private final Mode mode;private final int epoch;
        Port(AmmoniaSeparatorBlockEntity root,Mode mode){this.root=root;this.mode=mode;epoch=root.portEpoch;}
        private boolean live(){return !isRemoved() && level!=null && level.getBlockEntity(worldPosition)==AmmoniaSeparatorBlockEntity.this && owner()==root && epoch==root.portEpoch;}
        private ThermalFluidTank output(){return mode==Mode.GAS ? root.recycle.isEmpty() ? root.steam : root.recycle : root.liquid.isEmpty() ? root.water : root.liquid;}
        private ThermalFluidTank input(int slot){return slot==0 ? root.feed : slot==1 ? root.water : root.steam;}
        public int getTanks(){return mode==Mode.INLET ? 3 : 1;}
        public FluidStack getFluidInTank(int slot){return !live() || slot<0 || slot>=getTanks() ? FluidStack.EMPTY : (mode==Mode.INLET ? input(slot) : output()).getFluidInTank(0).copy();}
        public int getTankCapacity(int slot){return !live() || slot<0 || slot>=getTanks() ? 0 : (mode==Mode.INLET ? input(slot) : output()).getCapacity();}
        public boolean isFluidValid(int slot,FluidStack stack){
            if(!live() || mode!=Mode.INLET || slot<0 || slot>2 || stack.isEmpty())return false;
            if(slot==0 && TwoPhase.is(stack))return root.separateStream(stack,IFluidHandler.FluidAction.SIMULATE)>0;
            if(slot!=0)return !root.chemicalContents() && (slot==1 ? net.createkombinat.thermal.FluidState.liquidWater(stack) : Steam.is(stack));
            if(root.condenses(stack))return true;
            var recipe=recipe(stack);return recipe!=null && root.water.isEmpty() && root.steam.isEmpty() && (root.liquid.isEmpty() || FluidThermal.compatible(root.liquid.getFluid(),root.product(recipe,0,1,stack))) && (root.recycle.isEmpty() || FluidThermal.compatible(root.recycle.getFluid(),root.product(recipe,1,1,stack)));
        }
        public int fill(FluidStack stack,FluidAction action){if(TwoPhase.is(stack))return live() && mode==Mode.INLET ? root.separateStream(stack,action) : 0;for(int slot=0;slot<getTanks();slot++)if(isFluidValid(slot,stack))return input(slot).fill(stack,action);return 0;}
        public FluidStack drain(int amount,FluidAction action){return !live() || mode==Mode.INLET ? FluidStack.EMPTY : output().drain(amount,action);}
        public FluidStack drain(FluidStack stack,FluidAction action){return FluidThermal.compatible(getFluidInTank(0),stack) ? drain(stack.getAmount(),action) : FluidStack.EMPTY;}
    }
    @Override public boolean addToGoggleTooltip(List<Component> text,boolean sneaking){
        text.add(getBlockState().getBlock().getName());if(owner()==null)text.add(Component.translatable("separator.create_kombinat.short"));return true;
    }
    @Override public void write(CompoundTag tag,HolderLookup.Provider lookup,boolean packet){super.write(tag,lookup,packet);var tanks=List.of(feed,liquid,recycle,water,steam);var names=List.of("Feed","Liquid","Recycle","SeparatorWater","SeparatorSteam");for(int i=0;i<tanks.size();i++)tag.put(names.get(i),tanks.get(i).writeToNBT(lookup,new CompoundTag()));tag.putDouble("Progress",progress);if(!held.isEmpty())tag.put("Held",held.save(lookup));tag.putString("Front",front.getSerializedName());if(packet){tag.putBoolean("Separating",separating);tag.putString("Status",status);tag.putFloat("Need",needKelvin);tag.putFloat("RefusedK",refusedKelvin);tag.putFloat("RefusedPa",refusedPascal);if(!condensate.isEmpty())tag.put("Condensate",condensate.save(lookup));}}
    @Override public void read(CompoundTag tag,HolderLookup.Provider lookup,boolean packet){super.read(tag,lookup,packet);resize();var tanks=List.of(feed,liquid,recycle,water,steam);var names=List.of("Feed","Liquid","Recycle","SeparatorWater","SeparatorSteam");for(int i=0;i<tanks.size();i++)tanks.get(i).readFromNBT(lookup,tag.getCompound(names.get(i)));held=tag.contains("Held") ? FluidStack.parseOptional(lookup,tag.getCompound("Held")) : FluidStack.EMPTY;var recipe=recipe(feed.getFluid());double saved=tag.getDouble("Progress");progress=recipe!=null && Double.isFinite(saved) ? Math.clamp(saved,0,recipe.ticks()-1) : 0;var side=Direction.byName(tag.getString("Front"));front=side!=null && side.getAxis().isHorizontal() ? side : Direction.NORTH;separating=packet && tag.getBoolean("Separating");status=packet && tag.contains("Status") ? tag.getString("Status") : "no_feed";needKelvin=packet ? tag.getFloat("Need") : 0;refusedKelvin=packet ? tag.getFloat("RefusedK") : 0;refusedPascal=packet ? tag.getFloat("RefusedPa") : 0;condensate=packet && tag.contains("Condensate") ? FluidStack.parseOptional(lookup,tag.getCompound("Condensate")) : FluidStack.EMPTY;portEpoch++;if(level!=null)invalidateCapabilities();}
}
