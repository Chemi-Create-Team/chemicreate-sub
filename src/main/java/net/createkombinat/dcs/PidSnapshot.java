package net.createkombinat.dcs;

import java.util.ArrayList;
import java.util.List;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.control.ProcessMeasurement;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What the P&ID screen draws: the network's nodes with their live values, and the pipe edges between them. */
public record PidSnapshot(String networkName,boolean mayEdit,List<NodeView> nodes,List<PipeTopology.Edge> edges,List<PresetView> presets,List<RuleView> rules) {
    public static final int MAX_NODES=64;
    /** Status words of a stopped machine that mean a fault ({@link GoggleSpec#word} keeps these as they are); every other stop is just waiting. */
    private static final List<String> FAULTS=List.of("fouled","blocked","frozen");

    /** A preset slot: its name (empty when the slot is free) and how many valves it holds. */
    public record PresetView(String name,int count) { }

    /** An interlock rule with its source's current reading (NaN while unloaded), in the rule's metric units. */
    public record RuleView(Interlocks.Rule rule,float reading) { }

    /** One node. Values are NaN while {@code loaded} is false; valve fields are NaN / "" on other nodes. {@code status} is a word or a lang key. */
    public record NodeView(String tag,String type,BlockPos device,float canvasX,float canvasY,boolean placed,boolean loaded,float temperatureC,float pressureMPa,float level,
        boolean running,boolean alarm,String status,float opening,String link,float flowRate,
        int setting,int settingMax,String settingKind,String unit,int perUnit,boolean auto,boolean tripped) { }

    public static final StreamCodec<RegistryFriendlyByteBuf,PidSnapshot> CODEC=StreamCodec.of((buf,s)->s.write(buf),PidSnapshot::read);

    /** The view of one node: the device is read only when its chunk is loaded. */
    public static NodeView view(ServerLevel home,PlantNetworkSavedData.Node node) {
        var pos=node.device==null ? BlockPos.ZERO : node.device.pos();
        var level=node.device==null ? null : home.getServer().getLevel(node.device.dimension());
        float nan=Float.NaN;
        if (level==null || !level.hasChunkAt(pos)) return new NodeView(node.tag,node.type,pos,node.canvasX,node.canvasY,node.placed,false,nan,nan,nan,false,false,"",nan,"",nan,0,0,"","",1,false,false);
        var be=level.getBlockEntity(pos);
        if (be instanceof SmartControlPipeBlockEntity valve) {
            var status=valve.status();
            var reading=ValveCommands.read(valve);
            return new NodeView(node.tag,node.type,pos,node.canvasX,node.canvasY,node.placed,true,nan,nan,nan,true,status.alarming(),status.name().toLowerCase(java.util.Locale.ROOT),valve.opening(),valve.link().name(),valve.flowRate(),
                reading==null ? Math.round(valve.opening()*100) : reading.setting(),reading==null ? 100 : reading.max(),reading==null ? "OPENING" : reading.kind(),reading==null ? "%" : reading.unit(),reading==null ? 1 : reading.perUnit(),reading!=null && reading.auto(),valve.tripped());
        }
        var measure=be==null ? null : ProcessMeasurement.of(level,pos);
        var source=be==null ? null : GoggleSpec.source(be);
        var readout=source==null ? null : source.readout();
        boolean running=readout==null || readout.running();
        String status=readout==null ? "" : readout.status();
        return new NodeView(node.tag,node.type,pos,node.canvasX,node.canvasY,node.placed,true,measure==null ? nan : measure.getCurrentTemperature(),measure==null ? nan : measure.getCurrentPressure(),
            measure==null ? nan : measure.getFillLevelRatio(),running,!running && FAULTS.contains(status),status,nan,"",nan,0,0,"","",1,false,false);
    }

