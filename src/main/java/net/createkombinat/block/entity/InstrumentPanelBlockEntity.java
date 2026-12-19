package net.createkombinat.block.entity;

import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.*;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.createkombinat.block.InstrumentPanelBlock;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;

/** The controller of a panel: reads the paired machine, runs the loop and commands the paired valve. */
public class InstrumentPanelBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, ControlReadout, GoggleSpec.Source {
    public static final int SYNC_TICKS=10;
    private BlockPos master,valve;
    private Mode mode=Mode.LEVEL;
    private final int[] sv=new int[Mode.values().length];
    private int manual;
    private boolean auto=true;
    private Action action=Action.AUTO;
    private float pv,opening,lastPv,lastOpening,pvShown=-1,svShown,prevPvShown,prevSvShown;
    private long lastSync;
    private Status status=Status.STABLE;
    private Fluid ratioFluid=Fluids.EMPTY;
    private final ControlLoop loop=new ControlLoop();
    public ScrollValueBehaviour dial;

    public InstrumentPanelBlockEntity(BlockPos pos,BlockState state) { super(CEHeating.PANEL_ENTITY.get(),pos,state);for (var m:Mode.values()) sv[m.ordinal()]=m.defaultSv; }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        dial=new ScrollValueBehaviour(Component.translatable(ControlText.KEY+"panel.setting"),this,new MeterBox()) {
            @Override public ValueSettingsBoard createBoard(Player player,BlockHitResult hit) {
                int max=auto ? mode.max : 100,milestone=auto ? Math.max(10,max/10) : 10;
                return new ValueSettingsBoard(label,max,milestone,List.of(Component.literal(auto ? mode.unit : "%")),new ValueSettingsFormatter(v->Component.literal(auto ? ControlText.value(mode,mode.units(v.value())).getString() : v.value()+" %")));
            }
            @Override public void setValueSettings(Player player,ValueSettings settings,boolean ctrlDown) { setSetting(settings.value()); }
            @Override public ValueSettings getValueSettings() { return new ValueSettings(0,setting()); }
        };
        behaviours.add(dial);
    }
    /** The meter circle of the front face is the Value Settings box. */
    private static final class MeterBox extends ValueBoxTransform.Sided {
        @Override protected Vec3 getSouthLocation() { return Vec3.ZERO; }
        @Override public Vec3 getLocalOffset(LevelAccessor level,BlockPos pos,BlockState state) { var m=InstrumentPanelBlock.Zone.METER;return InstrumentPanelBlock.local(state,m.x,m.y); }
        @Override public void rotate(LevelAccessor level,BlockPos pos,BlockState state,PoseStack ms) {
            direction=state.getValue(InstrumentPanelBlock.FACING);
            super.rotate(level,pos,state,ms);
        }
        @Override public boolean shouldRender(LevelAccessor level,BlockPos pos,BlockState state) { return true; }
        @Override public boolean testHit(LevelAccessor level,BlockPos pos,BlockState state,Vec3 localHit) { return InstrumentPanelBlock.zone(state,localHit)==InstrumentPanelBlock.Zone.METER; }
    }

    public BlockPos master() { return master; }
    public BlockPos valvePos() { return valve; }
    @Override public boolean linked() { return valve!=null && master!=null; }
    @Override public Mode mode() { return mode; }
    public boolean auto() { return auto; }
    public Action action() { return action; }
    public Status status() { return status; }
    /** Process value, setting and opening 0..1; the renderer draws the needles from these. */
    @Override public float pv() { return pv; }
    @Override public float sv() { return mode.units(sv[mode.ordinal()]); }
    @Override public float opening() { return opening; }
    /** The needle positions the client draws, as shares of the mode's span: they glide toward the synced readings each client tick and are interpolated between ticks. */
    public float pvNeedle(float partialTicks) { return Mth.lerp(partialTicks,prevPvShown,pvShown); }
    public float svNeedle(float partialTicks) { return Mth.lerp(partialTicks,prevSvShown,svShown); }
    public Fluid ratioFluid() { return ratioFluid; }
    /** The value under the meter box: the setting in AUTO, the manual opening in MANUAL. */
    public int setting() { return auto ? sv[mode.ordinal()] : manual; }
    public void setSetting(int value) { if (auto) sv[mode.ordinal()]=Math.clamp(value,0,mode.max);else manual=Math.clamp(value,0,100);changed(); }

    public void link(BlockPos valve,BlockPos master) { this.valve=valve;this.master=master;loop.reset();changed(); }
    public void unlink() { valve=null;master=null;status=Status.STABLE;loop.reset();updateAlarm(false);changed(); }
    /** A wrench click: LEVEL, RATIO, TEMP cooling, TEMP heating, PRESS, and round again. TEMP's two steps are its direct and reverse action. */
    public void cycleMode(Player player) {
        if (mode==Mode.TEMP && action==Action.DIRECT) action=Action.REVERSE;
        else { mode=mode.next();action=mode==Mode.TEMP ? Action.DIRECT : Action.AUTO; }
        loop.reset();changed();
        player.displayClientMessage(Component.translatable(ControlText.KEY+"panel.mode",ControlText.mode(mode,action)),true);
    }
    /** A click on the AUTO/MANUAL toggle; going to MANUAL keeps the opening the valve has now. */
    public void toggleAuto(Player player) {
        if (auto) manual=ControlText.percent(opening);
        auto=!auto;loop.reset();changed();
        player.displayClientMessage(Component.translatable(ControlText.KEY+"panel.operation",Component.translatable(ControlText.KEY+(auto ? "auto" : "manual"))),true);
    }
    private void changed() { setChanged();if (level!=null && !level.isClientSide) sendData(); }
    private void updateAlarm(boolean was) { if (level!=null && was!=status.alarming()) level.updateNeighborsAt(worldPosition,getBlockState().getBlock()); }

    private void glide() {
        float pvTarget=Mth.clamp(pv/mode.span,0,1),svTarget=Mth.clamp(sv()/mode.span,0,1),glide=SmartControlPipeBlockEntity.GLIDE;
        prevPvShown=pvShown<0 ? pvTarget : pvShown;prevSvShown=pvShown<0 ? svTarget : svShown;
        pvShown=prevPvShown+(pvTarget-prevPvShown)*glide;svShown=prevSvShown+(svTarget-prevSvShown)*glide;
    }
    @Override public void tick() {
        super.tick();
        if (level!=null && level.isClientSide) glide();
        if (level==null || level.isClientSide || level.getGameTime()%ControlLoop.PERIOD!=0 || valve==null) return;
        boolean was=status.alarming();
        var v=level.hasChunkAt(valve) && level.getBlockEntity(valve) instanceof SmartControlPipeBlockEntity pipe && worldPosition.equals(pipe.panel()) ? pipe : null;
        var measured=master==null ? null : ProcessMeasurement.of(level,master);
        if (v==null || measured==null) { status=Status.LINK_BROKEN;loop.reset(); }
        else {
            ratioFluid=v.ratioFluid();
            pv=mode.read(measured,ratioFluid);float sv=sv(),target;
            if (auto) target=loop.target(mode,ControlLoop.resolve(mode,action,v.supply(mode)),pv,sv,measured.capacity());
            else { target=manual/100f;loop.reset(); }
            v.command(target);opening=v.opening();
            status=auto ? loop.status(mode,pv,sv,target,opening) : Math.abs(target-opening)>ControlLoop.DAMPING ? Status.ADJUSTING : Status.STABLE;
        }
        updateAlarm(was);
        float span=mode.span;
        if (was!=status.alarming() || Math.abs(opening-lastOpening)>0.01 || Math.abs(pv-lastPv)>span*0.005 || level.getGameTime()-lastSync>=SYNC_TICKS) {
            lastOpening=opening;lastPv=pv;lastSync=level.getGameTime();sendData();setChanged();
        }
    }

    @Override protected void write(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.write(tag,lookup,packet);
        if (master!=null) tag.put("targetMultiblockMasterPos",NbtUtils.writeBlockPos(master));
        if (valve!=null) tag.put("linkedValvePos",NbtUtils.writeBlockPos(valve));
        tag.putString("mode",mode.name());tag.putIntArray("sv",sv);tag.putInt("manualOpening",manual);tag.putBoolean("auto",auto);tag.putString("action",action.name());
        tag.putFloat("pv",pv);tag.putFloat("opening",opening);tag.putString("status",status.name());
        tag.putString("ratioFluid",BuiltInRegistries.FLUID.getKey(ratioFluid).toString());loop.save(tag);
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider lookup,boolean packet) {
        super.read(tag,lookup,packet);
        master=NbtUtils.readBlockPos(tag,"targetMultiblockMasterPos").orElse(null);valve=NbtUtils.readBlockPos(tag,"linkedValvePos").orElse(null);
        mode=SmartControlPipeBlockEntity.named(Mode.class,tag.getString("mode"),Mode.LEVEL);
        int[] saved=tag.getIntArray("sv");
        for (var m:Mode.values()) sv[m.ordinal()]=m.ordinal()<saved.length ? Math.clamp(saved[m.ordinal()],0,m.max) : m.defaultSv;
        manual=Math.clamp(tag.getInt("manualOpening"),0,100);auto=!tag.contains("auto") || tag.getBoolean("auto");
        // Worlds saved before the mode wheel had its own heating step may hold any action in any mode.
        action=mode!=Mode.TEMP ? Action.AUTO : Action.REVERSE.name().equals(tag.getString("action")) ? Action.REVERSE : Action.DIRECT;
        pv=tag.getFloat("pv");opening=Mth.clamp(tag.getFloat("opening"),0,1);lastOpening=opening;lastPv=pv;
        status=SmartControlPipeBlockEntity.named(Status.class,tag.getString("status"),Status.STABLE);
        var id=ResourceLocation.tryParse(tag.getString("ratioFluid"));ratioFluid=id==null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
        loop.load(tag);
    }

    @Override public boolean addToGoggleTooltip(List<Component> text,boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var k = ControlText.KEY;
        boolean linked = linked();
        boolean running = linked && auto;
        var process = linked ? GoggleSpec.joined(ControlText.mode(mode, action), Component.translatable(k + "panel.values", ControlText.value(mode, pv), ControlText.value(mode, sv()))) : null;
        var readout = GoggleSpec.readout(running, linked ? "standby" : "unlinked", Component.translatable(k + "panel.unlinked"), process, -1, List.of(), Double.NaN, Double.NaN, linked ? ControlText.machine(level, master) : null, null);
        return readout.shown(linked ? GoggleSpec.text("rate.opening", ControlText.percent(opening)) : null, linked ? ControlText.status(status) : null);
    }
}
