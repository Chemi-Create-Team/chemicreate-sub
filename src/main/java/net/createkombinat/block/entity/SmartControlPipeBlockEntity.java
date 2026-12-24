package net.createkombinat.block.entity;

import java.util.List;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.*;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.createkombinat.api.capability.*;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.control.*;
import net.createkombinat.control.ControlLoop.*;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jetbrains.annotations.Nullable;

/** A pipe valve whose opening follows a setting, its own level or ratio loop, or an instrument panel's command; the flow quota carries the throttling. */
public class SmartControlPipeBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation,ControlReadout,IControlElement,IProcessSensor, GoggleSpec.Source {
    public static final int BASE_FLOW=128,STALE_TICKS=10,SYNC_TICKS=10;
    /** Fully open at BASE_FLOW mB/t, taken as the flow at the 1 bar reference drop: 128 L/t is 9216 m³/h. */
    public static final double KV=BASE_FLOW*20*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET*3600;
    /** Share of the gap a client-side displayed value closes per tick. */
    public static final float GLIDE=.25f;
    public enum Link { UNLINKED,LOCAL,REMOTE }
    public ScrollValueBehaviour maximum;
    private long usedTick=-1;
    private int used;
    private BlockPos master,panel;
    private boolean liquidFlow;
    public boolean liquidFlow() { return liquidFlow; }

    private float lastClick = -1;
    private long clickAfter;
    private float opening=1,shown=-1,prevShown,commanded,lastSent=1,pv,svShown;
    /** Flow through the valve as a share of BASE_FLOW, sampled each control period. */
    private float flowRate,flowSent;
    private int passed;
    private float target=1,trip=Float.NaN;
    private long commandTick=-1000,lastSync;
    private int manual=100,sv=50;
    private Mode mode=Mode.LEVEL;
    private Action action=Action.AUTO;
    /** 0 unknown, 1 supply (fluid leaves toward the machine), 2 discharge; a closed valve shows no flow, so the last one seen is kept. */
    private int role;
    private Fluid ratioFluid=Fluids.EMPTY;
    private Status status=Status.STABLE;
    private final ControlLoop loop=new ControlLoop();

