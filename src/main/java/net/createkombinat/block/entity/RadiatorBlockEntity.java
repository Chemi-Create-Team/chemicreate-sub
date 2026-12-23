package net.createkombinat.block.entity;

import java.util.*;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.*;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.CoolingFanShroudBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEProcessBlocks;
import net.createkombinat.thermal.*;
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
public class RadiatorBlockEntity extends KineticBlockEntity implements GoggleSpec.Source {
    /** Reference condenser flow and buffer size. Each cell owns separate inlet and outlet buffers. */
    public static final int CONDENSER_FLOW=4000, CONDENSER_BUFFER=32000;
    /** Heat the fans take from each mB: one level of water, 1 g x 4.18 J/g/K x 68.75 K. */
    public static final double EFFECTIVENESS=.6;
    /** A wet tower (open or closed) cools cooling water: its fill takes liquid at most 60 C; hotter process fluid goes through an air cooler or a heat exchanger first. */
    public static final double WET_INLET_MAX_KELVIN=333.15;
    public static boolean wetFeed(FluidStack s) { return !FluidState.gas(s) && !TwoPhase.is(s) && FluidState.kelvin(s)<=WET_INLET_MAX_KELVIN; }

    public static final int SUMP_CAPACITY=32000;

    /** What one pass of the fans does to a stream. */
    public record Cooling(HeatContent.Shift shift,double kelvin) {
        public double sprayWaterFor(int inputMb) { return Math.max(0,-shift.joules())*inputMb/(1000*Concentration.JOULES_PER_MB); }
    }

