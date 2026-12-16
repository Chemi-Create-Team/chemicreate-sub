package net.createplant.client;

import net.createmod.catnip.gui.AbstractSimiScreen;
import net.createplant.block.entity.ProcessGraphicPanelBlockEntity;
import net.createplant.dcs.DcsPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The small settings popup of one graphic panel node (owner exception to the GUI-less rule, spec 5.2): target level, restart threshold, pull mode and emergency stop.
 * The server checks everything again; this screen only keeps the restart threshold below the target.
 */
public class GraphicNodeScreen extends AbstractSimiScreen {
    private static final String KEY="gp.create_refinery_n_reactors.node.";
    private static final int W=190,BRASS=0xffb8913f,NAVY=0xff0b1830,TEXT=0xffd8ecff,RED=0xffff6a60;
    private final BlockPos controller;
    private final int index;
    private int target=80,restart=30,x0,y0,h;
    private boolean pull,estop,vessel;
    private String title="";
    private Button apply;

    private GraphicNodeScreen(BlockPos controller,int index) { this.controller=controller;this.index=index; }

    public static void open(BlockPos controller,int index) { Minecraft.getInstance().setScreen(new GraphicNodeScreen(controller,index)); }

    private ProcessGraphicPanelBlockEntity.GraphNode node() {
        var level=Minecraft.getInstance().level;
        return level!=null && level.getBlockEntity(controller) instanceof ProcessGraphicPanelBlockEntity be && index<be.nodes.size() ? be.nodes.get(index) : null;
    }

    @Override protected void init() {
        var node=node();
        if (node==null) { onClose();return; }
        target=node.target;restart=node.restart;pull=node.pull;estop=node.estop;vessel=node.vessel();
        title=node.info.tag()+" · "+Minecraft.getInstance().level.getBlockState(node.info.root()).getBlock().getName().getString();
        h=vessel ? 138 : 76;
        setWindowSize(W,h);
        super.init();
        x0=(width-W)/2;y0=(height-h)/2;
        int y=y0+24;
        if (vessel) {
            addRenderableWidget(new Percent(x0+10,y,W-20,"target",target,v->{ target=v;check(); }));
            addRenderableWidget(new Percent(x0+10,y+22,W-20,"restart",restart,v->{ restart=v;check(); }));
            addRenderableWidget(toggle(x0+10,y+44,"pull",pull,v->pull=v));
            y+=66;
        }
        addRenderableWidget(toggle(x0+10,y,"estop",estop,v->estop=v));
        apply=addRenderableWidget(Button.builder(Component.translatable(KEY+"apply"),b->{
            PacketDistributor.sendToServer(new DcsPackets.GraphicNodeSettings(controller,index,target,restart,pull && vessel,estop));onClose();
        }).bounds(x0+10,y0+h-26,W-20,18).build());
        check();
    }

    private void check() { if (apply!=null) apply.active=!vessel || restart<target; }

    private Button toggle(int x,int y,String key,boolean on,java.util.function.Consumer<Boolean> set) {
        boolean[] state={on};
        return Button.builder(label(key,on),b->{ state[0]=!state[0];set.accept(state[0]);b.setMessage(label(key,state[0])); }).bounds(x,y,W-20,18).build();
    }

    private static Component label(String key,boolean on) { return Component.translatable(KEY+key).append(": ").append(Component.translatable(KEY+(on ? "on" : "off"))); }

    @Override protected void renderWindowBackground(GuiGraphics g,int mouseX,int mouseY,float partialTicks) {
        g.fill(x0,y0,x0+W,y0+h,NAVY);
        g.fill(x0,y0,x0+W,y0+1,BRASS);g.fill(x0,y0+h-1,x0+W,y0+h,BRASS);g.fill(x0,y0,x0+1,y0+h,BRASS);g.fill(x0+W-1,y0,x0+W,y0+h,BRASS);
    }

    @Override protected void renderWindow(GuiGraphics g,int mouseX,int mouseY,float partialTicks) {
        g.drawString(font,title,x0+10,y0+8,0xffe8c872,false);
        if (vessel && restart>=target) g.drawString(font,Component.translatable(KEY+"invalid"),x0+10,y0+h-38,RED,false);
    }

    /** A 0..100 % slider. */
    private static final class Percent extends AbstractSliderButton {
        private final String key;
        private final java.util.function.IntConsumer set;
        Percent(int x,int y,int w,String key,int value,java.util.function.IntConsumer set) { super(x,y,w,18,Component.empty(),value/100.0);this.key=key;this.set=set;updateMessage(); }
        @Override protected void updateMessage() { setMessage(Component.translatable(KEY+key,(int)Math.round(value*100))); }
        @Override protected void applyValue() { set.accept((int)Math.round(Mth.clamp(value,0,1)*100)); }
    }
}