    public SmartControlPipeBlockEntity(BlockPos pos,BlockState state) { super(CEHeating.SMART_PIPE_ENTITY.get(),pos,state); }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        behaviours.add(new FluidTransportBehaviour(this) {
            @Override public boolean canHaveFlowToward(BlockState state,Direction side) { return state.getBlock() instanceof net.createkombinat.block.SmartControlPipeBlock && side.getAxis()==state.getValue(BlockStateProperties.AXIS); }
        });
        maximum=new ScrollValueBehaviour(Component.translatable(ControlText.KEY+"valve.setting"),this,new ValueBoxTransform.Sided() {
            @Override protected Vec3 getSouthLocation() { return new Vec3(.5,.5,26/16d); }
            @Override protected boolean isSideActive(BlockState state,Direction side) { return side==plate(state); }
        }) {
            @Override public boolean isActive() { return link()!=Link.REMOTE; }
            @Override public ValueSettingsBoard createBoard(net.minecraft.world.entity.player.Player player,BlockHitResult hit) {
                return new ValueSettingsBoard(label,100,10,List.of(Component.literal("%")),new ValueSettingsFormatter(v->Component.literal(v.value()+" %")));
            }
            @Override public void setValueSettings(net.minecraft.world.entity.player.Player player,ValueSettings settings,boolean ctrlDown) { setSetting(Math.clamp(settings.value(),0,100)); }
            @Override public ValueSettings getValueSettings() { return new ValueSettings(0,setting()); }
        };
        behaviours.add(maximum);
    }

    /** The side of the valve that carries the pointer plate. */
    public static Direction plate(BlockState state) { return state.getValue(BlockStateProperties.AXIS)==Direction.Axis.Y ? Direction.NORTH : Direction.UP; }
    public int remaining() { return Math.max(0,effectiveLimit()-(level!=null && usedTick==level.getGameTime() ? used : 0)); }
    /** What passed in the current or the previous tick (mB/t). */
    public int flow() { return level!=null && level.getGameTime()-usedTick<=1 ? used : 0; }

    /** The valve this one follows in ratio, when it is linked to another smart control pipe instead of a machine; null otherwise or while that one is not loaded. */
    public SmartControlPipeBlockEntity leader() {
        return master!=null && level!=null && !master.equals(worldPosition) && level.hasChunkAt(master) && level.getBlockEntity(master) instanceof SmartControlPipeBlockEntity lead ? lead : null;
    }
    public Link link() { return panel!=null ? Link.REMOTE : master!=null ? Link.LOCAL : Link.UNLINKED; }
    public BlockPos master() { return master; }
    public BlockPos panel() { return panel; }
    public Status status() { return status; }
    public Action action() { return action; }
    public Fluid ratioFluid() { return ratioFluid; }
    @Override public boolean linked() { return link()!=Link.UNLINKED; }
    @Override public Mode mode() { return mode; }
    @Override public float pv() { return panelBE()!=null ? panelBE().pv() : pv; }
    @Override public float sv() { return panelBE()!=null ? panelBE().sv() : mode.units(sv); }
    /** The synced opening 0..1. */
    @Override public float opening() { return opening; }
    /** The opening the client draws: it glides toward the synced one each client tick and is interpolated between ticks. */
    public float shownOpening(float partialTicks) { return Mth.lerp(partialTicks,prevShown,shown); }
    public float flowRate() { return flowRate; }
    /** Counts what the quota lets through, so the controller averages a whole control period instead of sampling one tick. */
    public void consume(int amount) { long now=level.getGameTime();if (usedTick!=now) {usedTick=now;used=0;}used+=amount;setChanged();passed+=amount; }
    /** Manual opening in UNLINKED, the level or ratio setting in LOCAL (percent). */
    /** Whether an interlock holds this valve at its trip opening. */
    public boolean tripped() { return !Float.isNaN(trip); }
    /** Holds the valve at this opening (0..1) until {@link #clearTrip}; beats every link and command. */
    public void trip(float opening) { if (trip!=opening) { trip=opening;loop.reset();changed(); } }
    public void clearTrip() { if (tripped()) { trip=Float.NaN;loop.reset();changed(); } }
    public int setting() { return link()==Link.LOCAL ? sv : manual; }
    public void setSetting(int percent) { if (link()==Link.LOCAL) sv=percent;else manual=percent;changed(); }
    /** Whether this valve fills the machine; a coolant or an unseen flow falls back to the mode's default. */
    public boolean supply(Mode mode) { return role==0 ? ControlLoop.defaultSupply(mode) : role==1; }

    public void linkLocal(BlockPos master) { this.master=master;panel=null;if (mode!=Mode.RATIO) mode=Mode.LEVEL;loop.reset();changed(); }
    public void linkRemote(BlockPos panel,BlockPos master) { this.master=master;this.panel=panel;loop.reset();changed(); }
    public void unlink() { master=null;panel=null;loop.reset();changed(); }
    public void toggleMode(net.minecraft.world.entity.player.Player player) {
        mode=mode==Mode.LEVEL ? Mode.RATIO : Mode.LEVEL;loop.reset();changed();
        player.displayClientMessage(Component.translatable(ControlText.KEY+"valve.mode_changed",ControlText.mode(mode)),true);
    }
    /** The panel's command for this control step; the valve applies its damping. */
    public void command(float target) { commanded=Mth.clamp(target,0,1);commandTick=level.getGameTime(); }
    private void changed() { setChanged();if (level!=null && !level.isClientSide) sendData(); }
    private InstrumentPanelBlockEntity panelBE() {
        if (panel==null || level==null || !level.hasChunkAt(panel)) return null;
        return level.getBlockEntity(panel) instanceof InstrumentPanelBlockEntity p && worldPosition.equals(p.valvePos()) ? p : null;
    }

    @Override public double getActualOpening() { return opening; }
    @Override public double getTargetOpening() { return target; }
    /** Moves the manual setting of an unlinked valve; a linked valve follows its loop or panel instead. */
    @Override public void setTargetOpening(double ratio) { if (link()==Link.UNLINKED) setSetting((int)Math.round(Mth.clamp(ratio,0,1)*100)); }
    @Override public double getFlowCoefficientKv() { return KV; }
    @Override public double measure(Quantity quantity,@Nullable ResourceLocation speciesId) {
        return quantity==Quantity.VOLUME_FLOW_M3S ? flowRate*BASE_FLOW*20*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET : Double.NaN;
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(ChemiCreateCapabilities.CONTROL_ELEMENT,CEHeating.SMART_PIPE_ENTITY.get(),(be,side)->be);
        event.registerBlockEntity(ChemiCreateCapabilities.PROCESS_SENSOR,CEHeating.SMART_PIPE_ENTITY.get(),(be,side)->be);
    }

    public int effectiveLimit() { return Math.round(BASE_FLOW*opening); }
    public float gaugeProgress() { return opening; }
    @Override public void tick() {
        super.tick();
        if (level!=null && level.isClientSide) {
            prevShown=shown<0 ? opening : shown;
            shown=prevShown+(opening-prevShown)*GLIDE;
            if (lastClick<0) lastClick=opening;
            if (Math.abs(opening-lastClick)>.08f && level.getGameTime()>=clickAfter) {
                level.playLocalSound(worldPosition,net.createkombinat.registry.CEMachineSounds.VALVE.get(),net.minecraft.sounds.SoundSource.BLOCKS,.24f,1.1f,false);
                lastClick=opening;
                clickAfter=level.getGameTime()+12;
            }
        }
        if (level==null || level.isClientSide) return;
        net.createkombinat.thermal.PressureNetwork.track(this);
        if (level.getGameTime()%ControlLoop.PERIOD!=0) return;
        boolean wasLiquid = liquidFlow;
        float before = opening;
        watchFlow();
        flowRate=Mth.clamp(passed/(float)(BASE_FLOW*ControlLoop.PERIOD),0,1);passed=0;
        target=opening;
        if (tripped()) { status=Status.TRIPPED;target=opening=trip; }
        else switch (link()) {
            case UNLINKED -> { status=Status.STABLE;target=manual/100f;opening=target; }
            case LOCAL -> {
                var measured=ProcessMeasurement.of(level,master);var lead=leader();
                if (lead!=null) {
                    // Ratio follower: pass the setting's share of what the leading valve passes. Flows are shares of BASE_FLOW, shown in percent.
                    pv=flowRate*100;svShown=lead.flowRate()*sv;
                    target=loop.follow(svShown/100,flowRate);opening=ControlLoop.damp(opening,target);
                    status=Math.abs(target-opening)>ControlLoop.DAMPING || Math.abs(pv-svShown)>2 ? Status.ADJUSTING : Status.STABLE;
                }
                else if (measured==null) target=failsafe();
                else {
                    pv=mode.read(measured,ratioFluid);svShown=mode.units(sv);
                    target=loop.target(mode,ControlLoop.resolve(mode,action,supply(mode)),pv,svShown,measured.capacity());
                    opening=ControlLoop.damp(opening,target);status=loop.status(mode,pv,svShown,target,opening);
                }
            }
            case REMOTE -> {
                var p=panelBE();
                if (p==null || ProcessMeasurement.of(level,master)==null || level.getGameTime()-commandTick>STALE_TICKS) target=failsafe();
                else { target=commanded;opening=ControlLoop.damp(opening,target);status=p.status(); }
            }
        }
        if (liquidFlow && flowRate>=.5f && before-opening>=.5f && level instanceof net.minecraft.server.level.ServerLevel server)
            net.createkombinat.registry.PlantWarnings.play(server,worldPosition,net.createkombinat.registry.CEMachineSounds.KNOCK.get(),.48f);
        if (wasLiquid!=liquidFlow || Math.abs(opening-lastSent)>0.01 || Math.abs(flowRate-flowSent)>0.02 || level.getGameTime()-lastSync>=SYNC_TICKS && (opening!=lastSent || link()!=Link.UNLINKED)) { lastSent=opening;flowSent=flowRate;lastSync=level.getGameTime();setChanged();sendData(); }
    }
    /** A lost link closes the valve at once. */
    private float failsafe() { status=Status.LINK_BROKEN;opening=0;loop.reset();return 0; }
    /** Learns the valve's place from the flow through it: which side is the outlet, and what fluid runs. */
    private void watchFlow() {
        var transport=getBehaviour(FluidTransportBehaviour.TYPE);
        if (transport==null) return;
        var axis=getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS);
        for (var side:Direction.values()) {
            if (side.getAxis()!=axis) continue;
            var flow=transport.getFlow(side);
            if (flow==null || flow.fluid.isEmpty()) continue;
            liquidFlow=!net.createkombinat.thermal.FluidState.gas(flow.fluid);
            var out=flow.inbound ? side.getOpposite() : side;
            if (!flow.fluid.getFluid().isSame(ratioFluid)) ratioFluid=flow.fluid.getFluid();
            if (master!=null && level.hasChunkAt(master)) {
                var be=level.getBlockEntity(master);
                var centre=be==null ? Vec3.atCenterOf(master) : ProcessMeasurement.bounds(be).getCenter();
                role=centre.distanceToSqr(Vec3.atCenterOf(worldPosition.relative(out)))<centre.distanceToSqr(Vec3.atCenterOf(worldPosition.relative(out.getOpposite()))) ? 1 : 2;
            }
            return;
        }
    }

    @Override protected void write(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.write(tag,lookup,packet);
        if (packet) tag.putBoolean("LiquidFlow",liquidFlow);
        tag.putLong("UsedTick",usedTick);tag.putInt("Used",used);
        if (master!=null) tag.put("targetMultiblockMasterPos",NbtUtils.writeBlockPos(master));
        if (panel!=null) tag.put("linkedPanelPos",NbtUtils.writeBlockPos(panel));
        tag.putFloat("opening",opening);if (tripped()) tag.putFloat("trip",trip);tag.putInt("manual",manual);tag.putInt("sv",sv);tag.putString("mode",mode.name());tag.putString("action",action.name());
        tag.putInt("flowRole",role);tag.putString("ratioFluid",BuiltInRegistries.FLUID.getKey(ratioFluid).toString());tag.putString("status",status.name());
        tag.putFloat("pv",pv);tag.putFloat("svShown",svShown);tag.putFloat("flowRate",flowRate);loop.save(tag);
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.read(tag,lookup,packet);
        usedTick=tag.getLong("UsedTick");used=Math.max(0,tag.getInt("Used"));
        master=NbtUtils.readBlockPos(tag,"targetMultiblockMasterPos").orElse(null);panel=NbtUtils.readBlockPos(tag,"linkedPanelPos").orElse(null);
        if (packet) liquidFlow=tag.getBoolean("LiquidFlow");
        opening=Mth.clamp(tag.contains("opening") ? tag.getFloat("opening") : 1,0,1);lastSent=opening;trip=tag.contains("trip") ? Mth.clamp(tag.getFloat("trip"),0,1) : Float.NaN;
        manual=Math.clamp(tag.contains("manual") ? tag.getInt("manual") : 100,0,100);sv=Math.clamp(tag.contains("sv") ? tag.getInt("sv") : 50,0,100);
        mode=named(Mode.class,tag.getString("mode"),Mode.LEVEL);if (mode!=Mode.RATIO) mode=Mode.LEVEL;
        action=named(Action.class,tag.getString("action"),Action.AUTO);status=named(Status.class,tag.getString("status"),Status.STABLE);
        role=Math.clamp(tag.getInt("flowRole"),0,2);pv=tag.getFloat("pv");svShown=tag.getFloat("svShown");flowRate=Mth.clamp(tag.getFloat("flowRate"),0,1);flowSent=flowRate;
        var id=ResourceLocation.tryParse(tag.getString("ratioFluid"));ratioFluid=id==null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
        loop.load(tag);
    }
    static <E extends Enum<E>> E named(Class<E> type,String name,E fallback) { try { return Enum.valueOf(type,name); } catch (IllegalArgumentException e) { return fallback; } }

    @Override public boolean addToGoggleTooltip(List<Component> text,boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var k = ControlText.KEY;
        boolean linked = link() != Link.UNLINKED;
        boolean running = linked && flow() > 0;
        var process = master != null && panel == null && level != null && level.getBlockState(master).getBlock() instanceof net.createkombinat.block.SmartControlPipeBlock
            ? Component.translatable(k + "valve.follow", sv, Math.round(pv * BASE_FLOW / 100), Math.round(svShown * BASE_FLOW / 100))
            : linked ? Component.translatable(k + "valve.loop", ControlText.mode(mode), ControlText.value(mode, pv()), ControlText.value(mode, sv())) : null;
        var readout = GoggleSpec.readout(running, linked ? "standby" : "unlinked", Component.translatable(k + "valve.link.unlinked"), process, -1, List.of(), Double.NaN, Double.NaN, master == null ? null : ControlText.machine(level, master), null);
        return readout.shown(GoggleSpec.text("rate.valve", ControlText.percent(opening), flow()), linked || tripped() ? ControlText.status(status) : null);
    }
}