    /**
     * One pass closes EFFECTIVENESS of the gap to room temperature, and a gas loses enough to reach its
     * boiling point and condense (steam must be able to condense); it never ends below room temperature. Season changes the flow, not this.
     */
    public static Cooling cooling(FluidStack fluid,double kelvin) {
        return cooling(fluid,kelvin,TwoPhase.is(fluid) ? TwoPhase.share(fluid) : FluidState.gas(fluid) ? 1 : 0);
    }
    private static Cooling cooling(FluidStack fluid,double kelvin,double quality) {
        double ambient=FluidState.AMBIENT_K,boiling=FluidState.boilingKelvin(fluid,FluidState.pascal(fluid));
        var sample=fluid.copyWithAmount(1000);
        double toCondense=quality>0 && Double.isFinite(boiling) ? Math.max(0,kelvin-boiling+.5)*HeatContent.capacity(sample)+HeatContent.latent(sample)*quality : 0;
        double approach=EFFECTIVENESS*Math.max(0,kelvin-ambient)*HeatContent.capacity(sample);
        var cooled=HeatContent.shift(sample,kelvin,quality,-Math.max(approach,toCondense),ambient);
        return new Cooling(cooled,cooled.kelvin());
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
        var root=owner();return root==null ? 1e5 : net.createkombinat.transport.FluidHazards.of((entering ? root.leader().input : root.leader().output).getFluid()).pascal();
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
        var g=leader();
        g.input.setFluid(FluidStack.EMPTY);
        g.output.setFluid(FluidStack.EMPTY);
        g.sprayWater=0;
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
    public void bodyRemoved() {
        var root=owner();
        if (root!=null) root.clearCell();
    }
    private boolean cell(BlockPos fan) {
        if (!level.hasChunkAt(fan) || !level.getBlockState(fan).is(CEProcessBlocks.COOLING_FAN.get())) return false;
        BlockPos base=fan.below(3);
        if (!chunksLoaded(base)) return false;
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) for (int y=0;y<4;y++) {
            var pos=base.offset(x,y,z);
            var state=level.getBlockState(pos);
            if (!state.is(expectedPart(base,pos))) return false;
            if (y<3 && state.getValue(CoolerRadiatorBlock.BODY) && !CoolerRadiatorBlock.base(pos,state).equals(base)) return false;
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
        if (state.getValue(CoolerRadiatorBlock.BODY)) {
            var center=CoolerRadiatorBlock.layerCenter(worldPosition,state);
            if (!chunksLoaded(center)) return;
            var layer=level.getBlockState(center);
            var front=layer.is(state.getBlock()) && layer.getValue(CoolerRadiatorBlock.BODY)
                ? layer.getValue(CoolerRadiatorBlock.FACING) : state.getValue(CoolerRadiatorBlock.OUTLET)
                    ? state.getValue(CoolerRadiatorBlock.FACING).getOpposite() : state.getValue(CoolerRadiatorBlock.FACING);
            loose=CoolerRadiatorBlock.body(state,front,worldPosition.subtract(CoolerRadiatorBlock.base(worldPosition,state)));
        }
        if (controller==null && state==loose) return;
        controller=null;
        savedClaim=false;
        legacyFront=null;
        if (level.getBlockState(worldPosition).is(state.getBlock())) {
            KineticBlockEntity.switchToBlockState(level,worldPosition,loose);
            level.invalidateCapabilities(worldPosition);
            if (state.getValue(CoolerRadiatorBlock.PORT)) loose.updateNeighbourShapes(level,worldPosition,Block.UPDATE_ALL);
        }
        setChanged();
        sendData();
    }
    private void clearCell() {
        splitGroup();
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
            else { layout(front());settle(); }
            return;
        }
        if (getBlockState().getValue(CoolerRadiatorBlock.BODY)) {
            var base=CoolerRadiatorBlock.base(worldPosition,getBlockState());
            if (base.equals(worldPosition) && cell(base.above(3)) && canClaim(base)) formCell();
            else if (controller!=null && chunksLoaded(base) && !cell(base.above(3))) releasePart();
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
        layout(front);
        settle();
        for (var side:new Direction[]{front,front.getOpposite()}) {
            var next=neighbour(side);
            if (next!=null) { next.layout(next.front());next.settle(); }
        }
    }

    /**
     * Wet towers of one kind with the same front axis whose steel walls touch (cells exactly 3 apart along that axis) form a row that
     * shares one input tank, one output tank and one sump (capacity N cells); the lowest-coordinate cell is the leader that owns them and
     * every cell's fan works on them. A face that touches a neighbour has no port. Port rule for a face that stays exposed:
     * front: top = inlet, bottom = make-up (closed tower); back: bottom = outlet. So that every row end still has all of them, a cell whose
     * back is covered also gets an outlet at the middle of its exposed front, and a cell whose front is covered gets an inlet (top) and
     * make-up (middle, closed tower) on its exposed back. A port block is an outlet by OUTLET, else an inlet by TOP, else make-up.
     */
    private void layout(Direction front) {
        boolean open=isOpen(),frontOpen=neighbour(front)==null,backOpen=neighbour(front.getOpposite())==null;
        List<BlockPos> connections=new ArrayList<>(3);
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            for (int y=0;y<3;y++) {
                var pos=worldPosition.offset(x,y,z);
                if (!(level.getBlockEntity(pos) instanceof RadiatorBlockEntity part)) continue;
                var state=part.getBlockState();
                boolean onFront=x==front.getStepX() && z==front.getStepZ(),onBack=x==-front.getStepX() && z==-front.getStepZ();
                boolean inlet=onFront && frontOpen && y==2 || onBack && backOpen && !frontOpen && y==2;
                boolean makeup=!open && (onFront && frontOpen && y==0 || onBack && backOpen && !frontOpen && y==1);
                boolean outlet=onBack && backOpen && y==0 || onFront && frontOpen && !backOpen && y==1;
                boolean port=inlet || makeup || outlet;
                boolean fresh=!worldPosition.equals(part.controller);
                part.controller=worldPosition;
                var next=state.setValue(CoolerRadiatorBlock.SECTION,CoolerRadiatorBlock.Section.values()[y+1])
                    .setValue(CoolerRadiatorBlock.FACING,onBack && port ? front.getOpposite() : front)
                    .setValue(CoolerRadiatorBlock.DRIVE,x==0 && z==0)
                    .setValue(CoolerRadiatorBlock.CELL_X,x+1).setValue(CoolerRadiatorBlock.CELL_Z,z+1)
                    .setValue(CoolerRadiatorBlock.PORT,port).setValue(CoolerRadiatorBlock.OUTLET,outlet);
                if (next==state && !fresh) continue;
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

    private Direction front() { return getBlockState().getValue(CoolerRadiatorBlock.FACING); }
    private RadiatorBlockEntity neighbour(Direction side) {
        if (level==null || !formed || side.getAxis()!=front().getAxis()) return null;
        var pos=worldPosition.relative(side,3);
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof RadiatorBlockEntity n && !n.isRemoved() && n.formed && pos.equals(n.controller)
            && n.getBlockState().is(getBlockState().getBlock()) && n.front().getAxis()==front().getAxis() ? n : null;
    }
    /** The cells of this row, lowest coordinate first; the first is the leader. */
    private List<RadiatorBlockEntity> row() {
        var low=Direction.get(Direction.AxisDirection.NEGATIVE,front().getAxis());
        var first=this;
        for (int i=0;i<64;i++) { var before=first.neighbour(low);if (before==null) break;first=before; }
        var cells=new ArrayList<RadiatorBlockEntity>(4);
        for (var cell=first;cell!=null && cells.size()<64;cell=cell.neighbour(low.getOpposite())) cells.add(cell);
        return cells;
    }
    private RadiatorBlockEntity leader() { var row=row();return row.isEmpty() ? this : row.get(0); }
    /** Fluid physically held by this cell's own buffers and sump (the leader holds its whole row's). */
    public int storedMb() { return input.getFluidAmount()+output.getFluidAmount()+sprayWater; }
    public int sumpCapacity() { return SUMP_CAPACITY*Math.max(1,row().size()); }
    /** Sizes the buffers for the row and moves what other cells still hold into the leader (what it cannot take yet stays where it is). */
    private void settle() {
        var row=row();var lead=row.get(0);
        for (var cell:row) {
            int cells=cell==lead ? row.size() : 1;
            cell.input.setCapacity(Math.max(cells*CONDENSER_BUFFER,cell.input.getFluidAmount()));
            cell.output.setCapacity(Math.max(cells*CONDENSER_BUFFER,cell.output.getFluidAmount()));
            if (cell!=lead) cell.flushTo(lead);
        }
    }
    private void flushTo(RadiatorBlockEntity lead) {
        input.transferTo(lead.input,input.getFluidAmount());
        output.transferTo(lead.output,output.getFluidAmount());
        int moved=Math.min(sprayWater,lead.sumpCapacity()-lead.sprayWater);
        if (moved>0) { lead.sprayWater+=moved;sprayWater-=moved;lead.setChanged();setChanged(); }
    }
    /** This cell leaves its row: the leader's stock is dealt out in proportion to cell count, to the upper part and to this cell. */
    private void splitGroup() {
        var row=row();int n=row.size(),at=row.indexOf(this);
        if (n>1 && at>=0) {
            var lead=row.get(0);
            int tin=lead.input.getFluidAmount(),tout=lead.output.getFluidAmount(),tsump=lead.sprayWater;
            var shares=new LinkedHashMap<RadiatorBlockEntity,Integer>();
            if (at+1<n) shares.put(row.get(at+1),n-at-1);
            if (lead!=this) shares.put(this,1);
            for (var share:shares.entrySet()) {
                var to=share.getKey();long count=share.getValue();
                to.input.setCapacity(Math.max((int)count*CONDENSER_BUFFER,to.input.getFluidAmount()));
                to.output.setCapacity(Math.max((int)count*CONDENSER_BUFFER,to.output.getFluidAmount()));
                lead.input.transferTo(to.input,(int)(tin*count/n));
                lead.output.transferTo(to.output,(int)(tout*count/n));
                int sump=Math.min((int)(tsump*count/n),Math.min(lead.sprayWater,to.sumpCapacity()-to.sprayWater));
                lead.sprayWater-=sump;to.sprayWater+=sump;
            }
            lead.setChanged();
        }
        var low=at>0 ? row.get(at-1) : null;var high=at>=0 && at+1<n ? row.get(at+1) : null;
        formed=false;
        for (var other:new RadiatorBlockEntity[]{low,high,this}) {
            if (other==null) continue;
            if (other!=this) other.layout(other.front());
            other.settle();
        }
    }
    @Override public void destroy() {
        if (level!=null && !level.isClientSide && formed && worldPosition.equals(controller)) splitGroup();
        super.destroy();
    }

    public int fanCount() { return formed ? 1 : 0; }
    public int actualFlow() { return flow; }
    public float fanRpm() { return fanRpm; }
    public int sprayWaterAmount() { return leader().sprayWater; }
    public int sprayWaterCapacity() { return sumpCapacity(); }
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
        var g=leader();if (g!=this) flushTo(g);
        int previousFlow=flow;float previousRpm=fanRpm;boolean wasSpraying=spraying;
        fanRpm=0;flow=0;
        if (level.getBlockEntity(worldPosition.above(3)) instanceof CoolingFanBlockEntity fan) fanRpm=Math.abs(fan.getSpeed());
        boolean open=isOpen();
        spraying=open ? fanRpm>0 && !g.input.isEmpty() : fanRpm>0 && g.sprayWater>0;
        try{
            var fluid=g.input.getFluid();
            if(open && !fluid.isEmpty() && !(FluidState.liquidWater(fluid) && !TwoPhase.is(fluid))) { coolingCredit=0;spraying=false;ProductionMonitor.limitedBy(this,"feed");return; }
            if(fluid.isEmpty()) { coolingCredit=0;ProductionMonitor.limitedBy(this,"feed");return; }
            if(g.input.kelvin()>WET_INLET_MAX_KELVIN || !wetFeed(fluid)) { coolingCredit=0;spraying=false;ProductionMonitor.limitedBy(this,"too_hot");return; }
            double season=SeasonalThermal.cooling(level);
            int maxRpm=com.simibubi.create.infrastructure.config.AllConfigs.server().kinetics.maxRotationSpeed.get();
            int maximum=Math.max(1,(int)(100d*maxRpm/64*season));
            ProductionMonitor.plan(this,maximum*4d,0,0);
            if(fanRpm<=0){coolingCredit=0;ProductionMonitor.limitedBy(this,"speed");return;}
            if(!open && g.sprayWater<=0){coolingCredit=0;ProductionMonitor.limitedBy(this,"water");return;}
            var pass=cooling(fluid,g.input.kelvin(),g.input.heat().quality(fluid));
            var cooled=pass.shift();
            var change=PhaseChange.transfer(fluid,pass.kelvin(),FluidState.pascal(fluid));
            int capacity=Math.max(1,(int)(100*fanRpm/64*season));
            coolingCredit=(int)Math.min((long)capacity+change.consumed()-1,(long)coolingCredit+capacity);
            int feed=change.batches(Math.min(coolingCredit,g.input.getFluidAmount()));
            double perBatch=pass.sprayWaterFor(change.consumed())*Concentration.JOULES_PER_MB;
            double available=g.sprayWater*Concentration.JOULES_PER_MB-evaporationCarry;
            int wetted=perBatch>0 ? Math.min(feed,(int)Math.floor(available/perBatch)) : feed;
            if(open) {
                // Evaporation comes out of the process water itself: each batch needs its flow plus its share of loss.
                double loss=perBatch/Concentration.JOULES_PER_MB;
                wetted=Math.min(feed,(int)Math.floor((g.input.getFluidAmount()-evaporationCarry/Concentration.JOULES_PER_MB)/(change.consumed()+loss)));
            }
            int batches=change.fitting(wetted,g.output,cooled.kelvin(),cooled.quality());
            ProductionMonitor.limitedBy(this,batches<wetted ? "g.output" : wetted<feed ? "water" : g.input.getFluidAmount()<capacity ? "feed" : capacity<maximum ? "speed" : "rated");
            if(batches<=0)return;
            int produced=g.output.fillAt(change.output(batches),cooled.kelvin(),cooled.quality(),IFluidHandler.FluidAction.EXECUTE);
            flow=change.consumed()*batches;
            g.input.drain(flow,IFluidHandler.FluidAction.EXECUTE);
            evaporationCarry+=batches*perBatch;
            if(open) {
                int evaporated=Math.min(g.input.getFluidAmount(),(int)(evaporationCarry/Concentration.JOULES_PER_MB));
                g.input.drain(evaporated,IFluidHandler.FluidAction.EXECUTE);
                evaporationCarry-=evaporated*Concentration.JOULES_PER_MB;
            } else {
                int evaporated=Math.min(g.sprayWater,(int)(evaporationCarry/Concentration.JOULES_PER_MB));
                g.sprayWater-=evaporated;
                evaporationCarry-=evaporated*Concentration.JOULES_PER_MB;
                spraying=g.sprayWater>0;
            }
            ProductionMonitor.produced(this,produced,0,0);
            coolingCredit-=flow;
            g.setChanged();setChanged();
        }finally{
            if(previousRpm!=fanRpm || (previousFlow==0)!=(flow==0) || wasSpraying!=spraying || (g.sprayWater==0)!=(lastSyncedWater==0)
                || clock%20==0 && (flow>0 || g.sprayWater!=lastSyncedWater)) {
                lastSyncedWater=g.sprayWater;sendData();if (g!=this) g.sendData();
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
        boolean makeup=side!=null && !outlet && !open && state.getValue(CoolerRadiatorBlock.SECTION)!=CoolerRadiatorBlock.Section.TOP;
        boolean inlet=side!=null && !outlet && !makeup;
        int epoch=root.portEpoch;
        return new IFluidHandler() {
            private boolean live() { return root.portEpoch==epoch && owner()==root && getBlockState()==state; }
            @Override public int getTanks() { return makeup ? 1 : 2; }
            @Override public FluidStack getFluidInTank(int i) {
                if (!live()) return FluidStack.EMPTY;
                if (makeup) return i==0 && root.leader().sprayWater>0 ? new FluidStack(Fluids.WATER,root.leader().sprayWater) : FluidStack.EMPTY;
                if (i==0 && !outlet) return root.leader().input.getFluid().copy();
                if (i==1 && !inlet) return root.leader().output.getFluid().copy();
                return FluidStack.EMPTY;
            }
            @Override public int getTankCapacity(int i) {
                if (makeup) return i==0 ? root.sumpCapacity() : 0;
                if (i==0 && !outlet) return root.leader().input.getCapacity();
                return i==1 && !inlet ? root.leader().output.getCapacity() : 0;
            }
            @Override public boolean isFluidValid(int i,FluidStack s) {
                return i==0 && live() && !s.isEmpty() && (inlet && wetFeed(s) && (!open || FluidState.liquidWater(s)) || makeup && FluidState.liquidWater(s) && !TwoPhase.is(s));
            }
            @Override public int fill(FluidStack s,FluidAction a) {
                if (!isFluidValid(0,s)) return 0;
                if (inlet) return root.leader().input.fill(s,a);
                int amount=Math.max(0,Math.min(root.sumpCapacity()-root.leader().sprayWater,s.getAmount()));
                if (amount>0 && a.execute()) { root.leader().sprayWater+=amount; root.leader().setChanged(); }
                return amount;
            }
            @Override public FluidStack drain(int n,FluidAction a) { return outlet && live() ? root.leader().output.drain(n,a) : FluidStack.EMPTY; }
            @Override public FluidStack drain(FluidStack s,FluidAction a) { return outlet && live() ? root.leader().output.drain(s,a) : FluidStack.EMPTY; }
        };
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(),(be,side)->{
            var port=be.port(side);
            if (port==null || side==null || !be.getBlockState().getValue(CoolerRadiatorBlock.OUTLET)) return port;
            return net.createkombinat.mixture.GasMixturePort.withLegacyOutlet(port,be.owner());
        });
    }
    @Override public boolean addToGoggleTooltip(List<Component> lines,boolean shift) {
        if (owner() != null) return false; // ProcessGoggles renders the assembled tower through its owner.
        GoggleSpec.render(lines, GoggleSpec.unformed(), shift);
        return !lines.isEmpty();
    }

    @Override public GoggleSpec.Readout readout() {
        var root = owner();
        if (root == null || root.fanCount() == 0) return GoggleSpec.unformed();
        var g = root.leader();
        boolean running = root.flow > 0;
        var meter = ProductionMonitor.of(root);
        var limit = meter == null ? "" : meter.limit();
        var tanks = new java.util.ArrayList<GoggleSpec.Slot>(List.of(GoggleSpec.slot("inlet", g.input.getFluid(), g.input.getCapacity()), GoggleSpec.slot("outlet", g.output.getFluid(), g.output.getCapacity())));
        if (!root.isOpen()) tanks.add(GoggleSpec.slot("spray", new FluidStack(Fluids.WATER, g.sprayWater), root.sumpCapacity()));
        var shown = g.output.isEmpty() ? g.input.getFluid() : g.output.getFluid();
        var status = running ? "running" : limit.isEmpty() ? "standby" : limit;
        return GoggleSpec.readout(running, status, GoggleSpec.why(status, "production.create_kombinat.limit."), running ? GoggleSpec.text("job.cooling_fluid") : null, -1, tanks,
            GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown), GoggleSpec.text("fan", Math.round(root.fanRpm)), root).shown(GoggleSpec.text("rate.cooler", String.format(Locale.ROOT, "%.1f", root.flow / 5d)), null);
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
        sprayWater=Math.clamp(tag.getInt("SprayWater"),0,SUMP_CAPACITY*64);spraying=packet && tag.getBoolean("Spraying");
        if(!packet) {
            double carry=tag.getDouble("EvaporationCarry");
            evaporationCarry=sprayWater>0 && Double.isFinite(carry) ? Math.clamp(carry,0,Math.nextDown(Concentration.JOULES_PER_MB)) : 0;
        }
        float rpm=tag.getFloat("FanRpm");fanRpm=packet && Float.isFinite(rpm) ? Math.clamp(rpm,0,4096) : 0;
    }
}
