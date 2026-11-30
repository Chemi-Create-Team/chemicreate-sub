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

/** The bottom centre of each complete 3×3×4 wet tower owns its process stream, sump and fan. */
public class RadiatorBlockEntity extends KineticBlockEntity {
    /** Reference condenser flow and buffer size. Each cell owns separate inlet and outlet buffers. */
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
    private boolean formed,savedClaim;
    private int clock,flow,portEpoch;
    private Direction legacyFront;
    private float fanRpm;
    private int sprayWater,lastSyncedWater,coolingCredit;
    private double evaporationCarry;
    private boolean spraying;
    private static final int PROCESS_INTERVAL = 5;
    private static java.util.function.Consumer<RadiatorBlockEntity> openSprayClientTick;

    public static void setOpenSprayClientTick(java.util.function.Consumer<RadiatorBlockEntity> tick) {
        openSprayClientTick = tick;
    }

    /** Process fluid actually cooled in the last sample, in mB per game tick. */
    public float openSprayFlowMbPerTick() {
        return formed && worldPosition.equals(controller) && spraying && getBlockState().is(CEProcessBlocks.OPEN_COOLING_RADIATOR.get())
            ? (float) flow / PROCESS_INTERVAL : 0;
    }
    public RadiatorBlockEntity(BlockPos pos,BlockState state) { super(CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(),pos,state);setLazyTickRate(40); }
    private void changed() { setChanged(); }
    public double gasPressure(boolean entering){
        var root=owner();return root==null ? 1e5 : net.createplant.transport.FluidHazards.of((entering ? root.input : root.output).getFluid()).bar()*1e5;
    }
    public boolean isInlet() {
        var state=getBlockState();
        return owner()!=null && state.getValue(CoolerRadiatorBlock.PORT) && state.getValue(CoolerRadiatorBlock.SECTION)==CoolerRadiatorBlock.Section.TOP;
    }
    public List<BlockPos> ruptureParts() {
        var root=owner();
        if (root!=this) return root==null ? List.of(worldPosition) : root.ruptureParts();
        var parts=new ArrayList<BlockPos>(36);
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) for (int y=0;y<4;y++) {
            var pos=worldPosition.offset(x,y,z);
            if (level.hasChunkAt(pos)) parts.add(pos);
        }
        input.setFluid(FluidStack.EMPTY);
        output.setFluid(FluidStack.EMPTY);
        sprayWater=0;
        evaporationCarry=0;
        spraying=false;
        return parts;
    }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    public RadiatorBlockEntity owner() {
        if (isRemoved() || controller==null || level==null || !level.hasChunkAt(controller)) return null;
        if (level.getBlockEntity(controller) instanceof RadiatorBlockEntity root && !root.isRemoved()
            && root.formed && root.containsPart(worldPosition) && root.getBlockState().is(getBlockState().getBlock())) return root;
        return null;
    }

    private boolean containsPart(BlockPos pos) {
        int y=pos.getY()-worldPosition.getY();
        return y>=0 && y<=3 && Math.abs(pos.getX()-worldPosition.getX())<=1 && Math.abs(pos.getZ()-worldPosition.getZ())<=1;
    }
    private boolean chunksLoaded(BlockPos base) {
        return level.hasChunkAt(base.offset(-1,0,-1)) && level.hasChunkAt(base.offset(1,0,-1))
            && level.hasChunkAt(base.offset(-1,0,1)) && level.hasChunkAt(base.offset(1,0,1));
    }
    private Block expectedPart(BlockPos base,BlockPos pos) {
        if (pos.getY()<base.getY()+3) return getBlockState().getBlock();
        return pos.getX()==base.getX() && pos.getZ()==base.getZ()
            ? CEProcessBlocks.COOLING_FAN.get() : CEProcessBlocks.COOLING_FAN_SHROUD.get();
    }
    public void partChanged(BlockPos pos) {
        var root=owner();
        if (root!=null && root.containsPart(pos) && level.hasChunkAt(pos)
            && !level.getBlockState(pos).is(root.expectedPart(root.worldPosition,pos))) root.clearCell();
    }
    private boolean cell(BlockPos fan) {
        if (!level.hasChunkAt(fan) || !level.getBlockState(fan).is(CEProcessBlocks.COOLING_FAN.get())) return false;
        BlockPos base=fan.below(3);
        if (!chunksLoaded(base)) return false;
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) for (int y=0;y<4;y++) {
            var pos=base.offset(x,y,z);
            if (!level.getBlockState(pos).is(expectedPart(base,pos))) return false;
        }
        return true;
    }
    private boolean canClaim(BlockPos base) {
        // Adjacent 3×3 footprints may touch, but cannot both occupy the same shroud or tube block.
        // A saved member's local owner also has priority while validating after a chunk reload.
        for (var pos:BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,0,1))) {
            if (!(level.getBlockEntity(pos) instanceof RadiatorBlockEntity part)) return false;
            var claimant=part.controller;
            if (claimant==null || claimant.equals(base) || claimant.getY()!=base.getY()
                || Math.abs(pos.getX()-claimant.getX())>1 || Math.abs(pos.getZ()-claimant.getZ())>1) continue;
            if (!level.hasChunkAt(claimant)) return false;
            if (level.getBlockEntity(claimant) instanceof RadiatorBlockEntity other
                && (other.formed || other.savedClaim && (!chunksLoaded(claimant) || other.cell(claimant.above(3))))) return false;
        }
        return true;
    }
    private void releasePart() {
        var state=getBlockState();
        var loose=state.getBlock().defaultBlockState().setValue(CoolerRadiatorBlock.FACING,state.getValue(CoolerRadiatorBlock.FACING));
        if (controller==null && state==loose) return;
        controller=null;
        savedClaim=false;
        legacyFront=null;
        KineticBlockEntity.switchToBlockState(level,worldPosition,loose);
        level.invalidateCapabilities(worldPosition);
        if (state.getValue(CoolerRadiatorBlock.PORT)) loose.updateNeighbourShapes(level,worldPosition,Block.UPDATE_ALL);
        setChanged();
        sendData();
    }
    private void clearCell() {
        formed=false;
        savedClaim=false;
        flow=0;
        fanRpm=0;
        spraying=false;
        portEpoch++;
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) for (int y=0;y<3;y++) {
            var pos=worldPosition.offset(x,y,z);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof RadiatorBlockEntity part
                && worldPosition.equals(part.controller)) part.releasePart();
        }
        setChanged();
        sendData();
    }

    @Override public void lazyTick() {
        super.lazyTick();
        if (level.isClientSide) return;
        var root=owner();
        if (root!=null) {
            if (root!=this || !chunksLoaded(worldPosition)) return;
            if (!cell(worldPosition.above(3))) clearCell();
            return;
        }
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) for (int y=1;y<=3;y++) {
            var fan=worldPosition.offset(x,y,z);
            if (cell(fan) && canClaim(fan.below(3)) && level.getBlockEntity(fan.below(3)) instanceof RadiatorBlockEntity master) {
                master.formCell();
                return;
            }
        }
        // A saved part may be on the loaded side of a chunk boundary. Keep its link until the other half loads.
        if (controller==null || level.hasChunkAt(controller) && chunksLoaded(controller)) releasePart();
    }

    private void formCell() {
        var front=legacyFront!=null ? legacyFront : getBlockState().getValue(CoolerRadiatorBlock.FACING);
        legacyFront=null;
        formed=true;
        savedClaim=true;
        portEpoch++;
        boolean open=getBlockState().is(CEProcessBlocks.OPEN_COOLING_RADIATOR.get());
        List<BlockPos> connections=new ArrayList<>(3);
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            for (int y=0;y<3;y++) {
                var pos=worldPosition.offset(x,y,z);
                if (!(level.getBlockEntity(pos) instanceof RadiatorBlockEntity part)) continue;
                var state=part.getBlockState();
                boolean frontFace=x==front.getStepX() && z==front.getStepZ();
                boolean outlet=y==0 && x==-front.getStepX() && z==-front.getStepZ();
                boolean port=frontFace && (y==0 && !open || y==2) || outlet;
                part.controller=worldPosition;
                var next=state.setValue(CoolerRadiatorBlock.SECTION,CoolerRadiatorBlock.Section.values()[y+1])
                    .setValue(CoolerRadiatorBlock.FACING,outlet ? front.getOpposite() : front)
                    .setValue(CoolerRadiatorBlock.DRIVE,x==0 && z==0)
                    .setValue(CoolerRadiatorBlock.CELL_X,x+1).setValue(CoolerRadiatorBlock.CELL_Z,z+1)
                    .setValue(CoolerRadiatorBlock.PORT,port).setValue(CoolerRadiatorBlock.OUTLET,outlet);
                if (next!=state) KineticBlockEntity.switchToBlockState(level,pos,next);
                level.invalidateCapabilities(pos);
                if (port || state.getValue(CoolerRadiatorBlock.PORT)) connections.add(pos);
                part.setChanged();
                part.sendData();
            }
            if (x!=0 || z!=0) {
                var pos=worldPosition.offset(x,3,z);
                var state=level.getBlockState(pos);
                var around=CoolingFanShroudBlock.around(state,-x,-z);
                if (state!=around) level.setBlock(pos,around,Block.UPDATE_CLIENTS);
            }
        }
        for (var pos:connections) level.getBlockState(pos).updateNeighbourShapes(level,pos,Block.UPDATE_ALL);
    }

    public int fanCount() { return formed ? 1 : 0; }
    public int actualFlow() { return flow; }
    public float fanRpm() { return fanRpm; }
    public int sprayWaterAmount() { return sprayWater; }
    public int sprayWaterCapacity() { return SUMP_CAPACITY; }
    /** The open tower sprays its own process water: no make-up port, no sump. */
    public boolean isOpen() { return getBlockState().is(CEProcessBlocks.OPEN_COOLING_RADIATOR.get()); }
    public boolean spraying() { return spraying; }

    @Override public void tick() {
        super.tick();
        if (level.isClientSide) {
            if (flow > 0 && openSprayClientTick != null && openSprayFlowMbPerTick() > 0) openSprayClientTick.accept(this);
            return;
        }
        if (++clock % PROCESS_INTERVAL != 0 || owner() != this || !chunksLoaded(worldPosition)) return;
        int previousFlow=flow;float previousRpm=fanRpm;boolean wasSpraying=spraying;
        fanRpm=0;flow=0;
        if (level.getBlockEntity(worldPosition.above(3)) instanceof CoolingFanBlockEntity fan) fanRpm=Math.abs(fan.getSpeed());
        boolean open=isOpen();
        spraying=open ? fanRpm>0 && !input.isEmpty() : fanRpm>0 && sprayWater>0;
        try{
            var fluid=input.getFluid();
            if(open && !fluid.isEmpty() && !(FluidState.liquidWater(fluid) && !TwoPhase.is(fluid))) { coolingCredit=0;spraying=false;ProductionMonitor.limitedBy(this,"feed");return; }
            if(fluid.isEmpty()) { coolingCredit=0;ProductionMonitor.limitedBy(this,"feed");return; }
            double season=SeasonalThermal.cooling(level);
            int maxRpm=com.simibubi.create.infrastructure.config.AllConfigs.server().kinetics.maxRotationSpeed.get();
            int maximum=Math.max(1,(int)(100d*maxRpm/64*season));
            ProductionMonitor.plan(this,maximum*4d,0,0);
            if(fanRpm<=0){coolingCredit=0;ProductionMonitor.limitedBy(this,"speed");return;}
            if(!open && sprayWater<=0){coolingCredit=0;ProductionMonitor.limitedBy(this,"water");return;}
            var pass=cooling(fluid,input.kelvin(),input.heat().quality(fluid));
            var cooled=pass.shift();
            var change=PhaseChange.transfer(fluid,pass.level(),FluidState.pressure(fluid));
            int capacity=Math.max(1,(int)(100*fanRpm/64*season));
            coolingCredit=(int)Math.min((long)capacity+change.consumed()-1,(long)coolingCredit+capacity);
            int feed=change.batches(Math.min(coolingCredit,input.getFluidAmount()));
            double perBatch=pass.sprayWaterFor(change.consumed())*Concentration.JOULES_PER_MB;
            double available=sprayWater*Concentration.JOULES_PER_MB-evaporationCarry;
            int wetted=perBatch>0 ? Math.min(feed,(int)Math.floor(available/perBatch)) : feed;
            if(open) {
                // Evaporation comes out of the process water itself: each batch needs its flow plus its share of loss.
                double loss=perBatch/Concentration.JOULES_PER_MB;
                wetted=Math.min(feed,(int)Math.floor((input.getFluidAmount()-evaporationCarry/Concentration.JOULES_PER_MB)/(change.consumed()+loss)));
            }
            int batches=change.fitting(wetted,output,cooled.kelvin(),cooled.quality());
            ProductionMonitor.limitedBy(this,batches<wetted ? "output" : wetted<feed ? "water" : input.getFluidAmount()<capacity ? "feed" : capacity<maximum ? "speed" : "rated");
            if(batches<=0)return;
            int produced=output.fillAt(change.output(batches),cooled.kelvin(),cooled.quality(),IFluidHandler.FluidAction.EXECUTE);
            flow=change.consumed()*batches;
            input.drain(flow,IFluidHandler.FluidAction.EXECUTE);
            evaporationCarry+=batches*perBatch;
            if(open) {
                int evaporated=Math.min(input.getFluidAmount(),(int)(evaporationCarry/Concentration.JOULES_PER_MB));
                input.drain(evaporated,IFluidHandler.FluidAction.EXECUTE);
                evaporationCarry-=evaporated*Concentration.JOULES_PER_MB;
            } else {
                int evaporated=Math.min(sprayWater,(int)(evaporationCarry/Concentration.JOULES_PER_MB));
                sprayWater-=evaporated;
                evaporationCarry-=evaporated*Concentration.JOULES_PER_MB;
                spraying=sprayWater>0;
            }
            ProductionMonitor.produced(this,produced,0,0);
            coolingCredit-=flow;
            setChanged();
        }finally{
            if(previousRpm!=fanRpm || (previousFlow==0)!=(flow==0) || wasSpraying!=spraying || (sprayWater==0)!=(lastSyncedWater==0)
                || clock%20==0 && (flow>0 || sprayWater!=lastSyncedWater)) {
                lastSyncedWater=sprayWater;sendData();
            }
        }
    }
    public IFluidHandler port(Direction side) {
        var root=owner();
        if (root==null) return null;
        var state=getBlockState();
        if (side!=null && (!state.getValue(CoolerRadiatorBlock.PORT) || side!=state.getValue(CoolerRadiatorBlock.FACING))) return null;
        boolean outlet=side!=null && state.getValue(CoolerRadiatorBlock.OUTLET);
        boolean open=root.isOpen();
        boolean makeup=side!=null && !outlet && !open && state.getValue(CoolerRadiatorBlock.SECTION)==CoolerRadiatorBlock.Section.BOTTOM;
        boolean inlet=side!=null && !outlet && !makeup;
        int epoch=root.portEpoch;
        return new IFluidHandler() {
            private boolean live() { return root.portEpoch==epoch && owner()==root && getBlockState()==state; }
            @Override public int getTanks() { return makeup ? 1 : 2; }
            @Override public FluidStack getFluidInTank(int i) {
                if (!live()) return FluidStack.EMPTY;
                if (makeup) return i==0 && root.sprayWater>0 ? new FluidStack(Fluids.WATER,root.sprayWater) : FluidStack.EMPTY;
                if (i==0 && !outlet) return root.input.getFluid().copy();
                if (i==1 && !inlet) return root.output.getFluid().copy();
                return FluidStack.EMPTY;
            }
            @Override public int getTankCapacity(int i) {
                if (makeup) return i==0 ? SUMP_CAPACITY : 0;
                if (i==0 && !outlet) return root.input.getCapacity();
                return i==1 && !inlet ? root.output.getCapacity() : 0;
            }
            @Override public boolean isFluidValid(int i,FluidStack s) {
                return i==0 && live() && !s.isEmpty() && (inlet && (!open || FluidState.liquidWater(s) && !TwoPhase.is(s)) || makeup && FluidState.liquidWater(s) && !TwoPhase.is(s));
            }
            @Override public int fill(FluidStack s,FluidAction a) {
                if (!isFluidValid(0,s)) return 0;
                if (inlet) return root.input.fill(s,a);
                int amount=Math.min(SUMP_CAPACITY-root.sprayWater,s.getAmount());
                if (amount>0 && a.execute()) { root.sprayWater+=amount; root.setChanged(); }
                return amount;
            }
            @Override public FluidStack drain(int n,FluidAction a) { return outlet && live() ? root.output.drain(n,a) : FluidStack.EMPTY; }
            @Override public FluidStack drain(FluidStack s,FluidAction a) { return outlet && live() ? root.output.drain(s,a) : FluidStack.EMPTY; }
        };
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(),(be,side)->{
            var port=be.port(side);
            if (port==null || side==null || !be.getBlockState().getValue(CoolerRadiatorBlock.OUTLET)) return port;
            return net.createplant.mixture.GasMixturePort.withLegacyOutlet(port,be.owner());
        });
    }
    @Override public boolean addToGoggleTooltip(List<Component> lines,boolean shift) {
        var root=owner();if(root==null || root.fanCount()==0){lines.add(Component.translatable("radiator.create_refinery_n_reactors.incomplete"));return true;}
        lines.add(Component.translatable("grade.create_refinery_n_reactors.radiator",root.fanCount(),root.flow/5d));
        if(!root.isOpen())lines.add(Component.translatable("radiator.create_refinery_n_reactors.sump",root.sprayWater,SUMP_CAPACITY));
        if(!root.isOpen() && root.sprayWater==0)lines.add(Component.translatable("radiator.create_refinery_n_reactors.dry"));
        if(!root.input.isEmpty())lines.add(FluidThermal.readout(root.input.getFluid()));if(!root.output.isEmpty())lines.add(FluidThermal.readout(root.output.getFluid()));return true;
    }
    @Override protected void write(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.write(tag,lookup,packet);if(controller!=null)tag.putLong("Controller",controller.asLong());
        if (!packet && legacyFront!=null) {
            tag.putString("PipeDirection",legacyFront.getName());
            tag.putInt("InletEnd",1);
        } else tag.putBoolean("IndependentCell",true);
        tag.put("In",input.writeToNBT(lookup,new CompoundTag()));tag.put("Out",output.writeToNBT(lookup,new CompoundTag()));
        tag.putInt("FanCells",!packet && savedClaim ? 1 : fanCount());tag.putInt("Flow",flow);
        tag.putInt("SprayWater",sprayWater);
        if(packet) {tag.putFloat("FanRpm",fanRpm);tag.putBoolean("Spraying",spraying);}
        else tag.putDouble("EvaporationCarry",evaporationCarry);
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.read(tag,lookup,packet);
        if (!packet) {
            portEpoch++;
            if (formed && level!=null && chunksLoaded(worldPosition))
                for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) for (int y=0;y<3;y++)
                    level.invalidateCapabilities(worldPosition.offset(x,y,z));
        }
        controller=tag.contains("Controller") ? BlockPos.of(tag.getLong("Controller")) : null;
        formed=packet && tag.getInt("FanCells")>0;
        savedClaim=!packet && tag.getBoolean("IndependentCell") && tag.getInt("FanCells")>0 && worldPosition.equals(controller);
        flow=tag.getInt("Flow");
        // The old bank stored every buffer on one of the cell centres. Keep the stock there
        // and preserve its previously selected feed direction as the new local front.
        legacyFront=null;
        if (!packet && !tag.getBoolean("IndependentCell") && worldPosition.equals(controller)) {
            var along=Direction.byName(tag.getString("PipeDirection"));
            legacyFront=along==null ? null : tag.getInt("InletEnd")==1 ? along : along.getOpposite();
        }
        input.readFromNBT(lookup,tag.getCompound("In"));output.readFromNBT(lookup,tag.getCompound("Out"));
        sprayWater=Math.clamp(tag.getInt("SprayWater"),0,SUMP_CAPACITY);spraying=packet && tag.getBoolean("Spraying");
        if(!packet) {
            double carry=tag.getDouble("EvaporationCarry");
            evaporationCarry=sprayWater>0 && Double.isFinite(carry) ? Math.clamp(carry,0,Math.nextDown(Concentration.JOULES_PER_MB)) : 0;
        }
        float rpm=tag.getFloat("FanRpm");fanRpm=packet && Float.isFinite(rpm) ? Math.clamp(rpm,0,4096) : 0;
    }
}
