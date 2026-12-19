package net.createkombinat.client;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.createmod.catnip.gui.AbstractSimiScreen;
import net.createkombinat.control.ControlLoop;
import net.createkombinat.control.ControlText;
import net.createkombinat.dcs.DcsPackets;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.dcs.Interlocks;
import net.createkombinat.dcs.PidSnapshot;
import net.createkombinat.dcs.PipeTopology;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The DCS P&ID screen of one terminal slot: the plant network's nodes as 2D symbols on a pan / zoom canvas, the pipe runs between them with flow chevrons,
 * a badge of live values under each node, and a side panel for the selected node. Edits (move, rename, rescan, terminal face) are offered only when the snapshot says {@code mayEdit}.
 */
public class PidControlScreen extends AbstractSimiScreen {
    private static final String KEY="dcs.create_kombinat.pid.";
    private static final int SIDE=150,TOP=22,NAVY=0xff0b1830,BRASS=0xffb8913f,TEXT=0xffd8ecff,MUTED=0xff8fa3bd,RED=0xffdc3c32,LINE_GREY=0xff7d8794;
    private static final float MIN_X=110,MIN_Y=82,BLOCK=6;

    private final BlockPos terminal;
    private final int slot;
    private PidSnapshot snapshot;
    private final Map<String,PidSnapshot.NodeView> views=new LinkedHashMap<>();
    private final Map<String,float[]> pos=new HashMap<>();
    private String selected,dragging;
    private boolean moved,panning,fitted;
    private float zoom=1,panX,panY;
    private int ticks;
    private int x0,y0,cx0,cy0,cx1,cy1;
    private Button rescan,show,renameButton,apply,saveToggle;
    private final Button[] presetButtons=new Button[4];
    private EditBox renameBox,valueBox,presetName;
    private ValueSlider slider;
    /** The valve setting controls hold a value the player typed or dragged, so a snapshot must not overwrite it. */
    private boolean dirty,syncing,saveMode;
    private int armed=-1,saving=-1;
    private long armUntil;
    /** Interlock authoring: the source picked for a new rule (waiting for a valve click), the rule being edited (id -1 = new) and its editor widgets. */
    private String pendingSource;
    private Interlocks.Rule draft;
    private Interlocks.Metric eMetric=Interlocks.Metric.LEVEL;
    private boolean eGt=true,eEnabled=true;
    private Button ruleAdd,metricBtn,opBtn,enBtn,ruleSave,ruleDelete,ruleCancel,ruleReset;
    private EditBox fluidBox,thrBox,tripBox;

    public PidControlScreen(BlockPos terminal,int slot) {
        super(Component.translatable(KEY+"title"));
        this.terminal=terminal;this.slot=slot;
    }

    public BlockPos terminal() { return terminal; }
    public int slot() { return slot; }
    public boolean hasSnapshot() { return snapshot!=null; }
    public String selected() { return selected; }

