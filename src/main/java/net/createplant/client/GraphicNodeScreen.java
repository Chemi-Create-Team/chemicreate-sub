package net.createplant.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import net.createmod.catnip.gui.AbstractSimiScreen;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.createplant.block.entity.InstrumentBoardBlockEntity;
import net.createplant.dcs.DcsPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The small settings popup, drawn like Create's factory gauge screen, of one graphic panel node (owner exception to the GUI-less rule, spec 5.2): target level, restart threshold, pull mode and emergency stop.
 * The server checks everything again; this screen only keeps the restart threshold below the target.
 */
public class GraphicNodeScreen extends AbstractSimiScreen {
    private static final String KEY="gp.create_refinery_n_reactors.node.";
    private static final int RED=0xffd03a30,INK=0xff555555;
    private final BlockPos controller;
    private final int index;
    private int target=80,restart=30;
    private boolean pull,estop,vessel;
    private String title="";
    private ItemStack icon=ItemStack.EMPTY;
    private IconButton apply;

    private GraphicNodeScreen(BlockPos controller,int index) { this.controller=controller;this.index=index; }

    public static void open(BlockPos controller,int index) { Minecraft.getInstance().setScreen(new GraphicNodeScreen(controller,index)); }

    private InstrumentBoardBlockEntity.GraphNode node() {
        var level=Minecraft.getInstance().level;
        return level!=null && level.getBlockEntity(controller) instanceof InstrumentBoardBlockEntity be && index<be.nodes.size() ? be.nodes.get(index) : null;
    }

    @Override protected void init() {
        var node=node();
        if (node==null) { onClose();return; }
        target=node.target;restart=node.restart;pull=node.pull;estop=node.estop;vessel=node.vessel();
        title=node.info.tag();icon=new ItemStack(node.info.item());
        setWindowSize(AllGuiTextures.FACTORY_GAUGE_BOTTOM.getWidth(),AllGuiTextures.FACTORY_GAUGE_RESTOCK.getHeight()+AllGuiTextures.FACTORY_GAUGE_BOTTOM.getHeight());
        super.init();
        clearWidgets();
        int x=guiLeft,y=guiTop;
        if (vessel) {
            addRenderableWidget(new ScrollInput(x+122,y+7,64,16).withRange(0,101).titled(Component.translatable(KEY+"target_title")).setState(target).calling(v->{ target=v;check(); }));
            addRenderableWidget(new ScrollInput(x+122,y+27,64,16).withRange(0,101).titled(Component.translatable(KEY+"restart_title")).setState(restart).calling(v->{ restart=v;check(); }));
            addRenderableWidget(toggle(x+31,y+7,AllIcons.I_ACTIVE,"pull",pull,v->pull=v));
        }
        addRenderableWidget(toggle(x+31,y+27,AllIcons.I_STOP,"estop",estop,v->estop=v));
        apply=new IconButton(x+AllGuiTextures.FACTORY_GAUGE_BOTTOM.getWidth()-33,y+windowHeight-25,AllIcons.I_CONFIRM);
        apply.withCallback(()->{
            PacketDistributor.sendToServer(new DcsPackets.GraphicNodeSettings(controller,index,target,restart,pull && vessel,estop));onClose();
        });
        apply.setToolTip(Component.translatable(KEY+"apply"));
        addRenderableWidget(apply);
        check();
    }

    private void check() { if (apply!=null) apply.active=!vessel || restart<target; }

    private IconButton toggle(int x,int y,AllIcons icon,String key,boolean on,java.util.function.Consumer<Boolean> set) {
        boolean[] state={on};
        IconButton b=new IconButton(x,y,icon);
        b.green=on;b.setToolTip(label(key,on));
        b.withCallback(()->{ state[0]=!state[0];set.accept(state[0]);b.green=state[0];b.setToolTip(label(key,state[0])); });
        return b;
    }

    private static Component label(String key,boolean on) { return Component.translatable(KEY+key).append(": ").append(Component.translatable(KEY+(on ? "on" : "off"))); }

    @Override protected void renderWindow(GuiGraphics g,int mouseX,int mouseY,float partialTicks) {
        int x=guiLeft,y=guiTop,top=AllGuiTextures.FACTORY_GAUGE_RESTOCK.getHeight();
        AllGuiTextures.FACTORY_GAUGE_RESTOCK.render(g,x,y);
        AllGuiTextures.FACTORY_GAUGE_BOTTOM.render(g,x,y+top);
        // The gauge's bar has its timer, its address box and a second button baked in; this screen has none of them, so they are painted over in the bar's grey.
        g.fill(x+52,y+top+35,x+127,y+top+59,0xffc6c6c6);
        g.fill(x+143,y+top+35,x+164,y+top+59,0xffc6c6c6);
        GuiGameElement.of(icon).scale(2.0).at(0.0F,0.0F,-200.0F).render(g,x+80,y+4);
        g.drawString(font,title,x+40,y+windowHeight-50,INK,false);
        if (vessel) {
            for (int i=0;i<2;i++) {
                g.fill(x+122,y+7+20*i,x+186,y+23+20*i,0xff3b2d22);
                g.drawCenteredString(font,Component.translatable(KEY+(i==0 ? "target_short" : "restart_short"),i==0 ? target : restart),x+154,y+11+20*i,0xffffffff);
            }
            if (restart>=target) g.drawString(font,Component.translatable(KEY+"invalid"),x+12,y+windowHeight-20,RED,false);
        }
    }
}
