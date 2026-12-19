package net.createkombinat.block.entity;

import net.createkombinat.thermal.FluidForm;
import java.util.*;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.block.*;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Create owns structural grouping. Every cell retains its own finite process hold-up through merges and splits. */
public class FractionatingColumnBlockEntity extends SmartBlockEntity implements IMultiBlockEntityContainer, IHaveGoggleInformation, net.createkombinat.control.ProcessMeasurable, net.createkombinat.client.GoggleSpec.Source {
    private static final String KEY="distillation.create_kombinat.";
    private static final int SLOTS=DistillationProfile.SLOTS, INTERVAL=5;
    private final int[] held=new int[SLOTS];
    private final int[] stocks=new int[SLOTS];
    private float progress;
    private double exactFlow;
    private int scale;
    /** Gas-equivalent mB of the air fed as liquid; only this much of the products may leave as LN2/LOX. */
    /** Liquid fed, in gas-equivalent mB, as its nitrogen (credit) and oxygen (creditOxygen) parts; fractional so the few percent of liquid in small two-phase parcels add up. */
    private double credit,creditOxygen;
    /** Air mode: the column's temperature, the feed's mixed into the trays' thermal mass. Above COLD_KELVIN it is still cooling down and nothing separates. */
    private double columnKelvin=293.15;
    private static final double COLD_KELVIN=120,THERMAL_MASS=4000;
    private String localRecipe="air",activeRecipe="air";
    private int compatibleCapacity;
    private List<FractionatingColumnBlockEntity> members=List.of();
    private BlockPos controller;
    private int width=1,height=1,epoch,clock;
    private boolean connectivityPending=true,geometryDirty=true,inventoryDirty=true,valid,syncNeeded=true,running;
    private String status="height";
    /** Game time a pipe last offered air still carrying water or CO2, which the column refuses. */
    private long wetOffered=-100;
    private long structureScans;
    public FractionatingColumnBlockEntity(BlockPos pos,BlockState state) {
        super(CEDistillation.COLUMN_ENTITY.get(),pos,state);setLazyTickRate(20);
    }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }
    @Override public boolean isController() { return controller==null || controller.equals(worldPosition); }
    @Override public BlockPos getController() { return isController() ? worldPosition : controller; }
    @Override @SuppressWarnings("unchecked") public FractionatingColumnBlockEntity getControllerBE() {
        if (isController()) return this;
        if (level==null || !level.hasChunkAt(controller)) return null;
        return level.getBlockEntity(controller) instanceof FractionatingColumnBlockEntity be && !be.isRemoved() ? be : null;
    }
    @Override public BlockPos getLastKnownPos() { return worldPosition; }
    @Override public Direction.Axis getMainConnectionAxis() { return Direction.Axis.Y; }
    @Override public int getMaxWidth() { return DistillationProfile.MAX_WIDTH; }
    @Override public int getMaxLength(Direction.Axis axis,int candidateWidth) { return axis==Direction.Axis.Y ? DistillationProfile.MAX_HEIGHT : 3; }
    @Override public int getWidth() { return width; }
    @Override public int getHeight() { return height; }
    @Override public void setWidth(int value) { width=Math.clamp(value,1,3); }
    @Override public void setHeight(int value) { height=Math.clamp(value,1,DistillationProfile.MAX_HEIGHT); }
    @Override public void setController(BlockPos pos) {
        if (Objects.equals(controller,pos)) return;
        controller=pos.immutable();progress=0;members=List.of();invalidateLocal();
    }
    @Override public void removeController(boolean keepContents) {
        controller=null;width=height=1;progress=0;members=List.of();connectivityPending=true;invalidateLocal();
    }
    @Override public void preventConnectivityUpdate() { connectivityPending=false; }
    @Override public void notifyMultiUpdated() { invalidateLocal();shape(); }
    private void invalidateLocal() {
        valid=false;geometryDirty=true;inventoryDirty=true;epoch++;syncNeeded=true;setChanged();
        if (level!=null && !level.isClientSide()) level.invalidateCapabilities(worldPosition);
    }
    public void requestConnectivity() {
        if (level==null || level.isClientSide()) return;
        FractionatingColumnBlockEntity owner=getControllerBE();
        if (owner!=null) {
            owner.connectivityPending=true;owner.invalidateLocal();
            for (var member:owner.members) if (level.hasChunkAt(member.worldPosition)) level.invalidateCapabilities(member.worldPosition);
        } else { controller=null;width=height=1; }
        connectivityPending=true;invalidateLocal();
    }
    @Override public void initialize() {
        super.initialize();
        if (level!=null && !level.isClientSide()) requestConnectivity();
    }
    private boolean loaded(int margin) {
        for (int x=0;x<2;x++) for (int z=0;z<2;z++)
            if (!level.hasChunkAt(worldPosition.offset(x==0 ? -margin : width-1+margin,0,z==0 ? -margin : width-1+margin))) return false;
        return true;
    }
    @Override public void tick() {
        super.tick();if (level==null || level.isClientSide()) return;clock++;
        if (connectivityPending && (clock==1 || clock%5==0)) {
            // Create's public grouping API searches nearby candidate origins. Check that neighbourhood before invoking it.
            if (loaded(6)) { connectivityPending=false;ConnectivityHandler.formMulti(this);geometryDirty=true; }
            else { setStatus("unloaded",false);return; }
        }
        if (!isController()) return;
        if (valid && !loaded(1)) { invalidateLocal();setStatus("unloaded",false); }
        if (geometryDirty && !connectivityPending && (clock==1 || clock%5==0)) validateGeometry();
        if (ready() && clock%INTERVAL==0) process();
    }
    @Override public void lazyTick() {
        super.lazyTick();
        if (level!=null && !level.isClientSide() && syncNeeded) { sendData();syncNeeded=false; }
    }
    public void rebuild() {
        if (level==null || level.isClientSide() || !loaded(6)) return;
        connectivityPending=false;ConnectivityHandler.formMulti(this);
        FractionatingColumnBlockEntity owner=getControllerBE();if (owner!=null) owner.validateGeometry();
    }
    public void validateGeometry() {
        if (!isController() || level==null || level.isClientSide()) return;
        structureScans++;geometryDirty=false;valid=false;members=List.of();
        if (!loaded(1)) { geometryDirty=true;setStatus("unloaded",false);return; }
        if (width!=DistillationProfile.REQUIRED_WIDTH) { setStatus("width",false);shape();return; }
        if (height<2) { setStatus("height",false);shape();return; }
        List<FractionatingColumnBlockEntity> found=new ArrayList<>(width*width*height);
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) for (int z=0;z<width;z++) {
            BlockPos pos=worldPosition.offset(x,y,z);
            if (!(level.getBlockEntity(pos) instanceof FractionatingColumnBlockEntity part) || !part.getController().equals(worldPosition)) { setStatus("structure",false);return; }
            found.add(part);
        }
        for (var part:found) for (Direction side:Direction.values()) {
            BlockPos pos=part.worldPosition.relative(side);
            if (inside(pos)) continue;
            if (level.getBlockState(pos).is(CEDistillation.COLUMN.get())) { setStatus("overhang",false);return; }
        }
        members=List.copyOf(found);inventoryDirty=true;valid=true;epoch++;
        for (var part:members) { part.connectivityPending=false;part.geometryDirty=false; }
        refreshPorts();
        setStatus("idle",false);
        refreshStocks();syncNeeded=true;setChanged();
    }
    private boolean inside(BlockPos pos) {
        return pos.getX()>=worldPosition.getX() && pos.getX()<worldPosition.getX()+width && pos.getZ()>=worldPosition.getZ() && pos.getZ()<worldPosition.getZ()+width && pos.getY()>=worldPosition.getY() && pos.getY()<worldPosition.getY()+height;
    }
    private void shape() {
        if (level==null || level.isClientSide() || isRemoved()) return;
        BlockPos origin=getController();int y=worldPosition.getY()-origin.getY();
        int x=worldPosition.getX()-origin.getX(),z=worldPosition.getZ()-origin.getZ();
        if (x<0 || x>=width || z<0 || z>=width || y<0 || y>=height) return;
        var section=height==1 ? FractionatingColumnBlock.Section.SINGLE : y==0 ? FractionatingColumnBlock.Section.BASE : y==height-1 ? FractionatingColumnBlock.Section.TOP : y==1 ? FractionatingColumnBlock.Section.SERVICE : FractionatingColumnBlock.Section.BODY;
        int cut=0,inlet=0;
        if (width==DistillationProfile.REQUIRED_WIDTH && height>=2) {
            if (z==0 && x==(width-1)/2) {
                var owner=getControllerBE();var fraction=owner==null ? null : DistillationProfile.fraction(owner.activeRecipe);
                int slot=fraction==null ? 0 : DistillationProfile.fractionSlot(y,height,fraction.outputs().size());
                cut=fraction==null ? DistillationProfile.outlet(y,height) : slot;
            }
            if (x==width-1 && z==(width-1)/2 && y==DistillationProfile.feedLayer(height)) inlet=1;
        }
        BlockState next=getBlockState().setValue(FractionatingColumnBlock.WIDTH,width).setValue(FractionatingColumnBlock.CELL,z*3+x).setValue(FractionatingColumnBlock.SECTION,section).setValue(FractionatingColumnBlock.CUT,cut).setValue(FractionatingColumnBlock.INLET,inlet);
        if (next!=getBlockState()) level.setBlock(worldPosition,next,Block.UPDATE_CLIENTS);
    }
    public boolean ready() { return valid && isController() && !geometryDirty && !connectivityPending && !isRemoved() && level!=null && loaded(1); }
    public long structureScans() { return structureScans; }
    public int batchCapacity() { return DistillationProfile.BATCHES*width*width; }
    public int capacity() { refreshStocks();return compatibleCapacity; }
    public boolean airMode() { return activeRecipe.equals("air"); }
    public String recipeId() { return activeRecipe; }
    public int requiredHeight() { return DistillationProfile.requiredHeight(activeRecipe); }
    public int cycleTicks() { var fraction=DistillationProfile.fraction(activeRecipe);return fraction==null ? DistillationProfile.CYCLE_TICKS : fraction.ticks(); }
    private static FluidStack template(String recipe,int slot) {
        if(recipe.equals("air"))return slot<=DistillationProfile.NITROGEN ? DistillationProfile.stack(slot,1) : FluidStack.EMPTY;
        var fraction=DistillationProfile.fraction(recipe);
        return fraction==null || slot<0 || slot>fraction.outputs().size() ? FluidStack.EMPTY : slot==0 ? fraction.input() : fraction.outputs().get(slot-1);
    }
    public FluidStack content(int slot) {
        var fluid=template(activeRecipe,slot);
        if(fluid.isEmpty() || stock(slot)<=0)return FluidStack.EMPTY;
        return net.createkombinat.mixture.MixtureHelper.isMixture(fluid) ? net.createkombinat.mixture.MixtureHelper.createStack(net.createkombinat.mixture.MixtureHelper.extractContents(fluid).resized(stock(slot)),net.createkombinat.mixture.MixtureHelper.data(fluid),false) : fluid.copyWithAmount(stock(slot));
    }
    public float progress() { return progress; }
    public String status() { return status; }
    @Override public net.createkombinat.client.GoggleSpec.Readout readout() { return net.createkombinat.client.GoggleSpec.column(this); }
    /** The fluid a slot holds or gives for the active recipe, whether or not any is in stock. */
    public FluidStack slotFluid(int slot) { return template(activeRecipe,slot); }
    public boolean running() { return running; }
    private void refreshStocks() {
        if (!inventoryDirty) return;
        Arrays.fill(stocks,0);compatibleCapacity=0;
        if (members.isEmpty()) {if(localRecipe.equals(activeRecipe))System.arraycopy(held,0,stocks,0,SLOTS);compatibleCapacity=DistillationProfile.BUFFER_PER_BLOCK;}
        else for (var part:members) {
            boolean same=part.localRecipe.equals(activeRecipe);
            if(same || Arrays.stream(part.held).allMatch(n->n==0))compatibleCapacity+=DistillationProfile.BUFFER_PER_BLOCK;
            if(same)for(int i=0;i<SLOTS;i++)stocks[i]+=part.held[i];
        }
        inventoryDirty=false;
    }
    public int stock(int slot) { refreshStocks();return stocks[slot]; }
    private void changed(int slot,int delta) {
        setChanged();FractionatingColumnBlockEntity owner=getControllerBE();
        if (owner!=null) {
            if (owner.valid && !owner.inventoryDirty && localRecipe.equals(owner.activeRecipe)) owner.stocks[slot]+=delta;else owner.inventoryDirty=true;
            owner.syncNeeded=true;owner.setChanged();
        }
    }
    private void process() {
        selectExistingRecipe();
        var fraction = DistillationProfile.fraction(activeRecipe);
        if (airMode()) planProduction(Arrays.stream(DistillationProfile.PRODUCT_AMOUNT).sum(), DistillationProfile.CYCLE_TICKS);
        else if (fraction != null) planProduction(ProductionMonitor.fluids(fraction.outputs()), fraction.ticks());
        if(height<requiredHeight()) { setStatus(totalStored()==0 ? "feed" : "height",false);return; }
        if (level.hasNeighborSignal(worldPosition)) { setStatus("redstone",false);return; }
        // Air separates only on liquid reflux in a cold column; until then the air leaves the top unseparated.
        boolean active=airMode() ? refluxing() && separate() : fractionate();
        // A continuous column stops with feed left only when a product has no room.
        if(!active && airMode() && !refluxing() && stock(DistillationProfile.AIR)>0)setStatus(cooling() ? "cooldown" : "no_reflux",false);else setStatus(active ? "running" : stock(0)>0 ? "products_full" : level.getGameTime()-wetOffered<40 ? "wet_feed" : "feed",active);
        if (active) { setChanged();syncNeeded=true; }
    }
    private int totalStored() {int total=0;for(var part:members)for(int n:part.held)total+=n;return total;}
    private void selectExistingRecipe() {
        refreshStocks();if(Arrays.stream(stocks).anyMatch(n->n>0))return;
        for(var part:members)if(Arrays.stream(part.held).anyMatch(n->n>0)){adoptRecipe(part.localRecipe);return;}
    }
    private void adoptRecipe(String recipe) {
        if(activeRecipe.equals(recipe))return;
        activeRecipe=recipe;credit=0;creditOxygen=0;columnKelvin=293.15;progress=0;scale=0;inventoryDirty=true;epoch++;syncNeeded=true;setChanged();
        refreshPorts();
    }
    private void refreshPorts() {
        for(var part:members) {
            part.shape();level.invalidateCapabilities(part.worldPosition);
            part.getBlockState().updateNeighbourShapes(level,part.worldPosition,Block.UPDATE_ALL);
        }
        // A new process changes endpoints even though the neighbouring pipe blocks stay in place.
        for(var part:members)for(var side:List.of(Direction.NORTH,Direction.EAST)) {
            var at=part.worldPosition.relative(side);
            if(level.hasChunkAt(at))com.simibubi.create.content.fluids.FluidPropagator.propagateChangedPipe(level,at,level.getBlockState(at));
        }
    }
    /** The feed is converted a little every tick; the batch in hand is the fraction {@code progress} of the cycle, which is also what is saved. */
    private boolean fractionate() {
        var recipe=DistillationProfile.fraction(activeRecipe);if(recipe==null)return false;
        int feed=Math.min(batchCapacity(),stock(0)/recipe.input().getAmount());
        int batches=feed;
        for(int i=0;i<recipe.outputs().size();i++)batches=Math.min(batches,(capacity()-stock(i+1))/recipe.outputs().get(i).getAmount());
        reportBatch(feed, batches);
        double flow=flow(recipe.ticks());
        double f=batchCapacity()*(double)INTERVAL/recipe.ticks();
        f=Math.min(f,net.createkombinat.chemistry.ReactionFlow.feedLimit(recipe.input().getAmount(),flow,stock(0)));
        for(int i=0;i<recipe.outputs().size();i++)f=Math.min(f,net.createkombinat.chemistry.ReactionFlow.roomLimit(recipe.outputs().get(i).getAmount(),flow,capacity()-stock(i+1)));
        if(f<=1e-9)return false;
        int owed=owed(recipe.input().getAmount(),flow,f);
        if(owed>0)move(0,-owed);
        int total=0;
        for(int i=0;i<recipe.outputs().size();i++){int give=made(recipe.outputs().get(i).getAmount(),flow,f);if(give>0){move(i+1,give);total+=give;}}
        ProductionMonitor.produced(this, total, 0, 0);
        moveOn(flow,f,recipe.ticks());
        return true;
    }
    /** Air is separated the same way, a little every tick. */
    private boolean separate() {
        int feed=Math.min(batchCapacity(),stock(DistillationProfile.AIR)/DistillationProfile.AIR_BATCH);
        int batches=feed;
        for (int i=0;i<DistillationProfile.PRODUCT.length;i++) batches=Math.min(batches,(capacity()-stock(DistillationProfile.PRODUCT[i]))/DistillationProfile.PRODUCT_AMOUNT[i]);
        reportBatch(feed, batches);
        double flow=flow(DistillationProfile.CYCLE_TICKS);
        double f=batchCapacity()*(double)INTERVAL/DistillationProfile.CYCLE_TICKS;
        f=Math.min(f,net.createkombinat.chemistry.ReactionFlow.feedLimit(DistillationProfile.AIR_BATCH,flow,stock(DistillationProfile.AIR)));
        for (int i=0;i<DistillationProfile.PRODUCT.length;i++) f=Math.min(f,net.createkombinat.chemistry.ReactionFlow.roomLimit(DistillationProfile.PRODUCT_AMOUNT[i],flow,capacity()-stock(DistillationProfile.PRODUCT[i])));
        if (f<=1e-9) return false;
        int owed=owed(DistillationProfile.AIR_BATCH,flow,f);
        if (owed>0) move(DistillationProfile.AIR,-owed);
        int total=0;
        for (int i=0;i<DistillationProfile.PRODUCT.length;i++) { int give=made(DistillationProfile.PRODUCT_AMOUNT[i],flow,f);if (give>0) { move(DistillationProfile.PRODUCT[i],give);total+=give; } }
        ProductionMonitor.produced(this, total, 0, 0);
        moveOn(flow,f,DistillationProfile.CYCLE_TICKS);
        return true;
    }
    /** The exact position in the batch, 0 to 1, while it still matches the saved {@code progress}; otherwise the saved one. */
    private double flow(int ticks) { return Math.abs(exactFlow*ticks-progress)<1e-3 ? exactFlow : Math.min(1,progress/ticks); }
    private void moveOn(double flow,double f,int ticks) { exactFlow=net.createkombinat.chemistry.ReactionFlow.next(flow,f);progress=(float)(exactFlow*ticks); }
    /** What a conversion moving on by {@code f} batches from {@code flow} takes of an amount per batch: ahead of the products, so nothing is made from nothing. */
    private static int owed(int amount,double flow,double f) { return net.createkombinat.chemistry.ReactionFlow.owed(amount,flow,f); }
    private static int made(int amount,double flow,double f) { return net.createkombinat.chemistry.ReactionFlow.made(amount,flow,f); }
    private void planProduction(int amount, int ticks) {
        ProductionMonitor.plan(this, ProductionMonitor.batchRate(amount, batchCapacity(), ticks, INTERVAL) / INTERVAL, 0, 0);
    }
    private void reportBatch(int feed, int batches) {
        ProductionMonitor.limitedBy(this, batches < feed ? "output" : feed < batchCapacity() ? "feed" : "rated");
    }
    private void move(int slot,int amount) {
        int remaining=Math.abs(amount);
        for (var part:members) {
            if(!part.localRecipe.equals(activeRecipe) && Arrays.stream(part.held).anyMatch(n->n>0))continue;
            int n=Math.min(remaining,amount>0 ? DistillationProfile.BUFFER_PER_BLOCK-part.held[slot] : part.held[slot]);
            if (n==0) continue;
            part.localRecipe=activeRecipe;
            part.held[slot]+=amount>0 ? n : -n;
            part.changed(slot,amount>0 ? n : -n);remaining-=n;if (remaining==0) return;
        }
        if (remaining!=0) throw new IllegalStateException("Distillation hold-up accounting mismatch");
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,CEDistillation.COLUMN_ENTITY.get(),(be,side)->net.createkombinat.mixture.GasMixturePort.both(be.port(side),be.getControllerBE()));
    }
    public IFluidHandler port(Direction side) {
        FractionatingColumnBlockEntity owner=getControllerBE();
        if (side==null) return new Port(owner==null ? this : owner,-1,false,false);
        if (owner==null || !owner.ready()) return null;
        int x=worldPosition.getX()-owner.worldPosition.getX(),z=worldPosition.getZ()-owner.worldPosition.getZ(),y=worldPosition.getY()-owner.worldPosition.getY();
        if (side==Direction.EAST && x==owner.width-1 && z==(owner.width-1)/2) {
            if(y==DistillationProfile.feedLayer(owner.height))return new Port(owner,0,true,false);
        }
        // The west face of the outlet cell draws the liquid (LN2 from the top condenser, LOX from the sump), so gas and liquid leave by separate nozzles.
        if (side==Direction.WEST && z==0 && x==0 && owner.airMode()) {
            int outlet=DistillationProfile.outlet(y,owner.height),slot=outlet>0 ? DistillationProfile.outletSlot(outlet) : 0;
            if (slot==DistillationProfile.NITROGEN || slot==DistillationProfile.OXYGEN) return new Port(owner,slot,false,true,true);
        }
        if (side==Direction.NORTH && z==0 && x==(owner.width-1)/2) {
            if(owner.airMode()){int outlet=DistillationProfile.outlet(y,owner.height);if(outlet>0)return new Port(owner,DistillationProfile.outletSlot(outlet),false,true);}
            else {var recipe=DistillationProfile.fraction(owner.activeRecipe);int slot=recipe==null ? 0 : DistillationProfile.fractionSlot(y,owner.height,recipe.outputs().size());if(slot>0)return new Port(owner,slot,false,true);}
        }
        return null;
    }
    private void setStatus(String value,boolean work) {
        if (!work) ProductionMonitor.limitedBy(this, switch (value) {
            case "products_full" -> "output";
            case "redstone", "feed" -> value;
            case "wet_feed", "cooldown", "no_reflux" -> "feed";
            default -> "structure";
        });
        if (status.equals(value) && running==work) return;status=value;running=work;syncNeeded=true;setChanged();
    }
    public void vent() {
        if (level==null || level.isClientSide()) return;
        boolean released=Arrays.stream(held).anyMatch(amount->amount>0);
        for(int i=0;i<SLOTS;i++) {var fluid=template(localRecipe,i);if(!fluid.isEmpty() && held[i]>0)net.createkombinat.safety.ToxicGas.release(level,worldPosition,fluid.copyWithAmount(held[i]));}
        Arrays.fill(held,0);
        FractionatingColumnBlockEntity owner=getControllerBE();if (owner!=null) { owner.inventoryDirty=true;owner.syncNeeded=true; }
        if (released && level instanceof ServerLevel server) server.sendParticles(ParticleTypes.CLOUD,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,12,.3,.3,.3,.02);
    }
    @Override public boolean addToGoggleTooltip(List<Component> text,boolean sneaking) {
        var owner=getControllerBE();if(owner==null){text.add(Component.translatable(KEY+"status.unloaded"));return true;}
        text.add(Component.translatable(KEY+"status."+owner.status));
        text.add(Component.translatable(KEY+"size",owner.width,owner.width,owner.height,owner.requiredHeight()));
        if(owner.airMode())text.add(Component.translatable(KEY+"cooldown",Math.round(owner.columnKelvin),owner.totalStored()));
        text.add(Component.translatable(KEY+"progress",Math.round(owner.progress),owner.cycleTicks()));
        var fraction=DistillationProfile.fraction(owner.activeRecipe);
        int layer=worldPosition.getY()-owner.worldPosition.getY(),inlet=layer==DistillationProfile.feedLayer(owner.height) ? 1 : 0;
        int outlet=owner.airMode() ? DistillationProfile.outlet(layer,owner.height) : fraction==null ? 0 : DistillationProfile.fractionSlot(layer,owner.height,fraction.outputs().size());
        int slot=owner.airMode() && outlet>0 ? DistillationProfile.outletSlot(outlet) : outlet;
        var fluid=template(owner.activeRecipe,slot);
        if(inlet>0 && slot>0 && !fluid.isEmpty())text.add(Component.translatable(KEY+"inout",layer+1,template(owner.activeRecipe,0).getHoverName(),fluid.getHoverName()));
        else if(inlet>0)text.add(Component.translatable(KEY+"inlet",layer+1,template(owner.activeRecipe,0).getHoverName()));
        else if(slot>0 && !fluid.isEmpty())text.add(Component.translatable(KEY+"draw",layer+1,fluid.getHoverName()));
        else text.add(Component.translatable(KEY+"ports"));
        return true;
    }
    @Override protected void write(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.write(tag,lookup,packet);if (controller!=null) tag.putLong("Controller",controller.asLong());
        tag.putInt("Width",width);tag.putInt("Height",height);tag.putFloat("Progress",progress);tag.putInt("Scale",scale);
        tag.putIntArray("Held",held);tag.putDouble("ColumnKelvin",columnKelvin);tag.putDouble("Credit",credit);tag.putDouble("CreditOxygen",creditOxygen);
        tag.putString("LocalRecipe",localRecipe);tag.putString("ActiveRecipe",activeRecipe);
        if (packet) { refreshStocks();tag.putIntArray("Stocks",stocks);tag.putInt("Capacity",capacity());tag.putString("Status",status);tag.putBoolean("Valid",valid);tag.putBoolean("Running",running); }
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.read(tag,lookup,packet);controller=tag.contains("Controller") ? BlockPos.of(tag.getLong("Controller")) : null;
        width=Math.clamp(tag.getInt("Width"),1,3);height=Math.clamp(tag.getInt("Height"),1,DistillationProfile.MAX_HEIGHT);
        float savedProgress=tag.getFloat("Progress");progress=Float.isFinite(savedProgress) ? Math.clamp(savedProgress,0,DistillationProfile.CYCLE_TICKS) : 0;scale=Math.clamp(tag.getInt("Scale"),0,9);
        int[] saved=tag.getIntArray("Held");columnKelvin=tag.contains("ColumnKelvin") ? tag.getDouble("ColumnKelvin") : 293.15;credit=Math.max(0,tag.getDouble("Credit"));creditOxygen=Math.max(0,tag.getDouble("CreditOxygen"));
        localRecipe=tag.contains("LocalRecipe") ? tag.getString("LocalRecipe") : "air";activeRecipe=tag.contains("ActiveRecipe") ? tag.getString("ActiveRecipe") : "air";
        for (int i=0;i<SLOTS;i++) held[i]=i<saved.length ? Math.clamp(saved[i],0,DistillationProfile.BUFFER_PER_BLOCK) : 0;
        if (packet) { int[] values=tag.getIntArray("Stocks");if (values.length==SLOTS) System.arraycopy(values,0,stocks,0,SLOTS);compatibleCapacity=tag.contains("Capacity") ? tag.getInt("Capacity") : width*width*height*DistillationProfile.BUFFER_PER_BLOCK;status=tag.getString("Status");valid=tag.getBoolean("Valid");running=tag.getBoolean("Running");inventoryDirty=false; }
        else { valid=false;geometryDirty=true;inventoryDirty=true;connectivityPending=true; }
    }
    /**
     * The column only separates: its air feed is dry (no water or CO2 to freeze) and already cold, either a gas at or below 120 K,
     * liquid air, or a two-phase stream, as left by the main heat exchanger and the expansion valve. 1000 gas mB of it is one batch.
     */
    public static boolean airFeed(FluidStack stack) {
        if(stack.isEmpty() || !stack.is(CEFluids.AIR_GAS.get()) || !net.createkombinat.thermal.AirImpurities.dry(stack))return false;
        return net.createkombinat.thermal.TwoPhase.is(stack) || FluidForm.LIQUID_AIR.matches(stack) || net.createkombinat.thermal.FluidState.kelvin(stack)<=120;
    }
    /** Dry gaseous air warmer than 120 K, as at start-up: it warms (or slowly cools) the column; products leave at the column's temperature until it is cold. */
    public static boolean cooldownFeed(FluidStack stack) {
        return !stack.isEmpty() && stack.is(CEFluids.AIR_GAS.get()) && net.createkombinat.thermal.AirImpurities.dry(stack) && !net.createkombinat.thermal.TwoPhase.is(stack) && !FluidForm.LIQUID_AIR.matches(stack) && net.createkombinat.thermal.FluidState.kelvin(stack)>120;
    }
    public void setColumnKelvin(double kelvin) { columnKelvin=kelvin;setChanged(); }
    public double columnKelvin() { return columnKelvin; }
    private boolean cooling() { return columnKelvin>COLD_KELVIN; }
    /** Liquid nitrogen held as reflux: at least one mB of it, in a column already cold. */
    private boolean refluxing() { return !cooling() && credit(DistillationProfile.NITROGEN)>=nitrogenRatio(); }
    /** Without reflux the top nozzle passes the held air unseparated, at the column's temperature and pressure. */
    private boolean passing() { return airMode() && !refluxing() && passable()>0; }
    /** Held air beyond the liquid share building up as reflux, which stays in the column. */
    private int passable() { return Math.max(0,stock(DistillationProfile.AIR)-(int)Math.ceil(credit(DistillationProfile.NITROGEN)*DistillationProfile.AIR_BATCH/DistillationProfile.PRODUCT_AMOUNT[DistillationProfile.NITROGEN-1])); }
    private FluidStack passedAir(int amount) { var air=new FluidStack(CEFluids.AIR_GAS.get(),amount);return net.createkombinat.thermal.FluidState.with(air,Math.max(columnKelvin,net.createkombinat.thermal.FluidState.kelvinInPhase(air,0,130000,true)),130000); }
    private static int airRatio() { return net.createkombinat.thermal.PhaseChange.ofLiquid(FluidForm.LIQUID_AIR.stack(1)).ratio(); }
    private static int nitrogenRatio() { return net.createkombinat.thermal.PhaseChange.ofLiquid(FluidForm.LIQUID_NITROGEN.stack(1)).ratio(); }
    /** Cold gaseous product leaving the column at its ~130 kPa. */
    public static FluidStack cold(int slot,int amount) {
        // Saturated vapour: just above each product's boiling point at the column pressure (N2 ~80 K, Ar ~91 K, O2 ~94 K), so it pipes as gas.
        var stack=new FluidStack(DistillationProfile.fluid(slot),amount);
        return net.createkombinat.thermal.FluidState.with(stack,net.createkombinat.thermal.FluidState.kelvinInPhase(stack,0,130000,true),130000);
    }
    /** A product's liquid credit, never more than that product's gas-equivalent still in the column (its own stock plus its share of the unseparated air). */
    private double credit(int index) {
        double share=DistillationProfile.PRODUCT_AMOUNT[index-1]/(double)DistillationProfile.AIR_BATCH;
        return Math.min(index==DistillationProfile.OXYGEN ? creditOxygen : credit,stock(index)+stock(DistillationProfile.AIR)*share);
    }
    /** Liquid air fed splits like the air itself: its nitrogen part can leave as LN2, its oxygen part as LOX (the argon part boils off); the gas nozzles never take the part held as liquid. */
    /** Gas-equivalent of a product held back as liquid: gas draws leave it, so small liquid fractions build up to whole mB. */
    private int liquidReserve(int index) { return airMode() && (index==DistillationProfile.OXYGEN || index==DistillationProfile.NITROGEN) ? (int)Math.min(stock(index),credit(index)) : 0; }
    private int oxygenLiquidGas() { int per=DistillationProfile.gasPerLiquid(DistillationProfile.OXYGEN);return (int)Math.min(stock(DistillationProfile.OXYGEN),credit(DistillationProfile.OXYGEN))/per*per; }
    /** LN2 that may be drawn: the first mB stays in the column as its reflux. */
    private int nitrogenLiquid() { return Math.max(0,(int)Math.min(stock(DistillationProfile.NITROGEN),credit(DistillationProfile.NITROGEN))-nitrogenRatio())/nitrogenRatio(); }
        private class Port implements IFluidHandler {
        private final FractionatingColumnBlockEntity owner;
        private final int slot,generation;
        private final boolean input,output,liquidOnly;
        Port(FractionatingColumnBlockEntity owner,int slot,boolean input,boolean output) { this(owner,slot,input,output,false); }
        /** liquidOnly: an air-mode product port showing only its liquid tank (tank 1 of the two-tank port) as its single tank. */
        Port(FractionatingColumnBlockEntity owner,int slot,boolean input,boolean output,boolean liquidOnly) { this.owner=owner;this.slot=slot;this.input=input;this.output=output;this.liquidOnly=liquidOnly;generation=owner.epoch; }
        private FluidStack liquidRequest(int amount) { return (slot==DistillationProfile.NITROGEN ? FluidForm.LIQUID_NITROGEN : FluidForm.LIQUID_OXYGEN).stack(amount); }
        private boolean live() { return !isRemoved() && getControllerBE()==owner && generation==owner.epoch && owner.ready(); }
        @Override public int getTanks() { return liquidOnly ? 1 : slot<0 ? SLOTS : output && owner.airMode() && (slot==DistillationProfile.NITROGEN || slot==DistillationProfile.OXYGEN) ? 2 : 1; }
        @Override public int getTankCapacity(int tank) { if (liquidOnly) tank=tank==0 ? 1 : -1;return tank<0 || tank>=getTanks() ? 0 : owner.airMode() && tank==1 && slot==DistillationProfile.NITROGEN ? owner.capacity()/nitrogenRatio() : owner.airMode() && tank==1 && slot==DistillationProfile.OXYGEN ? owner.capacity()/DistillationProfile.gasPerLiquid(slot) : owner.capacity(); }
        @Override public FluidStack getFluidInTank(int tank) {
            if (isRemoved() || generation!=owner.epoch || tank<0 || tank>=getTanks()) return FluidStack.EMPTY;
            if (liquidOnly) tank=1;
            if (owner.airMode() && slot==DistillationProfile.NITROGEN && tank==1) {
                int amount=owner.nitrogenLiquid();return amount==0 ? FluidStack.EMPTY : net.createkombinat.thermal.FluidThermal.at(FluidForm.LIQUID_NITROGEN.stack(amount),77.36);
            }
            if (owner.airMode() && slot==DistillationProfile.OXYGEN && tank==1) {
                int amount=owner.oxygenLiquidGas()/DistillationProfile.gasPerLiquid(slot);return amount==0 ? FluidStack.EMPTY : net.createkombinat.thermal.FluidThermal.at(FluidForm.LIQUID_OXYGEN.stack(amount),90.2);
            }
            if (slot==DistillationProfile.NITROGEN && tank==0 && owner.passing()) return owner.passedAir(owner.passable());
            int index=slot<0 ? tank : slot,amount=owner.stock(index);
            // A product held against the liquid credit is liquid; the rest is cold vapour.
            amount-=owner.liquidReserve(index);
            var template=template(owner.activeRecipe,index);
            return amount==0 || template.isEmpty() ? FluidStack.EMPTY : owner.airMode() && index>DistillationProfile.AIR ? cold(index,amount) : template.copyWithAmount(amount);
        }
        private String recipeFor(FluidStack stack) { var fraction=DistillationProfile.fraction(stack);return airFeed(stack) || cooldownFeed(stack) ? "air" : fraction==null ? "" : fraction.id(); }
        @Override public boolean isFluidValid(int tank,FluidStack stack) {
            if(!input || tank!=0 || !live() || slot!=0 || stack.isEmpty() || !net.createkombinat.thermal.FluidThermal.valid(stack))return false;
            String recipe=recipeFor(stack);return !recipe.isEmpty() && owner.height>=DistillationProfile.requiredHeight(recipe) && (recipe.equals(owner.activeRecipe) || owner.totalStored()==0);
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            if (!isFluidValid(0,stack)) {
                if (input && slot==0 && !level.isClientSide() && stack.is(CEFluids.AIR_GAS.get()) && !net.createkombinat.thermal.AirImpurities.dry(stack)) owner.wetOffered=level.getGameTime();
                return 0;
            }
            boolean split=net.createkombinat.thermal.TwoPhase.is(stack),liquid=!split && FluidForm.LIQUID_AIR.matches(stack);
            int per=liquid ? airRatio() : 1,n=Math.min(stack.getAmount(),Math.max(0,owner.capacity()-owner.stock(slot))/per);
            if (n>0 && action.execute() && !level.isClientSide()) {
                owner.adoptRecipe(recipeFor(stack));
                // The feed's temperature mixes into the column (trays and packing count as THERMAL_MASS gas-mB); liquid fed into a warm column just boils off.
                double mass=Math.max(THERMAL_MASS,owner.totalStored());
                owner.columnKelvin=(owner.columnKelvin*mass+net.createkombinat.thermal.FluidState.kelvin(stack)*n*per)/(mass+n*per);
                if (!owner.cooling()) {
                    double fed=n*per*(split ? 1-net.createkombinat.thermal.TwoPhase.share(stack) : liquid ? 1 : 0);
                    owner.credit=owner.credit(DistillationProfile.NITROGEN)+fed*DistillationProfile.PRODUCT_AMOUNT[DistillationProfile.NITROGEN-1]/DistillationProfile.AIR_BATCH;
                    owner.creditOxygen=owner.credit(DistillationProfile.OXYGEN)+fed*DistillationProfile.PRODUCT_AMOUNT[DistillationProfile.OXYGEN-1]/DistillationProfile.AIR_BATCH;
                }
                owner.move(slot,n*per);
            }return n;
        }
        private boolean leaves(FluidStack request) {
            if (!owner.airMode()) return request.is(template(owner.activeRecipe,slot).getFluid());
            if (slot==DistillationProfile.NITROGEN && owner.passing()) return request.is(CEFluids.AIR_GAS.get());
            return request.is(DistillationProfile.fluid(slot)) && !FluidForm.LIQUID_OXYGEN.matches(request) && !FluidForm.LIQUID_NITROGEN.matches(request);
        }
        @Override public FluidStack drain(FluidStack request,FluidAction action) {
            if (!output || !live() || request.isEmpty()) return FluidStack.EMPTY;
            if (liquidOnly && !(slot==DistillationProfile.NITROGEN ? FluidForm.LIQUID_NITROGEN : FluidForm.LIQUID_OXYGEN).matches(request)) return FluidStack.EMPTY;
            if (owner.airMode() && slot==DistillationProfile.NITROGEN && FluidForm.LIQUID_NITROGEN.matches(request))
                return liquid(request.getAmount(),owner.nitrogenLiquid(),nitrogenRatio(),FluidForm.LIQUID_NITROGEN,77.36,action);
            if (owner.airMode() && slot==DistillationProfile.OXYGEN && FluidForm.LIQUID_OXYGEN.matches(request)) {
                int per=DistillationProfile.gasPerLiquid(slot);return liquid(request.getAmount(),owner.oxygenLiquidGas()/per,per,FluidForm.LIQUID_OXYGEN,90.2,action);
            }
            return leaves(request) ? drain(request.getAmount(),action) : FluidStack.EMPTY;
        }
        /** Liquid leaves by debiting the stock and the liquid credit by the same gas-equivalent. */
        private FluidStack liquid(int amount,int available,int per,FluidForm form,double kelvin,FluidAction action) {
            int n=Math.min(amount,available);if (n<=0) return FluidStack.EMPTY;
            if (action.execute() && !level.isClientSide()) {if (slot==DistillationProfile.OXYGEN) owner.creditOxygen=Math.max(0,owner.credit(slot)-n*per);else owner.credit=Math.max(0,owner.credit(slot)-n*per);owner.move(slot,-n*per);}
            return net.createkombinat.thermal.FluidThermal.at(form.stack(n),kelvin);
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            if (!output || !live() || amount<=0) return FluidStack.EMPTY;
            if (liquidOnly) return drain(liquidRequest(amount),action);
            if (slot==DistillationProfile.NITROGEN && owner.passing()) {
                int n=Math.min(amount,owner.passable());
                if (action.execute() && !level.isClientSide()) owner.move(DistillationProfile.AIR,-n);
                return owner.passedAir(n);
            }
            int have=owner.stock(slot)-owner.liquidReserve(slot);
            int n=Math.min(amount,have);if (n<=0) return FluidStack.EMPTY;
            if (action.execute() && !level.isClientSide()) owner.move(slot,-n);
            return owner.airMode() ? cold(slot,n) : template(owner.activeRecipe,slot).copyWithAmount(n);
        }
    }
    /** The column's slots through its all-slot port: the sided ports only show one fraction each, and each reports the whole column as its capacity. */
    private net.createkombinat.control.ProcessMeasurable measured() {
        var all=port(null);var stacks=new java.util.ArrayList<FluidStack>();
        for (int i=0;i<all.getTanks();i++) stacks.add(all.getFluidInTank(i));
        return net.createkombinat.control.ProcessMeasurement.over(stacks,capacity());
    }
    @Override public float getFillLevelRatio() { return measured().getFillLevelRatio(); }
    @Override public float getFluidCompositionRatio(net.minecraft.world.level.material.Fluid fluid) { return measured().getFluidCompositionRatio(fluid); }
    @Override public float getCurrentTemperature() { return measured().getCurrentTemperature(); }
    @Override public float getCurrentPressure() { return measured().getCurrentPressure(); }
}
