package net.createkombinat.dcs;

import java.util.*;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** The plant networks of one server: which field transmitters belong together, what each measures and its P&ID tag. Kept on the overworld. */
public class PlantNetworkSavedData extends SavedData {
    private static final String NAME="create_kombinat_plant_networks";

    /** A group of transmitters; the transmitter's position keys its node. */
    public static class Network {
        public UUID owner;
        public String name;
        public final LinkedHashMap<GlobalPos,Node> nodes=new LinkedHashMap<>();
        /** The pipe runs between nodes, refreshed by {@link #rescan}. */
        public List<PipeTopology.Edge> edges=List.of();
        /** Four slots of saved valve settings by tag; null when empty. */
        public final Preset[] presets=new Preset[4];
        /** Interlock rules, at most {@link Interlocks#MAX_RULES}. */
        public final List<Interlocks.Rule> rules=new ArrayList<>();
        Network(UUID id,UUID owner) { this.owner=owner;this.name="PLANT-"+id.toString().substring(0,4); }
    }

    /** A named set of valve settings (the stored setting of each valve, by tag). */
    public record Preset(String name,Map<String,Integer> values) { }

    /** One transmitter: the device it reads (null while nothing is resolved), its type, tag and place on the P&ID canvas. */
    public static class Node {
        public GlobalPos device;
        public String type,tag;
        public float canvasX,canvasY;
        /** False until a player moves the node, so the screen lays it out from its world position. */
        public boolean placed;
    }

    private final Map<UUID,Network> networks=new LinkedHashMap<>();