    public static PidSnapshot build(ServerLevel level,PlantNetworkSavedData.Network network,ServerPlayer player) {
        var nodes=new ArrayList<NodeView>();
        for (var node:network.nodes.values()) if (node.tag!=null && node.type!=null && nodes.size()<MAX_NODES) nodes.add(view(level,node));
        var tags=nodes.stream().map(NodeView::tag).toList();
        var edges=network.edges.stream().filter(e->tags.contains(e.from()) && tags.contains(e.to())).toList();
        var presets=java.util.Arrays.stream(network.presets).map(p->p==null ? new PresetView("",0) : new PresetView(p.name(),p.values().size())).toList();
        return new PidSnapshot(network.name,PlantNetworkSavedData.mayEdit(player,network),nodes,edges,presets,network.rules.stream().map(r->new RuleView(r,Interlocks.reading(level.getServer(),network,r))).toList());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(networkName);buf.writeBoolean(mayEdit);
        buf.writeVarInt(nodes.size());
        for (var n:nodes) {
            buf.writeUtf(n.tag);buf.writeUtf(n.type);buf.writeBlockPos(n.device);buf.writeFloat(n.canvasX);buf.writeFloat(n.canvasY);buf.writeBoolean(n.placed);buf.writeBoolean(n.loaded);
            buf.writeFloat(n.temperatureC);buf.writeFloat(n.pressureMPa);buf.writeFloat(n.level);buf.writeBoolean(n.running);buf.writeBoolean(n.alarm);buf.writeUtf(n.status);
            buf.writeFloat(n.opening);buf.writeUtf(n.link);buf.writeFloat(n.flowRate);
            buf.writeVarInt(n.setting);buf.writeVarInt(n.settingMax);buf.writeUtf(n.settingKind);buf.writeUtf(n.unit);buf.writeVarInt(n.perUnit);buf.writeBoolean(n.auto);buf.writeBoolean(n.tripped);
        }
        buf.writeVarInt(edges.size());
        for (var e:edges) { buf.writeUtf(e.from());buf.writeUtf(e.to());buf.writeUtf(e.fluid());buf.writeVarInt(e.length());buf.writeVarInt(e.direction());buf.writeBoolean(e.unverified()); }
        buf.writeVarInt(presets.size());
        for (var p:presets) { buf.writeUtf(p.name);buf.writeVarInt(p.count); }
        buf.writeVarInt(rules.size());
        for (var r:rules) { r.rule.write(buf);buf.writeFloat(r.reading); }
    }

    private static PidSnapshot read(FriendlyByteBuf buf) {
        var name=buf.readUtf();var edit=buf.readBoolean();
        var nodes=new ArrayList<NodeView>();
        for (int i=buf.readVarInt();i>0;i--) nodes.add(new NodeView(buf.readUtf(),buf.readUtf(),buf.readBlockPos(),buf.readFloat(),buf.readFloat(),buf.readBoolean(),buf.readBoolean(),
            buf.readFloat(),buf.readFloat(),buf.readFloat(),buf.readBoolean(),buf.readBoolean(),buf.readUtf(),buf.readFloat(),buf.readUtf(),buf.readFloat(),
            buf.readVarInt(),buf.readVarInt(),buf.readUtf(),buf.readUtf(),buf.readVarInt(),buf.readBoolean(),buf.readBoolean()));
        var edges=new ArrayList<PipeTopology.Edge>();
        for (int i=buf.readVarInt();i>0;i--) edges.add(new PipeTopology.Edge(buf.readUtf(),buf.readUtf(),buf.readUtf(),buf.readVarInt(),buf.readVarInt(),buf.readBoolean()));
        var presets=new ArrayList<PresetView>();
        for (int i=buf.readVarInt();i>0;i--) presets.add(new PresetView(buf.readUtf(),buf.readVarInt()));
        var rules=new ArrayList<RuleView>();
        for (int i=buf.readVarInt();i>0;i--) rules.add(new RuleView(Interlocks.Rule.read(buf),buf.readFloat()));
        return new PidSnapshot(name,edit,List.copyOf(nodes),List.copyOf(edges),List.copyOf(presets),List.copyOf(rules));
    }
}
