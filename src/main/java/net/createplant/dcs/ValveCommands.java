package net.createplant.dcs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;
import net.createplant.block.entity.InstrumentPanelBlockEntity;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** What the DCS writes to a valve: the same setting a player sets in the field with Value Settings (the valve's manual opening or SV, or the paired panel's setting), and the presets of those settings. */
public final class ValveCommands {
    public static final Pattern PRESET_NAME=Pattern.compile("[A-Za-z0-9 _-]{1,16}");
    private static final String KEY="dcs.create_refinery_n_reactors.pid.";
    private ValveCommands() { }

    /** The setting a valve currently has, the largest value it takes, whether it is an opening (OPENING) or an SV (SV, with its unit and stored steps per unit), and whether a loop drives it. */
    public record Reading(int setting,int max,String kind,String unit,int perUnit,boolean auto) { }

    /** The valve of a node, or null while its chunk is unloaded or it is no smart control pipe. */
    public static SmartControlPipeBlockEntity valve(MinecraftServer server,PlantNetworkSavedData.Node node) {
        var level=node.device==null ? null : server.getLevel(node.device.dimension());
        return level!=null && level.hasChunkAt(node.device.pos()) && level.getBlockEntity(node.device.pos()) instanceof SmartControlPipeBlockEntity valve ? valve : null;
    }

    /** The panel a REMOTE valve is paired with, or null when the valve is not remote or the panel is unloaded. */
    private static InstrumentPanelBlockEntity panel(SmartControlPipeBlockEntity valve) {
        var level=valve.getLevel();
        return valve.panel()!=null && level!=null && level.hasChunkAt(valve.panel()) && level.getBlockEntity(valve.panel()) instanceof InstrumentPanelBlockEntity p ? p : null;
    }

    /** What the DCS would write to this valve, or null when it is REMOTE and the panel is unloaded (nothing can be written then). */
    public static Reading read(SmartControlPipeBlockEntity valve) {
        switch (valve.link()) {
            case LOCAL: return new Reading(valve.setting(),valve.mode().max,"SV",valve.mode().unit,valve.mode().perUnit,true);
            case REMOTE:
                var p=panel(valve);
                if (p==null) return null;
                return p.auto() ? new Reading(p.setting(),p.mode().max,"SV",p.mode().unit,p.mode().perUnit,true) : new Reading(p.setting(),100,"OPENING","%",1,false);
            default: return new Reading(valve.setting(),100,"OPENING","%",1,false);
        }
    }

    /** Writes the setting (clamped to 0..max) into the valve or its panel. Returns null when done, else the reason key ("unloaded", "tripped"). */
    public static String write(SmartControlPipeBlockEntity valve,int value) {
        if (valve.tripped()) return "tripped";
        var reading=read(valve);
        if (reading==null) return "unloaded";
        int v=Math.clamp(value,0,reading.max());
        if (valve.link()==SmartControlPipeBlockEntity.Link.REMOTE) panel(valve).setSetting(v);else valve.setSetting(v);
        valve.getLevel().playSound(null,valve.getBlockPos(),SoundEvents.UI_BUTTON_CLICK.value(),SoundSource.BLOCKS,.3f,1.4f);
        return null;
    }

    /** CommandValve: the node must be a loaded control valve. Returns null when done, else the reason key ("invalid", "unloaded", "tripped"). */
    public static String command(MinecraftServer server,PlantNetworkSavedData.Network network,String tag,int value) {
        var node=PlantNetworkSavedData.byTag(network,tag);
        if (node==null || !DeviceType.CONTROL_VALVE.name().equals(node.type)) return "invalid";
        var valve=valve(server,node);
        return valve==null ? "unloaded" : write(valve,value);
    }

    /** SavePreset: the current setting of every loaded valve. Returns false for a bad index or name. */
    public static boolean save(MinecraftServer server,PlantNetworkSavedData.Network network,int index,String name) {
        if (index<0 || index>=network.presets.length || !PRESET_NAME.matcher(name).matches()) return false;
        var values=new LinkedHashMap<String,Integer>();
        for (var node:network.nodes.values()) {
            var valve=node.tag!=null && DeviceType.CONTROL_VALVE.name().equals(node.type) ? valve(server,node) : null;
            var reading=valve==null ? null : read(valve);
            if (reading!=null) values.put(node.tag,reading.setting());
        }
        network.presets[index]=new PlantNetworkSavedData.Preset(name,values);
        PlantNetworkSavedData.get(server).setDirty();
        return true;
    }

    public static void clear(MinecraftServer server,PlantNetworkSavedData.Network network,int index) {
        if (index<0 || index>=network.presets.length) return;
        network.presets[index]=null;
        PlantNetworkSavedData.get(server).setDirty();
    }

    /** ApplyPreset: every entry goes through {@link #command}. Returns the tags that were skipped (unloaded, tripped or missing), or null for an empty preset. */
    public static List<String> apply(MinecraftServer server,PlantNetworkSavedData.Network network,int index) {
        var preset=index<0 || index>=network.presets.length ? null : network.presets[index];
        if (preset==null) return null;
        var skipped=new ArrayList<String>();
        preset.values().forEach((tag,value)->{ if (command(server,network,tag,value)!=null) skipped.add(tag); });
        return skipped;
    }

    public static void refuse(ServerPlayer player,String reason) { player.displayClientMessage(Component.translatable(KEY+"refused."+reason),true); }

    public static void summary(ServerPlayer player,PlantNetworkSavedData.Network network,int index,List<String> skipped) {
        int applied=network.presets[index].values().size()-skipped.size();
        player.displayClientMessage(skipped.isEmpty() ? Component.translatable(KEY+"preset.applied",applied) : Component.translatable(KEY+"preset.applied_skipped",applied,skipped.size(),String.join(", ",skipped)),true);
    }
}
