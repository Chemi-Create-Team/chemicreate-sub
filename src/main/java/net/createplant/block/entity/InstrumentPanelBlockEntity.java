package net.createplant.block.entity;

import java.util.List;
import java.util.Locale;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.*;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.createplant.block.InstrumentPanelBlock;
import net.createplant.control.*;
import net.createplant.control.ControlLoop.*;
import net.createplant.registry.CEHeating;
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
public class InstrumentPanelBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, ControlReadout {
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
        private Direction side(BlockState state) { return state.getValue(InstrumentPanelBlock.ATTACH)==InstrumentPanelBlock.Attach.WALL ? state.getValue(InstrumentPanelBlock.FACING) : Direction.UP; }
        @Override protected Vec3 getSouthLocation() { return Vec3.ZERO; }
        @Override public Vec3 getLocalOffset(LevelAccessor level,BlockPos pos,BlockState state) { var m=InstrumentPanelBlock.Zone.METER;return InstrumentPanelBlock.local(state,m.x,m.y); }
        /** On the desk the box leans with the face plane: tilted about the panel's own horizontal axis before Create turns it onto the top side. */
        @Override public void rotate(LevelAccessor level,BlockPos pos,BlockState state,PoseStack ms) {
            direction=side(state);
            if (direction==Direction.UP) {
                float yaw=180-state.getValue(InstrumentPanelBlock.FACING).toYRot();
                ms.mulPose(Axis.YP.rotationDegrees(yaw));ms.mulPose(Axis.XP.rotationDegrees(-InstrumentPanelBlock.TILT));ms.mulPose(Axis.YP.rotationDegrees(-yaw));
            }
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
    /** A click on the mode selector, the AUTO/MANUAL toggle or the action switch. */
    public void operate(InstrumentPanelBlock.Zone zone,Player player) {
        String key;
        switch (zone) {
            case MODE -> { mode=mode.next();key=ControlText.KEY+"panel.mode";loop.reset(); player.displayClientMessage(Component.translatable(key,ControlText.mode(mode)),true); }
            case AUTO -> {
                if (auto) manual=ControlText.percent(opening);
                auto=!auto;loop.reset();
                player.displayClientMessage(Component.translatable(ControlText.KEY+"panel.operation",Component.translatable(ControlText.KEY+(auto ? "auto" : "manual"))),true);
            }
            case ACTION -> { action=action.next();loop.reset();player.displayClientMessage(Component.translatable(ControlText.KEY+"panel.action",Component.translatable(ControlText.KEY+"action."+action.name().toLowerCase(Locale.ROOT))),true); }
            default -> { return; }
        }
        changed();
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
            if (auto) target=loop.target(mode,ControlLoop.resolve(mode,action,v.supply(mode)),pv,sv);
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
        action=SmartControlPipeBlockEntity.named(Action.class,tag.getString("action"),Action.AUTO);
        pv=tag.getFloat("pv");opening=Mth.clamp(tag.getFloat("opening"),0,1);lastOpening=opening;lastPv=pv;
        status=SmartControlPipeBlockEntity.named(Status.class,tag.getString("status"),Status.STABLE);
        var id=ResourceLocation.tryParse(tag.getString("ratioFluid"));ratioFluid=id==null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
        loop.load(tag);
    }

    @Override public boolean addToGoggleTooltip(List<Component> text,boolean sneaking) {
        var k=ControlText.KEY;
        text.add(Component.translatable(k+"panel.state",Component.translatable(k+(auto ? "auto" : "manual")),ControlText.mode(mode)));
        if (!linked()) { text.add(Component.translatable(k+"panel.unlinked"));return true; }
        text.add(Component.translatable(k+"panel.values",ControlText.value(mode,pv),ControlText.value(mode,sv())));
        if (auto) text.add(Component.translatable(k+"panel.action",Component.translatable(k+"action."+action.name().toLowerCase(Locale.ROOT))));
        text.add(Component.translatable(k+"panel.command",ControlText.percent(opening)));
        text.add(Component.translatable(k+"status",ControlText.status(status)));
        text.add(ControlText.machine(level,master));
        return true;
    }
}
