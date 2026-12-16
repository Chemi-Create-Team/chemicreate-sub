package net.createplant.dcs;

import java.util.ArrayList;
import java.util.List;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.createplant.client.GoggleSpec;
import net.createplant.control.ProcessMeasurement;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What the P&ID screen draws: the network's nodes with their live values, and the pipe edges between them. */
public record PidSnapshot(String networkName,boolean mayEdit,List<NodeView> nodes,List<PipeTopology.Edge> edges) {
    public static final int MAX_NODES=64;
    /** Status words of a stopped machine that mean a fault ({@link GoggleSpec#word} keeps these as they are); every other stop is just waiting. */
    private static final List<String> FAULTS=List.of("fouled","blocked","frozen");

    /** One node. Values are NaN while {@code loaded} is false; valve fields are NaN / "" on other nodes. {@code status} is a word or a lang key. */
    public record NodeView(String tag,String type,BlockPos device,float canvasX,float canvasY,boolean placed,boolean loaded,float temperatureC,float pressureMPa,float level,
        boolean running,boolean alarm,String status,float opening,String link,float flowRate) { }

    public static final StreamCodec<RegistryFriendlyByteBuf,PidSnapshot> CODEC=StreamCodec.of((buf,s)->s.write(buf),PidSnapshot::read);

    /** The view of one node: the device is read only when its chunk is loaded. */
    public static NodeView view(ServerLevel home,PlantNetworkSavedData.Node node) {
        var pos=node.device==null ? BlockPos.ZERO : node.device.pos();
        var level=node.device==null ? null : home.getServer().getLevel(node.device.dimension());
        float nan=Float.NaN;
        if (level==null || !level.hasChunkAt(pos)) return new NodeView(node.tag,node.type,pos,node.canvasX,node.canvasY,node.placed,false,nan,nan,nan,false,false,"",nan,"",nan);
        var be=level.getBlockEntity(pos);
        if (be instanceof SmartControlPipeBlockEntity valve) {
            var status=valve.status();
            return new NodeView(node.tag,node.type,pos,node.canvasX,node.canvasY,node.placed,true,nan,nan,nan,true,status.alarming(),status.name().toLowerCase(java.util.Locale.ROOT),valve.opening(),valve.link().name(),valve.flowRate());
        }
        var measure=be==null ? null : ProcessMeasurement.of(level,pos);
        var source=be==null ? null : GoggleSpec.source(be);
        var readout=source==null ? null : source.readout();
        boolean running=readout==null || readout.running();
        String status=readout==null ? "" : readout.status();
        return new NodeView(node.tag,node.type,pos,node.canvasX,node.canvasY,node.placed,true,measure==null ? nan : measure.getCurrentTemperature(),measure==null ? nan : measure.getCurrentPressure(),
            measure==null ? nan : measure.getFillLevelRatio(),running,!running && FAULTS.contains(status),status,nan,"",nan);
    }

    public static PidSnapshot build(ServerLevel level,PlantNetworkSavedData.Network network,ServerPlayer player) {
        var nodes=new ArrayList<NodeView>();
        for (var node:network.nodes.values()) if (node.tag!=null && node.type!=null && nodes.size()<MAX_NODES) nodes.add(view(level,node));
        var tags=nodes.stream().map(NodeView::tag).toList();
        var edges=network.edges.stream().filter(e->tags.contains(e.from()) && tags.contains(e.to())).toList();
        return new PidSnapshot(network.name,PlantNetworkSavedData.mayEdit(player,network),nodes,edges);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(networkName);buf.writeBoolean(mayEdit);
        buf.writeVarInt(nodes.size());
        for (var n:nodes) {
            buf.writeUtf(n.tag);buf.writeUtf(n.type);buf.writeBlockPos(n.device);buf.writeFloat(n.canvasX);buf.writeFloat(n.canvasY);buf.writeBoolean(n.placed);buf.writeBoolean(n.loaded);
            buf.writeFloat(n.temperatureC);buf.writeFloat(n.pressureMPa);buf.writeFloat(n.level);buf.writeBoolean(n.running);buf.writeBoolean(n.alarm);buf.writeUtf(n.status);
            buf.writeFloat(n.opening);buf.writeUtf(n.link);buf.writeFloat(n.flowRate);
        }
        buf.writeVarInt(edges.size());
        for (var e:edges) { buf.writeUtf(e.from());buf.writeUtf(e.to());buf.writeUtf(e.fluid());buf.writeVarInt(e.length());buf.writeVarInt(e.direction());buf.writeBoolean(e.unverified()); }
    }

    private static PidSnapshot read(FriendlyByteBuf buf) {
        var name=buf.readUtf();var edit=buf.readBoolean();
        var nodes=new ArrayList<NodeView>();
        for (int i=buf.readVarInt();i>0;i--) nodes.add(new NodeView(buf.readUtf(),buf.readUtf(),buf.readBlockPos(),buf.readFloat(),buf.readFloat(),buf.readBoolean(),buf.readBoolean(),
            buf.readFloat(),buf.readFloat(),buf.readFloat(),buf.readBoolean(),buf.readBoolean(),buf.readUtf(),buf.readFloat(),buf.readUtf(),buf.readFloat()));
        var edges=new ArrayList<PipeTopology.Edge>();
        for (int i=buf.readVarInt();i>0;i--) edges.add(new PipeTopology.Edge(buf.readUtf(),buf.readUtf(),buf.readUtf(),buf.readVarInt(),buf.readVarInt(),buf.readBoolean()));
        return new PidSnapshot(name,edit,List.copyOf(nodes),List.copyOf(edges));
    }
}