    @Override protected void init() {
        setWindowSize(Math.min(width,1280),Math.min(height,720));
        super.init();
        x0=(width-windowWidth)/2;y0=(height-windowHeight)/2;
        cx0=x0+4;cy0=y0+TOP+2;cx1=x0+windowWidth-SIDE-4;cy1=y0+windowHeight-4;
        int sx=x0+windowWidth-SIDE+6,sw=SIDE-12;
        rescan=addRenderableWidget(Button.builder(Component.translatable(KEY+"rescan"),b->send(new DcsPackets.Rescan(terminal,slot))).bounds(x0+windowWidth-110,y0+3,104,16).build());
        renameBox=addRenderableWidget(new EditBox(font,sx,y0+windowHeight-62,sw,16,Component.translatable(KEY+"rename")));
        renameBox.setMaxLength(12);renameBox.setFilter(s->s.matches("[A-Za-z0-9-]*"));
        renameButton=addRenderableWidget(Button.builder(Component.translatable(KEY+"rename"),b->rename()).bounds(sx,y0+windowHeight-42,sw,16).build());
        show=addRenderableWidget(Button.builder(Component.translatable(KEY+"show"),b->{ if (selected!=null) send(new DcsPackets.SetTerminalNode(terminal,slot,selected)); }).bounds(sx,y0+windowHeight-22,sw,16).build());
        int px=x0+90;
        for (int i=0;i<4;i++) {
            int index=i;
            presetButtons[i]=addRenderableWidget(Button.builder(Component.empty(),b->presetClicked(index)).bounds(px+i*40,y0+4,38,14).build());
        }
        saveToggle=addRenderableWidget(Button.builder(Component.translatable(KEY+"preset.save"),b->{ saveMode=!saveMode;armed=-1;presetName.visible=false;syncWidgets(); }).bounds(px+4*40,y0+4,30,14).build());
        presetName=addRenderableWidget(new EditBox(font,px,y0+4,4*40-2,14,Component.translatable(KEY+"preset.name")));
        presetName.setMaxLength(16);presetName.setFilter(s->s.matches("[A-Za-z0-9 _-]*"));presetName.visible=false;
        int vy=y0+TOP+105;
        slider=addRenderableWidget(new ValueSlider(sx,vy,sw));
        valueBox=addRenderableWidget(new EditBox(font,sx,vy+19,sw-50,16,Component.translatable(KEY+"set.value")));
        valueBox.setFilter(s->s.matches("[0-9.]*"));
        valueBox.setResponder(t->{ if (!syncing) { dirty=true;slider.fromBox(); } });
        apply=addRenderableWidget(Button.builder(Component.translatable(KEY+"set.apply"),b->applySetting()).bounds(sx+sw-46,vy+19,46,16).build());
        int ey=y0+TOP+30,bw=(sw-4)/3;
        ruleAdd=addRenderableWidget(Button.builder(Component.translatable(KEY+"ilk.add"),b->{ pendingSource=selected;syncWidgets(); }).bounds(sx,y0+windowHeight-82,sw,16).build());
        metricBtn=addRenderableWidget(Button.builder(Component.empty(),b->{ eMetric=Interlocks.Metric.values()[(eMetric.ordinal()+1)%4];syncWidgets(); }).bounds(sx,ey+9,sw,16).build());
        fluidBox=addRenderableWidget(new EditBox(font,sx,ey+37,sw,16,Component.translatable(KEY+"ilk.fluid")));fluidBox.setMaxLength(64);
        opBtn=addRenderableWidget(Button.builder(Component.empty(),b->{ eGt=!eGt;syncWidgets(); }).bounds(sx,ey+67,24,16).build());
        thrBox=addRenderableWidget(new EditBox(font,sx+28,ey+67,sw-28,16,Component.translatable(KEY+"ilk.threshold")));thrBox.setFilter(s->s.matches("-?[0-9.]*"));
        tripBox=addRenderableWidget(new EditBox(font,sx,ey+97,50,16,Component.translatable(KEY+"ilk.trip")));tripBox.setMaxLength(3);tripBox.setFilter(s->s.matches("[0-9]*"));
        enBtn=addRenderableWidget(Button.builder(Component.empty(),b->{ eEnabled=!eEnabled;syncWidgets(); }).bounds(sx+54,ey+97,sw-54,16).build());
        ruleSave=addRenderableWidget(Button.builder(Component.translatable(KEY+"ilk.save"),b->saveRule()).bounds(sx,ey+120,bw,16).build());
        ruleDelete=addRenderableWidget(Button.builder(Component.translatable(KEY+"ilk.delete"),b->{ if (draft.id()>=0) send(new DcsPackets.DeleteInterlock(terminal,slot,draft.id()));draft=null;syncWidgets(); }).bounds(sx+bw+2,ey+120,bw,16).build());
        ruleCancel=addRenderableWidget(Button.builder(Component.translatable(KEY+"ilk.cancel"),b->{ draft=null;syncWidgets(); }).bounds(sx+2*bw+4,ey+120,bw,16).build());
        ruleReset=addRenderableWidget(Button.builder(Component.translatable(KEY+"ilk.reset"),b->send(new DcsPackets.ResetInterlock(terminal,slot,draft.id()))).bounds(sx,ey+140,sw,16).build());
        syncWidgets();
    }

