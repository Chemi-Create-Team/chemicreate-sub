package net.createplant.block.entity;

import java.util.*;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.*;
import net.createplant.block.CoolerRadiatorBlock;
import net.createplant.block.CoolingFanShroudBlock;
import net.createplant.registry.CEProcessBlocks;
import net.createplant.thermal.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** One controller per contiguous bank of complete 3x3x4 fin-fan cells. */
public class RadiatorBlockEntity extends KineticBlockEntity {
    /** Four eight-cell banks reject the latent-heat share of the 765 MW rating with headroom for control transients. */
    public static final int CONDENSER_FLOW=4000, CONDENSER_BUFFER=32000;
    /** Heat the fans take from each mB: one level of water, 1 g x 4.18 J/g/K x 68.75 K. */
    public static final double JOULES_PER_MB=287;

    public static final int SUMP_CAPACITY=32000;

    /** What one pass of the fans does to a stream. */
    public record Cooling(HeatContent.Shift shift,int level) {
        public double sprayWaterFor(int inputMb) { return Math.max(0,-shift.joules())*inputMb/(1000*Concentration.JOULES_PER_MB); }
    }

    /**
     * Each mB handed to the fans loses at least the heat that takes water down one level, and enough to reach the next level down
     * when that is more (steam must be able to condense); it never ends below room temperature. Season changes the flow, not this.
     */
    public static Cooling cooling(FluidStack fluid,double kelvin) {
        return cooling(fluid,kelvin,TwoPhase.is(fluid) ? TwoPhase.share(fluid) : FluidState.gas(fluid) ? 1 : 0);
    }
    private static Cooling cooling(FluidStack fluid,double kelvin,double quality) {
        double ambient=FluidState.kelvin(FluidState.AMBIENT);
        var sample=fluid.copyWithAmount(1000);
        int own=FluidState.temperature(fluid);
        double toNext=own==0 ? 0 : Math.max(0,kelvin-FluidState.kelvin(own-1))*HeatContent.capacity(sample)
            +(FluidState.gas(sample)!=FluidState.gas(sample,own-1,FluidState.pressure(sample)) ? HeatContent.latent(sample) : 0);
        var cooled=HeatContent.shift(sample,kelvin,quality,-Math.max(JOULES_PER_MB*1000,toNext),ambient);
        int target=kelvin>ambient+.5 ? FluidState.levelFor(fluid,cooled.kelvin(),FluidState.pressure(fluid),cooled.gas()) : own;
        return new Cooling(cooled,target);
    }
    private final ThermalFluidTank input=new ThermalFluidTank(CONDENSER_BUFFER,s->changed()),output=new ThermalFluidTank(CONDENSER_BUFFER,s->changed());
    private BlockPos controller;
    private List<BlockPos> fans=List.of();
    private int clock,flow,displayedCells,inletEnd=-1,portEpoch,portEnd=-1;
    private Direction pipeDirection;
    private float fanRpm;
    private int sprayWater,lastSyncedWater,coolingCredit;
    private double evaporationCarry;
    private boolean spraying;
    public RadiatorBlockEntity(BlockPos pos,BlockState state) { super(CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(),pos,state);setLazyTickRate(40); }
    private void changed() { setChanged(); }
    public double gasPressure(boolean entering){
        var root=owner();return root==null ? 1e5 : net.createplant.transport.FluidHazards.of((entering ? root.input : root.output).getFluid()).bar()*1e5;
    }
    public boolean isInlet(){var master=owner();return master!=null && master.inletEnd==portEnd;}
    public List<BlockPos> ruptureParts(){var result=new ArrayList<BlockPos>();for(var fan:fans)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<4;y++){var p=fan.offset(x,y-3,z);if(level.hasChunkAt(p))result.add(p);}if(result.isEmpty())result.add(worldPosition);input.setFluid(FluidStack.EMPTY);output.setFluid(FluidStack.EMPTY);sprayWater=0;evaporationCarry=0;spraying=false;return result;}
    @Override public void addBehaviours(List<BlockEntityBehaviour> list) {

    }
    public RadiatorBlockEntity owner() {
        if (isRemoved() || controller==null || level==null || !level.hasChunkAt(controller)) return null;
        return level.getBlockEntity(controller) instanceof RadiatorBlockEntity be && !be.isRemoved() ? be : null;
    }
    public void partChanged(BlockPos pos) {
        var master=owner();if(master==null || !level.hasChunkAt(pos)) return;
        var state=level.getBlockState(pos);
        if(state.is(CEProcessBlocks.COOLER_RADIATOR.get()) || state.is(CEProcessBlocks.COOLING_FAN.get()) || state.is(CEProcessBlocks.COOLING_FAN_SHROUD.get())) return;
        if(master.containsPart(pos)) master.clearBank();
    }
    private boolean containsPart(BlockPos pos) {
        for(var fan:fans) if(Math.abs(pos.getX()-fan.getX())<=1 && Math.abs(pos.getZ()-fan.getZ())<=1
            && pos.getY()<=fan.getY() && pos.getY()>=fan.getY()-3) return true;
        return false;
    }
    private void releasePart() {
        var state=getBlockState();
        var loose=state.getBlock().defaultBlockState().setValue(CoolerRadiatorBlock.FACING,state.getValue(CoolerRadiatorBlock.FACING));
        if(controller==null && portEnd==-1 && state==loose) return;
        controller=null;portEnd=-1;
        KineticBlockEntity.switchToBlockState(level,worldPosition,loose);
        level.invalidateCapabilities(worldPosition);
        setChanged();sendData();
    }
    private void clearBank() {
        var old=fans;
        fans=List.of();flow=0;fanRpm=0;spraying=false;portEpoch++;
        for(var fan:old) for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) for(int y=1;y<=3;y++) {
            var at=fan.offset(x,-y,z);
            if(level.hasChunkAt(at) && level.getBlockEntity(at) instanceof RadiatorBlockEntity part
                && worldPosition.equals(part.controller)) part.releasePart();
        }
        if(!old.isEmpty() && pipeDirection!=null) {
            notifyEnd(old.getFirst(),pipeDirection.getOpposite());
            notifyEnd(old.getLast(),pipeDirection);
        }
        setChanged();sendData();
    }
    private void notifyEnd(BlockPos fan,Direction end) {
        for(int y=2;y<=3;y++) {
            var pos=fan.below(y).relative(end);
            if(!level.hasChunkAt(pos))continue;
            level.invalidateCapabilities(pos);
            var state=level.getBlockState(pos);
            state.updateNeighbourShapes(level,pos,Block.UPDATE_ALL);
        }
    }
    private boolean holdsStock() {return sprayWater>0 || !input.isEmpty() || !output.isEmpty();}
    private boolean cell(BlockPos fan) {
        if (!level.hasChunkAt(fan) || !level.getBlockState(fan).is(CEProcessBlocks.COOLING_FAN.get())) return false;
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) for(int y=0;y<=3;y++) {
            var at=fan.offset(x,y-3,z);if (!level.hasChunkAt(at)) return false;
            if (!level.getBlockState(at).is(y<3 ? CEProcessBlocks.COOLER_RADIATOR.get() : x==0 && z==0 ? CEProcessBlocks.COOLING_FAN.get() : CEProcessBlocks.COOLING_FAN_SHROUD.get())) return false;
        }
        return true;
    }
    @Override public void lazyTick() {
        super.lazyTick();if(level.isClientSide) return;
        var owner=owner();if(owner!=null && owner!=this && owner.containsPart(worldPosition)) return;
        BlockPos center=null;
        for(int x=-1;x<=1 && center==null;x++) for(int z=-1;z<=1 && center==null;z++) for(int y=1;y<=3;y++) {
            var candidate=worldPosition.offset(x,y,z);if(cell(candidate)) {center=candidate;break;}
        }
        if(center==null) {if(!fans.isEmpty())clearBank();releasePart();return;}
        Direction along=level.getBlockState(center.below(3)).getValue(CoolerRadiatorBlock.FACING);
        if(cell(center.east(3)) || cell(center.west(3))) along=Direction.WEST;
        else if(cell(center.north(3)) || cell(center.south(3))) along=Direction.NORTH;
        for(int n=0;n<7 && cell(center.relative(along.getOpposite(),3));n++) center=center.relative(along.getOpposite(),3);
        var bank=new ArrayList<BlockPos>();
        for(int n=0;n<8;n++) {var fan=center.relative(along,n*3);if(!cell(fan)) break;
            bank.add(fan);}
        if(bank.isEmpty()) return;
        BlockPos root=center.below(3);
        RadiatorBlockEntity occupied=null;
        for(var fan:bank) if(level.getBlockEntity(fan.below(3)) instanceof RadiatorBlockEntity previous
                && previous.holdsStock()) {
            if(occupied!=null && occupied!=previous) return;
            occupied=previous;root=previous.getBlockPos();
        }
        if(!root.equals(worldPosition) && holdsStock()) return;
        if(level.getBlockEntity(root) instanceof RadiatorBlockEntity master) {
            boolean bankChanged=!bank.equals(master.fans) || master.pipeDirection!=along;
            var oldFans=master.fans;var oldDirection=master.pipeDirection;
            Direction serviceEnd=along.getOpposite();
            BlockPos serviceDoor=bank.getFirst().below(2).relative(serviceEnd).relative(along.getClockWise());
            master.pipeDirection=along;
            if (bankChanged) master.portEpoch++;
            controller=root;master.controller=root;master.fans=List.copyOf(bank);
            for(var fan:bank) for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) for(int y=0;y<3;y++) {
                var at=fan.offset(x,y-3,z);if(!(level.getBlockEntity(at) instanceof RadiatorBlockEntity part)) continue;
                boolean moved=!root.equals(part.controller);part.controller=root;
                var state=part.getBlockState();boolean first=fan.equals(bank.getFirst()) && x==-along.getStepX() && z==-along.getStepZ() && y<=1;
                boolean last=fan.equals(bank.getLast()) && x==along.getStepX() && z==along.getStepZ() && y<=1;
                part.portEnd=first ? 0 : last ? 1 : -1;
                boolean door=at.equals(serviceDoor);
                boolean window=y==1 && (along.getAxis()==Direction.Axis.Z ? x!=0 && z==0 : z!=0 && x==0);
                var panel=window ? CoolerRadiatorBlock.Panel.WINDOW : CoolerRadiatorBlock.Panel.NONE;
                if(door) panel=state.getValue(CoolerRadiatorBlock.PANEL)==CoolerRadiatorBlock.Panel.OPEN && state.getValue(CoolerRadiatorBlock.FACING)==serviceEnd
                    ? CoolerRadiatorBlock.Panel.OPEN : CoolerRadiatorBlock.Panel.CLOSED;
                var next=state.setValue(CoolerRadiatorBlock.PORT,first || last).setValue(CoolerRadiatorBlock.SECTION,CoolerRadiatorBlock.Section.values()[y+1]).setValue(CoolerRadiatorBlock.FACING,first || door ? serviceEnd : along).setValue(CoolerRadiatorBlock.DRIVE,x==0 && z==0).setValue(CoolerRadiatorBlock.OUTLET,y==0).setValue(CoolerRadiatorBlock.PANEL,panel);
                if(next!=state) KineticBlockEntity.switchToBlockState(level,at,next);
                if(moved || next!=state || bankChanged) {part.setChanged();level.invalidateCapabilities(at);part.sendData();}
            }
            if(bankChanged) {
                for(var fan:bank) for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
                    if(x==0 && z==0)continue;
                    var at=fan.offset(x,0,z);var state=level.getBlockState(at);
                    var around=CoolingFanShroudBlock.around(state,-x,-z);
                    if(around!=state)level.setBlock(at,around,Block.UPDATE_CLIENTS);
                }
                if(!oldFans.isEmpty() && oldDirection!=null) {
                    master.notifyEnd(oldFans.getFirst(),oldDirection.getOpposite());
                    master.notifyEnd(oldFans.getLast(),oldDirection);
                }
                master.notifyEnd(bank.getFirst(),along.getOpposite());
                master.notifyEnd(bank.getLast(),along);
                master.sendData();
            }
        }
    }

    public int fanCount() { return level!=null && level.isClientSide ? displayedCells : fans.size(); }
    public int actualFlow() { return flow; }
    public float fanRpm() { return fanRpm; }
    public int sprayWaterAmount() { return sprayWater; }
    public int sprayWaterCapacity() { return SUMP_CAPACITY; }
    public boolean spraying() { return spraying; }

    @Override public void tick() {
        super.tick();if(level.isClientSide || ++clock%5!=0 || owner()!=this)return;
        int previousFlow=flow;float previousRpm=fanRpm;boolean wasSpraying=spraying;
        fanRpm=0;flow=0;
        for(var pos:fans)if(level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof CoolingFanBlockEntity fan)fanRpm+=Math.abs(fan.getSpeed());
        spraying=fanRpm>0 && sprayWater>0;
        try{
            if(fans.isEmpty() || clock%40==0 && fans.stream().anyMatch(f->!cell(f))){
                clearBank();controller=null;ProductionMonitor.limitedBy(this, "structure");return;
            }
            var fluid=input.getFluid();
            if(fluid.isEmpty()) { coolingCredit=0;ProductionMonitor.limitedBy(this,"feed");return; }
            double season=SeasonalThermal.cooling(level);
            int maxRpm=com.simibubi.create.infrastructure.config.AllConfigs.server().kinetics.maxRotationSpeed.get();
            int maximum=Math.max(1,(int)(100d*fans.size()*maxRpm/64*season));
            ProductionMonitor.plan(this,maximum*4d,0,0);
            if(fanRpm<=0){coolingCredit=0;ProductionMonitor.limitedBy(this,"speed");return;}
            if(sprayWater<=0){coolingCredit=0;ProductionMonitor.limitedBy(this,"water");return;}
            var pass=cooling(fluid,input.kelvin(),input.heat().quality(fluid));
            var cooled=pass.shift();
            var change=PhaseChange.transfer(fluid,pass.level(),FluidState.pressure(fluid));
            int capacity=Math.max(1,(int)(100*fanRpm/64*season));
            coolingCredit=(int)Math.min((long)capacity+change.consumed()-1,(long)coolingCredit+capacity);
            int feed=change.batches(Math.min(coolingCredit,input.getFluidAmount()));
            double perBatch=pass.sprayWaterFor(change.consumed())*Concentration.JOULES_PER_MB;
            double available=sprayWater*Concentration.JOULES_PER_MB-evaporationCarry;
            int wetted=perBatch>0 ? Math.min(feed,(int)Math.floor(available/perBatch)) : feed;
            int batches=change.fitting(wetted,output,cooled.kelvin(),cooled.quality());
            ProductionMonitor.limitedBy(this,batches<wetted ? "output" : wetted<feed ? "water" : input.getFluidAmount()<capacity ? "feed" : capacity<maximum ? "speed" : "rated");
            if(batches<=0)return;
            int produced=output.fillAt(change.output(batches),cooled.kelvin(),cooled.quality(),IFluidHandler.FluidAction.EXECUTE);
            flow=change.consumed()*batches;
            input.drain(flow,IFluidHandler.FluidAction.EXECUTE);
            evaporationCarry+=batches*perBatch;
            int evaporated=Math.min(sprayWater,(int)(evaporationCarry/Concentration.JOULES_PER_MB));
            sprayWater-=evaporated;
            evaporationCarry-=evaporated*Concentration.JOULES_PER_MB;
            spraying=sprayWater>0;
            ProductionMonitor.produced(this,produced,0,0);
            coolingCredit-=flow;
            setChanged();
        }finally{
            if(previousRpm!=fanRpm || previousFlow>0 && flow==0 || wasSpraying!=spraying || (sprayWater==0)!=(lastSyncedWater==0)
                || clock%20==0 && (flow>0 || sprayWater!=lastSyncedWater)) {
                lastSyncedWater=sprayWater;sendData();
            }
        }
    }
    public IFluidHandler port(Direction side) {
        var master=owner();if(master==null) return null;
        if (master.pipeDirection==null || master.fanCount()==0) return null;
        int end=portEnd;
        Direction outward=getBlockState().getValue(CoolerRadiatorBlock.FACING);
        if (side!=null && (end<0 || !getBlockState().getValue(CoolerRadiatorBlock.PORT) || side!=outward)) return null;
        int epoch=master.portEpoch;
        boolean makeup=side!=null && getBlockState().getValue(CoolerRadiatorBlock.SECTION)==CoolerRadiatorBlock.Section.BOTTOM;
        return new IFluidHandler() {
            private boolean live() {return owner()==master && master.fanCount()>0 && master.portEpoch==epoch && (side==null || portEnd==end && getBlockState().getValue(CoolerRadiatorBlock.PORT) && getBlockState().getValue(CoolerRadiatorBlock.FACING)==outward);}
            @Override public int getTanks(){return makeup ? 1 : 2;}
            @Override public FluidStack getFluidInTank(int i){if(makeup)return i==0 && live() && master.sprayWater>0 ? new FluidStack(Fluids.WATER,master.sprayWater) : FluidStack.EMPTY;return i<0 || i>1 || !live() ? FluidStack.EMPTY : (i==0 ? master.input : master.output).getFluid().copy();}
            @Override public int getTankCapacity(int i){if(makeup)return i==0 ? SUMP_CAPACITY : 0;return i<0 || i>1 ? 0 : (i==0 ? master.input : master.output).getCapacity();}
            private boolean accepts(){return side!=null && live() && (master.inletEnd==end || master.input.isEmpty() && master.output.isEmpty() || master.inletEnd<0);}
            @Override public boolean isFluidValid(int i,FluidStack s){return i==0 && !s.isEmpty() && (makeup ? live() && FluidState.liquidWater(s) && !TwoPhase.is(s) : accepts());}
            @Override public int fill(FluidStack s,FluidAction a){
                if(!isFluidValid(0,s)) return 0;
                if(makeup) {
                    int n=Math.min(SUMP_CAPACITY-master.sprayWater,s.getAmount());
                    if(n>0 && a.execute()) {master.sprayWater+=n;master.setChanged();}
                    return n;
                }
                int n=master.input.fill(s,a);
                if(n>0 && a.execute() && master.inletEnd!=end) {master.inletEnd=end;master.setChanged();}
                return n;
            }
            @Override public FluidStack drain(int n,FluidAction a){return !makeup && side!=null && live() && master.inletEnd>=0 && end!=master.inletEnd ? master.output.drain(n,a) : FluidStack.EMPTY;}
            @Override public FluidStack drain(FluidStack s,FluidAction a){return !makeup && side!=null && live() && master.inletEnd>=0 && end!=master.inletEnd ? master.output.drain(s,a) : FluidStack.EMPTY;}
        };
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(),(be,side)->{
            var port=be.port(side);
            return side!=null && be.getBlockState().getValue(CoolerRadiatorBlock.SECTION)==CoolerRadiatorBlock.Section.BOTTOM
                ? port : net.createplant.mixture.GasMixturePort.both(port,be.owner());
        });
    }
    @Override public boolean addToGoggleTooltip(List<Component> lines,boolean shift) {
        var root=owner();if(root==null || root.fanCount()==0){lines.add(Component.translatable("radiator.create_refinery_n_reactors.incomplete"));return true;}
        lines.add(Component.translatable("grade.create_refinery_n_reactors.radiator",root.fanCount(),root.flow/5d));
        lines.add(Component.translatable("radiator.create_refinery_n_reactors.sump",root.sprayWater,SUMP_CAPACITY));
        if(root.sprayWater==0)lines.add(Component.translatable("radiator.create_refinery_n_reactors.dry"));
        if(!root.input.isEmpty())lines.add(FluidThermal.readout(root.input.getFluid()));if(!root.output.isEmpty())lines.add(FluidThermal.readout(root.output.getFluid()));return true;
    }
    @Override protected void write(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.write(tag,lookup,packet);if(controller!=null)tag.putLong("Controller",controller.asLong());
        tag.putInt("InletEnd",inletEnd);tag.putInt("PortEnd",portEnd);
        if(pipeDirection!=null) tag.putString("PipeDirection",pipeDirection.getName());
        tag.put("In",input.writeToNBT(lookup,new CompoundTag()));tag.put("Out",output.writeToNBT(lookup,new CompoundTag()));
        tag.putInt("FanCells",fans.size());tag.putInt("Flow",flow);
        tag.putInt("SprayWater",sprayWater);
        if(packet) {tag.putFloat("FanRpm",fanRpm);tag.putBoolean("Spraying",spraying);}
        else tag.putDouble("EvaporationCarry",evaporationCarry);
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.read(tag,lookup,packet);if(!packet){portEpoch++;if(level!=null)for(var fan:fans)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<3;y++)level.invalidateCapabilities(fan.offset(x,y-3,z));}controller=tag.contains("Controller") ? BlockPos.of(tag.getLong("Controller")) : null;
        pipeDirection=Direction.byName(tag.getString("PipeDirection"));portEnd=tag.contains("PortEnd") ? tag.getInt("PortEnd") : -1;
        inletEnd=tag.contains("InletEnd") ? tag.getInt("InletEnd") : -1;
        input.readFromNBT(lookup,tag.getCompound("In"));output.readFromNBT(lookup,tag.getCompound("Out"));
        displayedCells=Math.clamp(tag.getInt("FanCells"),0,8);flow=tag.getInt("Flow");
        sprayWater=Math.clamp(tag.getInt("SprayWater"),0,SUMP_CAPACITY);spraying=packet && tag.getBoolean("Spraying");
        if(!packet) {
            double carry=tag.getDouble("EvaporationCarry");
            evaporationCarry=sprayWater>0 && Double.isFinite(carry) ? Math.clamp(carry,0,Math.nextDown(Concentration.JOULES_PER_MB)) : 0;
        }
        float rpm=tag.getFloat("FanRpm");fanRpm=packet && Float.isFinite(rpm) ? Math.clamp(rpm,0,4096) : 0;
    }
}