    public static PlantNetworkSavedData get(MinecraftServer server) {
        net.createkombinat.registry.LegacyIdMigration.moveSavedData(server,net.createkombinat.registry.LegacyIdMigration.OLD_ID+"_plant_networks",NAME);
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PlantNetworkSavedData::new,PlantNetworkSavedData::load,null),NAME);
    }

    public Collection<Network> all() { return List.copyOf(networks.values()); }

    public Network network(UUID id) { return networks.get(id); }

    public Network networkOf(GlobalPos transmitter) {
        for (var network:networks.values()) if (network.nodes.containsKey(transmitter)) return network;
        return null;
    }

    public void register(UUID network,UUID owner,GlobalPos transmitter) {
        var group=networks.computeIfAbsent(network,id->new Network(id,owner));
        if (group.nodes.putIfAbsent(transmitter,new Node())==null || group.owner==null && owner!=null) { if (group.owner==null) group.owner=owner;setDirty(); }
    }

    /** Sets what the transmitter reads. The tag is assigned when the node has none or its type changes; a null type clears it. */
    public void update(UUID network,GlobalPos transmitter,GlobalPos device,DeviceType type) {
        var group=networks.get(network);
        var node=group==null ? null : group.nodes.get(transmitter);
        if (node==null) return;
        var name=type==null ? null : type.name();
        if (!Objects.equals(name,node.type) || node.tag==null && type!=null) node.tag=type==null ? null : nextTag(group,node,type);
        node.type=name;node.device=device;
        setDirty();
    }

    /** Rescans the pipes of the network. Called when a node's device changes, a transmitter is removed, and by the P&ID rescan button. */
    public void rescan(ServerLevel level,Network group) {
        group.edges=PipeTopology.scan(level,group);
        setDirty();
    }

    /** The node with this tag, or null. */
    public static Node byTag(Network group,String tag) {
        for (var node:group.nodes.values()) if (tag.equals(node.tag)) return node;
        return null;
    }

    /** Whether the player may change the network's layout, tags and pipe scan: its owner, an op or a teammate of the owner. */
    public static boolean mayEdit(ServerPlayer player,Network group) {
        if (group.owner==null || group.owner.equals(player.getUUID()) || player.hasPermissions(2)) return true;
        var server=player.getServer();
        var owner=server.getProfileCache()==null ? java.util.Optional.<com.mojang.authlib.GameProfile>empty() : server.getProfileCache().get(group.owner);
        var team=owner.isEmpty() ? null : server.getScoreboard().getPlayersTeam(owner.get().getName());
        return team!=null && team==player.getTeam();
    }

    /** Gives the node a new tag and carries it into the pipe edges. */
    public void rename(Network group,Node node,String tag) {
        var old=node.tag;
        node.tag=tag;
        for (int i=0;i<group.presets.length;i++) if (group.presets[i]!=null && group.presets[i].values().containsKey(old)) {
            var renamed=new LinkedHashMap<String,Integer>();
            group.presets[i].values().forEach((k,v)->renamed.put(k.equals(old) ? tag : k,v));
            group.presets[i]=new Preset(group.presets[i].name(),renamed);
        }
        for (int i=0;i<group.rules.size();i++) {
            var r=group.rules.get(i);
            group.rules.set(i,new Interlocks.Rule(r.id(),old.equals(r.source()) ? tag : r.source(),r.metric(),r.fluid(),r.gt(),r.threshold(),old.equals(r.target()) ? tag : r.target(),r.tripSetting(),r.enabled(),r.tripped()));
        }
        group.edges=group.edges.stream().map(e->new PipeTopology.Edge(old.equals(e.from()) ? tag : e.from(),old.equals(e.to()) ? tag : e.to(),e.fluid(),e.length(),e.direction(),e.unverified(),e.path())).toList();
        setDirty();
    }

    public void unregister(GlobalPos transmitter) {
        var group=networkOf(transmitter);
        if (group==null) return;
        group.nodes.remove(transmitter);
        if (group.nodes.isEmpty()) networks.values().remove(group);
        setDirty();
    }

    private static String nextTag(Network group,Node self,DeviceType type) {
        for (int number=101;;number++) {
            var tag=type.letters+"-"+number;
            if (group.nodes.values().stream().noneMatch(node->node!=self && tag.equals(node.tag))) return tag;
        }
    }

    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider lookup) {
        var list=new ListTag();
        networks.forEach((id,group)->{
            var tag=new CompoundTag();
            tag.putUUID("id",id);
            if (group.owner!=null) tag.putUUID("owner",group.owner);
            tag.putString("name",group.name);
            var nodes=new ListTag();
            group.nodes.forEach((pos,node)->{
                var entry=new CompoundTag();
                entry.put("pos",encode(pos));
                if (node.device!=null) entry.put("device",encode(node.device));
                if (node.type!=null) entry.putString("type",node.type);
                if (node.tag!=null) entry.putString("tag",node.tag);
                entry.putFloat("x",node.canvasX);entry.putFloat("y",node.canvasY);entry.putBoolean("placed",node.placed);
                nodes.add(entry);
            });
            var edges=new ListTag();
            for (var edge:group.edges) {
                var entry=new CompoundTag();
                entry.putString("from",edge.from());entry.putString("to",edge.to());entry.putString("fluid",edge.fluid());
                entry.putInt("length",edge.length());entry.putInt("direction",edge.direction());entry.putBoolean("unverified",edge.unverified());
                edges.add(entry);
            }
            tag.put("edges",edges);
            var presets=new ListTag();
            for (var preset:group.presets) {
                var entry=new CompoundTag();
                if (preset!=null) { entry.putString("name",preset.name());var values=new CompoundTag();preset.values().forEach(values::putInt);entry.put("values",values); }
                presets.add(entry);
            }
            tag.put("presets",presets);
            var rules=new ListTag();
            for (var rule:group.rules) rules.add(rule.save());
            tag.put("rules",rules);
            tag.put("nodes",nodes);
            list.add(tag);
        });
        root.put("networks",list);
        return root;
    }

    private static PlantNetworkSavedData load(CompoundTag root,HolderLookup.Provider lookup) {
        var data=new PlantNetworkSavedData();
        for (var entry:root.getList("networks",Tag.TAG_COMPOUND)) {
            var tag=(CompoundTag)entry;
            var id=tag.getUUID("id");
            var group=new Network(id,tag.hasUUID("owner") ? tag.getUUID("owner") : null);
            group.name=tag.getString("name");
            for (var raw:tag.getList("nodes",Tag.TAG_COMPOUND)) {
                var node=new Node();
                var nodeTag=(CompoundTag)raw;
                node.device=nodeTag.contains("device") ? decode(nodeTag.get("device")) : null;
                node.type=nodeTag.contains("type") ? nodeTag.getString("type") : null;
                node.tag=nodeTag.contains("tag") ? nodeTag.getString("tag") : null;
                node.canvasX=nodeTag.getFloat("x");node.canvasY=nodeTag.getFloat("y");node.placed=nodeTag.getBoolean("placed");
                var pos=decode(nodeTag.get("pos"));
                if (pos!=null) group.nodes.put(pos,node);
            }
            var edges=new ArrayList<PipeTopology.Edge>();
            for (var raw:tag.getList("edges",Tag.TAG_COMPOUND)) {
                var e=(CompoundTag)raw;
                edges.add(new PipeTopology.Edge(e.getString("from"),e.getString("to"),e.getString("fluid"),e.getInt("length"),e.getInt("direction"),e.getBoolean("unverified")));
            }
            group.edges=List.copyOf(edges);
            var presets=tag.getList("presets",Tag.TAG_COMPOUND);
            for (int i=0;i<group.presets.length && i<presets.size();i++) {
                var saved1=presets.getCompound(i);
                if (!saved1.contains("name")) continue;
                var values=new LinkedHashMap<String,Integer>();
                var saved=saved1.getCompound("values");
                for (var key:saved.getAllKeys()) values.put(key,saved.getInt(key));
                group.presets[i]=new Preset(saved1.getString("name"),values);
            }
            for (var raw:tag.getList("rules",Tag.TAG_COMPOUND)) if (group.rules.size()<Interlocks.MAX_RULES) group.rules.add(Interlocks.Rule.load((CompoundTag)raw));
            data.networks.put(id,group);
        }
        return data;
    }

    private static Tag encode(GlobalPos pos) { return GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE,pos).getOrThrow(); }
    private static GlobalPos decode(Tag tag) { return GlobalPos.CODEC.parse(NbtOps.INSTANCE,tag).result().orElse(null); }
}
