package net.createkombinat.client;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.createkombinat.block.entity.InstrumentBoardBlockEntity;
import net.createkombinat.dcs.DeviceType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;

/** The engineer's goggles on an instrument board: the gauge under the crosshair shows what the goggles show on its device itself, or, when the device is not loaded, a summary of the synced values. */
public final class GraphicPanelHover {
    private static final String KEY="gp.create_kombinat.";
    private GraphicPanelHover() { }

    public static boolean tooltip(InstrumentBoardBlockEntity panel,List<Component> lines,boolean shift) {
        var screen=panel.controllerBE();
        var mc=Minecraft.getInstance();
        if (screen==null || mc.level==null || !(mc.hitResult instanceof BlockHitResult hit)) return false;
        int index=screen.nodeAt(hit.getLocation());
        if (index<0) return false;
        var node=screen.nodes.get(index);
        lines.add(Component.literal(node.info.tag()).withStyle(ChatFormatting.GOLD).append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)).append(mc.level.getBlockState(node.info.root()).getBlock().getName().copy().withStyle(ChatFormatting.WHITE)));
        var device=node.loaded ? mc.level.getBlockEntity(node.info.root()) : null;
        boolean standby=node.info.type()==DeviceType.HEAT_EXCHANGER && node.status.equals("standby");
        if (!standby && device instanceof com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation goggles) {
            var own=new ArrayList<Component>();
            if (goggles.addToGoggleTooltip(own,shift)) lines.addAll(own);
            if (node.pull) lines.add(Component.translatable(KEY+(node.state==1 ? "requesting" : "satisfied"),node.restart,node.target).withStyle(node.state==1 ? ChatFormatting.BLUE : ChatFormatting.GREEN));
            if (node.estop) lines.add(Component.translatable(KEY+"node.estop_on").withStyle(ChatFormatting.RED));
            return true;
        }
        GoggleSpec.Readout readout=null;
        if (device!=null) {
            var source=GoggleSpec.source(device);
            readout=source!=null ? source.readout() : device instanceof FluidTankBlockEntity tank ? GoggleSpec.tank(tank.getControllerBE()) : null;
        }
        if (standby && readout!=null && !readout.running() && InstrumentBoardBlockEntity.GraphNode.normalExchangeWait(readout.status())) {
            readout=new GoggleSpec.Readout(false,node.status,readout.statusText(),readout.superheat(),readout.process(),readout.percent(),readout.tanks(),readout.items(),
                readout.kelvin(),readout.pascal(),readout.needKelvin(),readout.needPascal(),readout.equipment(),readout.structure(),readout.meter(),readout.rate(),readout.hint());
        }
        if (readout==null) {
            if (!node.loaded) { lines.add(Component.translatable(KEY+"unloaded").withStyle(ChatFormatting.GRAY));return true; }
            String status=node.status.isEmpty() ? node.running ? "running" : "idle" : node.status;
            readout=GoggleSpec.readout(node.running,status,GoggleSpec.statusText(status),null,-1,List.of(),Float.isNaN(node.tempC) ? Double.NaN : node.tempC+273.15,Float.isNaN(node.pressureMPa) ? Double.NaN : node.pressureMPa*1e6,null,null);
            var body=new ArrayList<Component>();
            GoggleSpec.render(body,readout,shift);
            lines.addAll(body);
            if (!Float.isNaN(node.fill)) lines.add(Component.translatable(KEY+"fill",String.format(Locale.ROOT,"%.0f",node.fill*100)).withStyle(ChatFormatting.GRAY));
        } else {
            var body=new ArrayList<Component>();
            GoggleSpec.render(body,readout,shift);
            lines.addAll(body);
        }
        if (node.pull) lines.add(Component.translatable(KEY+(node.state==1 ? "requesting" : "satisfied"),node.restart,node.target).withStyle(node.state==1 ? ChatFormatting.BLUE : ChatFormatting.GREEN));
        if (node.estop) lines.add(Component.translatable(KEY+"node.estop_on").withStyle(ChatFormatting.RED));
        return true;
    }
}