    private static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload packet) { PacketDistributor.sendToServer(packet); }

    private boolean mayEdit() { return snapshot!=null && snapshot.mayEdit(); }

    private void syncWidgets() {
        var node=selected==null ? null : views.get(selected);
        boolean editing=draft!=null;
        show.visible=node!=null && !editing;
        renameBox.visible=renameButton.visible=node!=null && mayEdit() && !editing;
        ruleAdd.visible=node!=null && mayEdit() && !editing && node.loaded() && typeOf(node)!=DeviceType.CONTROL_VALVE && snapshot.rules().size()<Interlocks.MAX_RULES;
        syncEditor();
        rescan.visible=mayEdit();
        var names=snapshot==null ? List.<PidSnapshot.PresetView>of() : snapshot.presets();
        for (int i=0;i<4;i++) {
            var name=i<names.size() ? names.get(i).name() : "";
            presetButtons[i].setMessage(armed==i ? Component.literal("! "+name) : saveMode && name.isEmpty() ? Component.literal("+ "+(i+1)) : Component.literal(name.isEmpty() ? "- "+(i+1)+" -" : name));
            presetButtons[i].active=mayEdit() && (saveMode || !name.isEmpty());
        }
        saveToggle.visible=mayEdit();saveToggle.setMessage(Component.translatable(KEY+(saveMode ? "preset.cancel" : "preset.save")));
        if (!saveMode) { presetName.visible=false;saving=-1; }
        for (var pb:presetButtons) pb.visible=!presetName.visible;
        boolean valve=node!=null && node.loaded() && typeOf(node)==DeviceType.CONTROL_VALVE;
        slider.visible=valueBox.visible=apply.visible=valve && !editing;
        if (valve) {
            boolean can=mayEdit() && !node.tripped();
            slider.active=valueBox.active=apply.active=can;
            if (!dirty) {
                slider.max=Math.max(1,node.settingMax());slider.set(node.setting());
                syncing=true;valueBox.setValue(fmt(node.setting(),node.perUnit()));syncing=false;
            }
        }
    }

    private PidSnapshot.RuleView ruleView(int id) {
        if (snapshot!=null) for (var r:snapshot.rules()) if (r.rule().id()==id) return r;
        return null;
    }

    private static String unit(Interlocks.Metric m) { return switch (m) { case TEMPERATURE -> "°C"; case PRESSURE -> " MPa"; default -> "%"; }; }

    private static Component metricName(Interlocks.Metric m) { return Component.translatable(KEY+"ilk.metric."+m.name().toLowerCase(Locale.ROOT)); }

    /** "TK-101 level > 80% → CV-101 0%". */
    private static Component describe(Interlocks.Rule r) {
        return Component.translatable(KEY+"ilk.desc",r.source(),metricName(r.metric()),r.gt() ? ">" : "<",sig(r.threshold())+unit(r.metric()),r.target(),r.tripSetting());
    }

    /** Opens the editor for an existing rule (the diamond click), or a new one when {@code rule} has id -1. */
    private void openEditor(Interlocks.Rule rule) {
        draft=rule;pendingSource=null;eMetric=rule.metric();eGt=rule.gt();eEnabled=rule.enabled();
        fluidBox.setValue(rule.fluid());thrBox.setValue(sig(rule.threshold()));tripBox.setValue(Integer.toString(rule.tripSetting()));
        syncWidgets();
    }

    /** Opens the editor of the rule with this id, if the snapshot has it. */
    public void editRule(int id) { var v=ruleView(id);if (v!=null) openEditor(v.rule()); }

    private void saveRule() {
        float thr;int trip;
        try { thr=Float.parseFloat(thrBox.getValue());trip=Integer.parseInt(tripBox.getValue()); } catch (NumberFormatException e) { return; }
        boolean conc=eMetric==Interlocks.Metric.CONCENTRATION;
        send(new DcsPackets.UpdateInterlock(terminal,slot,new Interlocks.Rule(draft.id(),draft.source(),eMetric,conc ? fluidBox.getValue().trim() : "",eGt,thr,draft.target(),Math.clamp(trip,0,100),eEnabled,false)));
        draft=null;syncWidgets();
    }

    /** The editor's widgets and the reason a reset is not possible (null when it is). */
    private String resetBlock(Interlocks.Rule rule) {
        var v=ruleView(rule.id());
        return v==null ? "unloaded" : Float.isNaN(v.reading()) ? "unloaded" : Interlocks.holds(v.rule(),v.reading()) ? "condition" : null;
    }

    private void syncEditor() {
        boolean on=draft!=null,edit=on && mayEdit();
        var view=on ? ruleView(draft.id()) : null;
        metricBtn.visible=opBtn.visible=thrBox.visible=tripBox.visible=enBtn.visible=ruleSave.visible=ruleCancel.visible=on;
        metricBtn.active=opBtn.active=thrBox.active=tripBox.active=enBtn.active=ruleSave.active=edit;
        fluidBox.visible=on && eMetric==Interlocks.Metric.CONCENTRATION;fluidBox.active=edit;
        ruleDelete.visible=on && draft.id()>=0;ruleDelete.active=edit;
        ruleReset.visible=on && view!=null && view.rule().tripped();ruleReset.active=edit && ruleReset.visible && resetBlock(view.rule())==null;
        if (!on) return;
        metricBtn.setMessage(metricName(eMetric));opBtn.setMessage(Component.literal(eGt ? ">" : "<"));
        enBtn.setMessage(Component.translatable(KEY+(eEnabled ? "ilk.enabled" : "ilk.disabled")));
    }

    private static String fmt(int stored,int perUnit) { return new BigDecimal(stored).divide(BigDecimal.valueOf(Math.max(1,perUnit))).stripTrailingZeros().toPlainString(); }

    private void applySetting() {
        var node=selected==null ? null : views.get(selected);
        if (node==null) return;
        float v;
        try { v=Float.parseFloat(valueBox.getValue()); } catch (NumberFormatException e) { return; }
        send(new DcsPackets.CommandValve(terminal,slot,selected,Math.round(v*node.perUnit())));
        dirty=false;
    }

    /** A preset button: in save mode it asks for a name, else the first click arms it and a second one within 3 s applies it. */
    void presetClicked(int index) {
        if (saveMode) {
            saving=index;presetName.visible=true;for (var pb:presetButtons) pb.visible=false;presetName.setFocused(true);setFocused(presetName);
            var name=snapshot.presets().get(index).name();
            presetName.setValue(name.isEmpty() ? "PRESET-"+(index+1) : name);
            return;
        }
        long now=System.currentTimeMillis();
        if (armed==index && now<armUntil) { send(new DcsPackets.ApplyPreset(terminal,slot,index));armed=-1; }
        else { armed=index;armUntil=now+3000; }
        syncWidgets();
    }

    private void savePreset() {
        var name=presetName.getValue().trim();
        if (saving<0 || !name.matches("[A-Za-z0-9 _-]{1,16}")) return;
        send(new DcsPackets.SavePreset(terminal,slot,saving,name));
        saveMode=false;syncWidgets();
    }

    /** The valve setting slider: stored steps 0..max, shown in the setting's units. */
    private final class ValueSlider extends AbstractSliderButton {
        int max=100;
        ValueSlider(int x,int y,int w) { super(x,y,w,16,Component.empty(),0);updateMessage(); }
        void set(int stored) { value=Mth.clamp(stored/(double) max,0,1);updateMessage(); }
        int get() { return (int) Math.round(value*max); }
        void fromBox() {
            var node=selected==null ? null : views.get(selected);
            try { if (node!=null) set(Math.round(Float.parseFloat(valueBox.getValue())*node.perUnit())); } catch (NumberFormatException e) { }
        }
        @Override protected void updateMessage() {
            var node=selected==null ? null : views.get(selected);
            setMessage(Component.literal(node==null ? "" : fmt(get(),node.perUnit())+" "+node.unit()));
        }
        @Override protected void applyValue() {
            var node=selected==null ? null : views.get(selected);
            dirty=true;
            if (node!=null) { syncing=true;valueBox.setValue(fmt(get(),node.perUnit()));syncing=false; }
        }
    }

    private void rename() {
        var tag=renameBox.getValue().toUpperCase(Locale.ROOT);
        if (selected==null || tag.isEmpty() || tag.equals(selected) || views.containsKey(tag)) return;
        send(new DcsPackets.RenameNode(terminal,slot,selected,tag));
        var at=pos.remove(selected);
        if (at!=null) pos.put(tag,at);
        selected=tag;
    }

    /** Takes a fresh snapshot: new nodes get a place, known nodes keep theirs (except the one being dragged). */
    public void accept(PidSnapshot next) {
        snapshot=next;
        views.clear();
        for (var n:next.nodes()) views.put(n.tag(),n);
        for (var n:next.nodes()) if (n.placed() && !n.tag().equals(dragging)) pos.put(n.tag(),new float[] {n.canvasX(),n.canvasY()});
        layout();
        if (selected!=null && !views.containsKey(selected)) selected=null;
        if (!fitted && !pos.isEmpty()) fit();
        syncWidgets();
    }

    /** Lays out unplaced nodes from their world X/Z (6 px per block), then nudges the loose ones apart. */
    private void layout() {
        int minX=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE;
        for (var n:views.values()) { minX=Math.min(minX,n.device().getX());minZ=Math.min(minZ,n.device().getZ()); }
        var loose=new ArrayList<String>();
        for (var n:views.values()) if (!n.placed() && !pos.containsKey(n.tag())) { pos.put(n.tag(),new float[] {(n.device().getX()-minX)*BLOCK,(n.device().getZ()-minZ)*BLOCK});loose.add(n.tag()); }
        if (loose.isEmpty()) return;
        var tags=new ArrayList<>(views.keySet());
        var home=new HashMap<String,float[]>();
        for (var t:tags) home.put(t,pos.get(t).clone());
        for (int round=0;round<200;round++) for (int i=0;i<tags.size();i++) for (int j=i+1;j<tags.size();j++) {
            var a=tags.get(i);var b=tags.get(j);
            boolean la=loose.contains(a),lb=loose.contains(b);
            if (!la && !lb) continue;
            float[] pa=pos.get(a),pb=pos.get(b);
            float dx=pb[0]-pa[0],dy=pb[1]-pa[1];
            if (Math.abs(dx)>=MIN_X || Math.abs(dy)>=MIN_Y) continue;
            // Which side b lies on is decided by where the two started, so a push never swaps them.
            float hx=home.get(b)[0]-home.get(a)[0],hy=home.get(b)[1]-home.get(a)[1];
            int axis=MIN_X-Math.abs(hx)<MIN_Y-Math.abs(hy) ? 0 : 1;
            float h=axis==0 ? hx : hy,d=axis==0 ? dx : dy,min=axis==0 ? MIN_X : MIN_Y;
            float dir=h==0 ? 1 : Math.signum(h),o=min-d*dir;
            float moveB=la && lb ? o/2 : lb ? o : 0,moveA=la && lb ? o/2 : la ? o : 0;
            pb[axis]+=dir*moveB;pa[axis]-=dir*moveA;
        }
    }

    /** Zooms and pans so every node is in view. */
    private void fit() {
        float minX=1e9f,minY=1e9f,maxX=-1e9f,maxY=-1e9f;
        for (var p:pos.values()) { minX=Math.min(minX,p[0]);maxX=Math.max(maxX,p[0]);minY=Math.min(minY,p[1]);maxY=Math.max(maxY,p[1]); }
        // The signal lanes run above the nodes.
        for (var r:snapshot.rules()) { var m=route(r.rule());if (m!=null) minY=Math.min(minY,m[1][1]+PidSymbols.H/2); }
        float bw=maxX-minX+MIN_X,bh=maxY-minY+MIN_Y+20;
        zoom=Mth.clamp(Math.min((cx1-cx0)/bw,(cy1-cy0)/bh),.5f,1.6f);
        panX=(cx1-cx0)/2f-(minX+maxX)/2*zoom;panY=(cy1-cy0)/2f-(minY+maxY)/2*zoom-8*zoom;
        fitted=true;
    }

    public void select(String tag) {
        selected=tag;dirty=false;
        if (tag!=null) renameBox.setValue(tag);
        syncWidgets();
    }

    @Override public void tick() {
        super.tick();
        if (armed>=0 && System.currentTimeMillis()>=armUntil) { armed=-1;syncWidgets(); }
        if (ticks++%10==0) send(new DcsPackets.RequestSnapshot(terminal,slot));
    }

    @Override protected void renderWindowBackground(GuiGraphics g,int mouseX,int mouseY,float partialTicks) {
        g.fill(0,0,width,height,0xff050b16);
        g.fill(x0,y0,x0+windowWidth,y0+windowHeight,NAVY);
        frame(g,x0,y0,x0+windowWidth,y0+windowHeight,BRASS);
        frame(g,x0+2,y0+2,x0+windowWidth-2,y0+windowHeight-2,0xff3d3320);
    }

    private static void frame(GuiGraphics g,int x1,int y1,int x2,int y2,int color) {
        g.fill(x1,y1,x2,y1+1,color);g.fill(x1,y2-1,x2,y2,color);g.fill(x1,y1,x1+1,y2,color);g.fill(x2-1,y1,x2,y2,color);
    }

    @Override protected void renderWindow(GuiGraphics g,int mouseX,int mouseY,float partialTicks) {
        g.fill(x0+3,y0+3,x0+windowWidth-3,y0+TOP,0xff12254a);
        g.fill(x0+3,y0+TOP,x0+windowWidth-3,y0+TOP+1,BRASS);
        g.drawString(font,Component.literal(snapshot==null ? "" : snapshot.networkName()).withStyle(ChatFormatting.BOLD),x0+9,y0+7,0xffe8c872,false);
        
        if (snapshot==null) { g.drawCenteredString(font,Component.translatable(KEY+"loading"),(cx0+cx1)/2,(cy0+cy1)/2,MUTED);return; }
        canvas(g);
        panel(g);
    }

    private void canvas(GuiGraphics g) {
        g.enableScissor(cx0,cy0,cx1,cy1);
        g.fill(cx0,cy0,cx1,cy1,0xff091428);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(cx0+panX,cy0+panY,0);
        pose.scale(zoom,zoom,1);
        int step=40;
        float left=-panX/zoom,top=-panY/zoom,right=left+(cx1-cx0)/zoom,bottom=top+(cy1-cy0)/zoom;
        for (int gx=Mth.floor(left/step)*step;gx<right;gx+=step) for (int gy=Mth.floor(top/step)*step;gy<bottom;gy+=step) g.fill(gx,gy,gx+1,gy+1,0xff1b2c4d);
        long now=System.currentTimeMillis();
        for (var e:snapshot.edges()) edge(g,e,now);
        for (var r:snapshot.rules()) signal(g,r.rule(),now);
        for (var n:views.values()) symbol(g,n,now);
        for (var n:views.values()) badge(g,n,now);
        for (var r:snapshot.rules()) diamond(g,r.rule(),now);
        pose.popPose();
        var trips=snapshot.rules().stream().filter(r->r.rule().tripped() && r.rule().enabled()).map(r->describe(r.rule())).toList();
        int bannerH=trips.isEmpty() ? 0 : 14;
        if (bannerH>0) {
            var text=Component.translatable(KEY+"ilk.banner");
            for (int i=0;i<trips.size();i++) text.append(Component.literal(i==0 ? " " : " / ")).append(trips.get(i));
            g.fill(cx0,cy0,cx1,cy0+bannerH,0xe0a01c18);
            g.drawString(font,net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(text,cx1-cx0-8)),cx0+4,cy0+3,0xffffffff,false);
        }
        if (pendingSource!=null) g.drawString(font,Component.translatable(KEY+"ilk.pick",pendingSource),cx0+6,cy0+bannerH+6,0xff3cd3e8,false);
        g.drawString(font,Component.translatable(KEY+"zoom",Math.round(zoom*100)),cx0+6,cy1-12,MUTED,false);
        if (armed>=0) g.drawString(font,Component.translatable(KEY+"preset.confirm"),cx0+6,cy0+bannerH+(pendingSource!=null ? 18 : 6),0xffe2b93b,false);
        g.disableScissor();
        frame(g,cx0-1,cy0-1,cx1+1,cy1+1,0xff2a3d63);
    }

    private static final int CYAN=0xff3cd3e8,SIGNAL_LANE=24;

    private int signalColor(Interlocks.Rule r,long now) { return r.tripped() && r.enabled() ? now/350%2==0 ? RED : 0xff6b1d1a : r.enabled() ? CYAN : LINE_GREY; }

    /** The ISA electric signal from a rule's source to its valve, routed like a P&ID: up from the source, along a lane above both nodes, down to the actuator. Null when a node is unplaced. */
    private int[][] route(Interlocks.Rule r) {
        float[] a=pos.get(r.source()),b=pos.get(r.target());
        if (a==null || b==null) return null;
        int idx=0;
        for (var v:snapshot.rules()) { if (v.rule().id()==r.id()) break;idx++; }
        int top=Math.round(Math.min(a[1],b[1]))-PidSymbols.H/2,lane=top-SIGNAL_LANE-8*(idx%6);
        int ax=Math.round(a[0]),bx=Math.round(b[0]);
        return new int[][] {{ax,Math.round(a[1])-PidSymbols.H/2},{ax,lane},{bx,lane},{bx,Math.round(b[1])-PidSymbols.H/2}};
    }

    private void signal(GuiGraphics g,Interlocks.Rule r,long now) {
        var pts=route(r);
        if (pts==null) return;
        int color=signalColor(r,now);
        float total=0;
        for (int i=0;i<3;i++) total+=Math.abs(pts[i+1][0]-pts[i][0])+Math.abs(pts[i+1][1]-pts[i][1]);
        for (int s=0;s<total;s++) if (s%8<4) { var p=at(pts,s);g.fill(p[0],p[1],p[0]+1,p[1]+1,color); }
    }

    private float[] mid(Interlocks.Rule r) {
        var p=route(r);
        return p==null ? null : new float[] {(p[1][0]+p[2][0])/2f,p[1][1]};
    }

    /** The small diamond with an "I" at the middle of the signal line. */
    private void diamond(GuiGraphics g,Interlocks.Rule r,long now) {
        var m=mid(r);
        if (m==null) return;
        int cx=Math.round(m[0]),cy=Math.round(m[1]),color=signalColor(r,now);
        for (int dy=-7;dy<=7;dy++) { int w=7-Math.abs(dy);g.fill(cx-w,cy+dy,cx+w+1,cy+dy+1,0xff0b1830); }
        for (int dy=-7;dy<=7;dy++) { int w=7-Math.abs(dy);g.fill(cx-w,cy+dy,cx-w+1,cy+dy+1,color);g.fill(cx+w,cy+dy,cx+w+1,cy+dy+1,color); }
        g.fill(cx-3,cy-7,cx+4,cy-6,color);g.fill(cx-3,cy+7,cx+4,cy+8,color);
        if (draft!=null && draft.id()==r.id()) frame(g,cx-9,cy-9,cx+10,cy+10,BRASS);
        g.drawString(font,"I",cx-2,cy-4,color,false);
    }

    private Interlocks.Rule diamondAt(double mx,double my) {
        double cx=(mx-cx0-panX)/zoom,cy=(my-cy0-panY)/zoom;
        for (var v:snapshot.rules()) { var m=mid(v.rule());if (m!=null && Math.abs(cx-m[0])+Math.abs(cy-m[1])<=9) return v.rule(); }
        return null;
    }

    private int fluidColor(String fluid) {
        if (fluid.isEmpty()) return LINE_GREY;
        var f=BuiltInRegistries.FLUID.get(ResourceLocation.parse(fluid));
        if (f==net.minecraft.world.level.material.Fluids.EMPTY) return LINE_GREY;
        int tint=IClientFluidTypeExtensions.of(f).getTintColor()|0xff000000;
        return tint==0xffffffff ? 0xffe8e8e8 : tint;
    }

    /** One pipe run: horizontal from the first node's centre, then vertical to the second's, with dashes if unverified and chevrons along the flow. */
    private void edge(GuiGraphics g,PipeTopology.Edge e,long now) {
        float[] a=pos.get(e.from()),b=pos.get(e.to());
        if (a==null || b==null) return;
        int color=fluidColor(e.fluid());
        int ax=Math.round(a[0]),ay=Math.round(a[1]),bx=Math.round(b[0]),by=Math.round(b[1]);
        int[][] pts={{ax,ay},{bx,ay},{bx,by}};
        float total=0;
        for (int i=0;i<2;i++) total+=Math.abs(pts[i+1][0]-pts[i][0])+Math.abs(pts[i+1][1]-pts[i][1]);
        for (int s=0;s<total;s++) {
            if (e.unverified() && s%10>=6) continue;
            var p=at(pts,s);
            g.fill(p[0]-1,p[1]-1,p[0]+1,p[1]+1,color);
        }
        if (e.direction()==0) return;
        float shift=(now/40%24);
        for (float s=shift;s<total;s+=24) {
            var p=at(pts,s);var q=at(pts,s+1);
            int dx=Integer.signum(q[0]-p[0])*e.direction(),dy=Integer.signum(q[1]-p[1])*e.direction();
            if (dx==0 && dy==0) continue;
            for (int k=0;k<4;k++) { int px=p[0]-dx*k+dy*k,py=p[1]-dy*k+dx*k,qx=p[0]-dx*k-dy*k,qy=p[1]-dy*k-dx*k;g.fill(px,py,px+2,py+2,0xffffffff);g.fill(qx,qy,qx+2,qy+2,0xffffffff); }
        }
    }

    private static int[] at(int[][] pts,float s) {
        for (int i=0;i<pts.length-1;i++) {
            float len=Math.abs(pts[i+1][0]-pts[i][0])+Math.abs(pts[i+1][1]-pts[i][1]);
            if (s<=len || i==pts.length-2) {
                float f=len==0 ? 0 : Math.min(s,len)/len;
                return new int[] {Math.round(pts[i][0]+(pts[i+1][0]-pts[i][0])*f),Math.round(pts[i][1]+(pts[i+1][1]-pts[i][1])*f)};
            }
            s-=len;
        }
        return pts[0];
    }

    private static DeviceType typeOf(PidSnapshot.NodeView n) {
        try { return DeviceType.valueOf(n.type()); } catch (IllegalArgumentException e) { return DeviceType.EQUIPMENT; }
    }

    private void symbol(GuiGraphics g,PidSnapshot.NodeView n,long now) {
        var p=pos.get(n.tag());
        if (p==null) return;
        int x=Math.round(p[0])-PidSymbols.W/2,y=Math.round(p[1])-PidSymbols.H/2;
        var type=typeOf(n);
        if (n.tag().equals(selected)) frame(g,x-3,y-3,x+PidSymbols.W+3,y+PidSymbols.H+3,BRASS);
        PidSymbols.draw(g,type,x,y,n.level(),n.opening(),n.loaded());
        if (n.alarm() && now/350%2==0) frame(g,x-6,y-6,x+PidSymbols.W+6,y+PidSymbols.H+6,RED);
        if (n.loaded() && (type==DeviceType.CONTROL_VALVE || type==DeviceType.PUMP || type==DeviceType.PIPE_SENSOR)) {
            var level=minecraft.level;
            if (level!=null) {
                var stack=new ItemStack(level.getBlockState(n.device()).getBlock());
                if (!stack.isEmpty()) {
                    g.pose().pushPose();g.pose().translate(x+PidSymbols.W+2,y+2,0);g.pose().scale(.75f,.75f,1);
                    g.renderItem(stack,0,0);
                    g.pose().popPose();
                }
            }
        }
        if (type==DeviceType.PIPE_SENSOR) g.drawCenteredString(font,"FT",x+16,y+16,n.loaded() ? TEXT : MUTED);
    }

    private static String sig(float v) { return v==0 ? "0" : new BigDecimal(v).round(new MathContext(3)).stripTrailingZeros().toPlainString(); }

    private static String modeFull(PidSnapshot.NodeView n) {
        return switch (n.link()) { case "LOCAL" -> "LOCAL"; case "REMOTE" -> n.auto() ? "PANEL-AUTO" : "PANEL-MAN"; default -> "MAN"; };
    }

    private static String modeBadge(String link) {
        return switch (link) { case "LOCAL" -> "LOCAL"; case "REMOTE" -> "PANEL"; default -> "MAN"; };
    }

    /** The tag and live values under a node, on an opaque plate so a pipe running behind it stays readable. */
    private void badge(GuiGraphics g,PidSnapshot.NodeView n,long now) {
        var p=pos.get(n.tag());
        if (p==null) return;
        var lines=new ArrayList<Component>();
        lines.add(Component.literal(n.tag()).withStyle(ChatFormatting.BOLD));
        if (!n.loaded()) lines.add(Component.translatable(KEY+"unloaded"));
        else if (typeOf(n)==DeviceType.CONTROL_VALVE) lines.add(Component.translatable(KEY+"badge.opening",Math.round(n.opening()*100)).append(" "+modeBadge(n.link())));
        else {
            var tp=Component.empty();
            if (!Float.isNaN(n.temperatureC())) tp.append(Component.translatable(KEY+"badge.temp",Math.round(n.temperatureC())));
            if (!Float.isNaN(n.pressureMPa())) tp.append(Component.literal(" ")).append(Component.translatable(KEY+"badge.pressure",sig(n.pressureMPa())));
            if (!tp.getSiblings().isEmpty()) lines.add(tp);
            if (!Float.isNaN(n.level())) lines.add(Component.translatable(KEY+"badge.level",Math.round(n.level()*100)));
        }
        int w=0;
        for (var l:lines) w=Math.max(w,font.width(l));
        int x=Math.round(p[0])-w/2,y=Math.round(p[1])+PidSymbols.H/2+4,h=lines.size()*10+2;
        g.fill(x-3,y-1,x+w+3,y+h,0xee0b1830);
        boolean red=n.alarm() && now/350%2==0;
        frame(g,x-3,y-1,x+w+3,y+h,red ? RED : 0xff2a3d63);
        for (int i=0;i<lines.size();i++) g.drawString(font,lines.get(i),Math.round(p[0])-font.width(lines.get(i))/2,y+1+i*10,!n.loaded() ? MUTED : i==0 ? 0xffe8c872 : TEXT,false);
    }

    private void editorPanel(GuiGraphics g,int tx) {
        int ty=y0+TOP+8,ey=y0+TOP+30;
        g.drawString(font,Component.translatable(KEY+"ilk.title").withStyle(ChatFormatting.BOLD),tx,ty,0xffe8c872,false);
        g.drawString(font,Component.literal(draft.source()+" → "+draft.target()),tx,ty+11,CYAN,false);
        g.drawString(font,Component.translatable(KEY+"ilk.metric"),tx,ey,MUTED,false);
        if (eMetric==Interlocks.Metric.CONCENTRATION) g.drawString(font,Component.translatable(KEY+"ilk.fluid"),tx,ey+28,MUTED,false);
        var v=ruleView(draft.id());
        var reading=v==null || Float.isNaN(v.reading()) ? "-" : sig(v.reading())+unit(eMetric);
        g.drawString(font,Component.translatable(KEY+"ilk.threshold",reading),tx,ey+58,MUTED,false);
        g.drawString(font,Component.translatable(KEY+"ilk.trip"),tx,ey+88,MUTED,false);
        if (v!=null && v.rule().tripped()) {
            g.drawString(font,Component.translatable(KEY+"ilk.tripped"),tx,ey+162,RED,false);
            var block=resetBlock(v.rule());
            if (block!=null) g.drawString(font,Component.translatable(KEY+"ilk.reset."+block),tx,ey+173,0xffe2b93b,false);
        }
    }

    private void panel(GuiGraphics g) {
        int px=x0+windowWidth-SIDE;
        g.fill(px,y0+TOP+1,x0+windowWidth-3,y0+windowHeight-3,0xff0e1d3a);
        g.fill(px,y0+TOP+1,px+1,y0+windowHeight-3,0xff2a3d63);
        var n=selected==null ? null : views.get(selected);
        int tx=px+8,y=y0+TOP+8;
        if (draft!=null) { editorPanel(g,tx);return; }
        if (n==null) {
            g.drawWordWrap(font,Component.translatable(KEY+"nothing_selected"),tx,y,SIDE-16,MUTED);
            if (snapshot!=null && !snapshot.mayEdit()) g.drawWordWrap(font,Component.translatable(KEY+"read_only"),tx,y+40,SIDE-16,0xffe2b93b);
            return;
        }
        g.drawString(font,Component.literal(n.tag()).withStyle(ChatFormatting.BOLD),tx,y,0xffe8c872,false);y+=12;
        g.drawString(font,Component.translatable("dcs.create_kombinat.type."+n.type().toLowerCase(Locale.ROOT)),tx,y,TEXT,false);y+=14;
        g.drawWordWrap(font,Component.translatable(KEY+"device",n.device().toShortString()),tx,y,SIDE-16,MUTED);y+=20;
        if (!n.loaded()) { g.drawString(font,Component.translatable(KEY+"unloaded"),tx,y,0xffe2b93b,false);return; }
        if (typeOf(n)==DeviceType.CONTROL_VALVE) {
            g.drawString(font,Component.translatable(KEY+"opening",Math.round(n.opening()*100)),tx,y,TEXT,false);y+=11;
            g.drawString(font,Component.translatable(KEY+"mode",modeFull(n)),tx,y,TEXT,false);y+=11;
            ControlLoop.Status status=null;
            try { status=ControlLoop.Status.valueOf(n.status().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { }
            if (status!=null) g.drawString(font,ControlText.status(status),tx,y,n.alarm() ? RED : TEXT,false);
            if (n.tripped()) g.drawString(font,Component.translatable(KEY+"tripped"),tx,y+11,RED,false);
            g.drawString(font,"OPENING".equals(n.settingKind()) ? Component.translatable(KEY+"set.opening") : Component.translatable(KEY+"set.sv",n.unit()),tx,y0+TOP+94,0xffe8c872,false);
            if (!mayEdit()) g.drawWordWrap(font,Component.translatable(KEY+"read_only"),tx,y0+TOP+146,SIDE-16,0xffe2b93b);
            return;
        }
        if (!Float.isNaN(n.temperatureC())) { g.drawString(font,Component.translatable(KEY+"temperature",Math.round(n.temperatureC())),tx,y,TEXT,false);y+=11; }
        if (!Float.isNaN(n.pressureMPa())) { g.drawString(font,Component.translatable(KEY+"pressure",sig(n.pressureMPa())),tx,y,TEXT,false);y+=11; }
        if (!Float.isNaN(n.level())) { g.drawString(font,Component.translatable(KEY+"level",Math.round(n.level()*100)),tx,y,TEXT,false);y+=11; }
        g.drawString(font,n.running() ? Component.translatable(KEY+"running") : Component.translatable(KEY+"stopped",n.status()),tx,y,n.alarm() ? RED : n.running() ? 0xff3cb46e : MUTED,false);
    }

    private String nodeAt(double mx,double my) {
        double cx=(mx-cx0-panX)/zoom,cy=(my-cy0-panY)/zoom;
        String hit=null;
        for (var n:views.values()) {
            var p=pos.get(n.tag());
            if (p!=null && Math.abs(cx-p[0])<=PidSymbols.W/2+4 && Math.abs(cy-p[1])<=PidSymbols.H/2+4) hit=n.tag();
        }
        return hit;
    }

    private boolean inCanvas(double mx,double my) { return mx>=cx0 && mx<cx1 && my>=cy0 && my<cy1; }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (super.mouseClicked(mx,my,button)) return true;
        if (snapshot==null || !inCanvas(mx,my)) return false;
        var hit=nodeAt(mx,my);
        moved=false;
        if (button==0 && pendingSource!=null && hit!=null && typeOf(views.get(hit))==DeviceType.CONTROL_VALVE) { openEditor(new Interlocks.Rule(-1,pendingSource,Interlocks.Metric.LEVEL,"",true,50,hit,0,true,false));return true; }
        if (button==0 && hit==null && diamondAt(mx,my) instanceof Interlocks.Rule rule) { openEditor(rule);return true; }
        if (pendingSource!=null) { pendingSource=null;syncWidgets(); }
        if (button==0 && hit!=null) { select(hit);if (mayEdit()) dragging=hit;else panning=true;return true; }
        if (button==0 || button==1) { panning=true;if (button==0) select(null);return true; }
        return false;
    }

    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if (dragging!=null) {
            var p=pos.get(dragging);
            if (p!=null) { p[0]=Mth.clamp(p[0]+(float) (dx/zoom),-4096,4096);p[1]=Mth.clamp(p[1]+(float) (dy/zoom),-4096,4096);moved=true; }
            return true;
        }
        if (panning) { panX+=(float) dx;panY+=(float) dy;return true; }
        return super.mouseDragged(mx,my,button,dx,dy);
    }

    @Override public boolean mouseReleased(double mx,double my,int button) {
        if (dragging!=null) {
            var p=pos.get(dragging);
            if (moved && p!=null) send(new DcsPackets.UpdateNodeLayout(terminal,slot,dragging,p[0],p[1]));
            dragging=null;
        }
        panning=false;
        return super.mouseReleased(mx,my,button);
    }

    @Override public boolean mouseScrolled(double mx,double my,double sx,double sy) {
        if (!inCanvas(mx,my) || sy==0) return super.mouseScrolled(mx,my,sx,sy);
        float next=Mth.clamp(zoom*(sy>0 ? 1.15f : 1/1.15f),.5f,3f);
        float rx=(float) (mx-cx0),ry=(float) (my-cy0);
        panX=rx-(rx-panX)*next/zoom;panY=ry-(ry-panY)*next/zoom;zoom=next;
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (presetName!=null && presetName.visible && presetName.isFocused() && (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)) { savePreset();return true; }
        if (valueBox!=null && valueBox.visible && valueBox.isFocused() && (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)) { applySetting();return true; }
        if (renameBox!=null && renameBox.isFocused() && (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)) { rename();return true; }
        return super.keyPressed(key,scan,modifiers);
    }
}
