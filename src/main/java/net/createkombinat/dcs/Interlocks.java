package net.createkombinat.dcs;

import com.mojang.logging.LogUtils;
import java.util.Collection;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.control.ProcessMeasurement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * SIS-style interlocks: a rule trips a control valve to a safe opening when a measurement crosses its threshold, and stays tripped (latched) until a player resets it
 * while the condition is gone. An interlock beats panel, LOCAL loop and DCS or field commands. Several tripped rules on one valve give the smallest trip opening.
 */
@EventBusSubscriber(modid=CreateKombinat.MOD_ID)
public final class Interlocks {
    public static final int MAX_RULES=32;
    private static final Logger LOGGER=LogUtils.getLogger();
    private Interlocks() { }

    public enum Metric { TEMPERATURE,PRESSURE,LEVEL,CONCENTRATION }

    /** One rule. {@code metric} units: °C, MPa absolute, % of fill, % of {@code fluid}. {@code gt} is "above the threshold", else "below". */
    public record Rule(int id,String source,Metric metric,String fluid,boolean gt,float threshold,String target,int tripSetting,boolean enabled,boolean tripped) {
        Rule withTripped(boolean t) { return new Rule(id,source,metric,fluid,gt,threshold,target,tripSetting,enabled,t); }
        Rule withId(int i) { return new Rule(i,source,metric,fluid,gt,threshold,target,tripSetting,enabled,tripped); }

        public CompoundTag save() {
            var t=new CompoundTag();
            t.putInt("id",id);t.putString("source",source);t.putString("metric",metric.name());t.putString("fluid",fluid);t.putBoolean("gt",gt);t.putFloat("threshold",threshold);
            t.putString("target",target);t.putInt("trip",tripSetting);t.putBoolean("enabled",enabled);t.putBoolean("tripped",tripped);
            return t;
        }

        public static Rule load(CompoundTag t) {
            Metric metric;
            try { metric=Metric.valueOf(t.getString("metric")); } catch (IllegalArgumentException e) { metric=Metric.LEVEL; }
            return new Rule(t.getInt("id"),t.getString("source"),metric,t.getString("fluid"),t.getBoolean("gt"),t.getFloat("threshold"),t.getString("target"),t.getInt("trip"),t.getBoolean("enabled"),t.getBoolean("tripped"));
        }

        public void write(FriendlyByteBuf b) {
            b.writeVarInt(id);b.writeUtf(source);b.writeEnum(metric);b.writeUtf(fluid);b.writeBoolean(gt);b.writeFloat(threshold);b.writeUtf(target);b.writeVarInt(tripSetting);b.writeBoolean(enabled);b.writeBoolean(tripped);
        }

        public static Rule read(FriendlyByteBuf b) {
            return new Rule(b.readVarInt(),b.readUtf(),b.readEnum(Metric.class),b.readUtf(),b.readBoolean(),b.readFloat(),b.readUtf(),b.readVarInt(),b.readBoolean(),b.readBoolean());
        }
    }

    /** Whether the reading is on the tripping side of the rule's threshold; a missing (NaN) reading never is. */
    public static boolean holds(Rule rule,float reading) { return !Float.isNaN(reading) && (rule.gt() ? reading>rule.threshold() : reading<rule.threshold()); }

    /** The rule's measurement now (in the metric's units), or NaN while the source is unloaded or measures nothing. */
    public static float reading(MinecraftServer server,PlantNetworkSavedData.Network network,Rule rule) {
        var node=PlantNetworkSavedData.byTag(network,rule.source());
        var level=node==null || node.device==null ? null : server.getLevel(node.device.dimension());
        if (level==null || !level.hasChunkAt(node.device.pos())) return Float.NaN;
        var m=ProcessMeasurement.of(level,node.device.pos());
        if (m==null) return Float.NaN;
        return switch (rule.metric()) {
            case TEMPERATURE -> m.getCurrentTemperature();
            case PRESSURE -> m.getCurrentPressure();
            case LEVEL -> m.getFillLevelRatio()*100;
            case CONCENTRATION -> m.getFluidCompositionRatio(BuiltInRegistries.FLUID.get(ResourceLocation.parse(rule.fluid())))*100;
        };
    }

    private static Rule find(PlantNetworkSavedData.Network network,int id) {
        for (var r:network.rules) if (r.id()==id) return r;
        return null;
    }

    private static void replace(PlantNetworkSavedData.Network network,Rule rule) {
        for (int i=0;i<network.rules.size();i++) if (network.rules.get(i).id()==rule.id()) network.rules.set(i,rule);
    }

    /** Makes the valve match its tripped rules: the smallest trip opening of the enabled tripped rules that target it, or released when there are none. Does nothing while the valve is unloaded. */
    public static void refresh(MinecraftServer server,PlantNetworkSavedData.Network network,String target) {
        var node=PlantNetworkSavedData.byTag(network,target);
        var valve=node==null ? null : ValveCommands.valve(server,node);
        if (valve==null) return;
        int min=101;
        for (var r:network.rules) if (r.tripped() && r.enabled() && r.target().equals(target)) min=Math.min(min,r.tripSetting());
        if (min>100) valve.clearTrip();else valve.trip(min/100f);
    }

    /** Creates (id -1) or replaces a rule. Returns null when done, else "rule" (not valid) or "full". The tripped flag of an existing rule is kept. */
    public static String update(MinecraftServer server,PlantNetworkSavedData.Network network,Rule draft) {
        var source=PlantNetworkSavedData.byTag(network,draft.source());
        var target=PlantNetworkSavedData.byTag(network,draft.target());
        if (source==null || target==null || DeviceType.CONTROL_VALVE.name().equals(source.type) || !DeviceType.CONTROL_VALVE.name().equals(target.type)) return "rule";
        if (!Float.isFinite(draft.threshold()) || draft.tripSetting()<0 || draft.tripSetting()>100) return "rule";
        var fluid=ResourceLocation.tryParse(draft.fluid());
        if (draft.metric()==Metric.CONCENTRATION ? fluid==null || BuiltInRegistries.FLUID.get(fluid)==Fluids.EMPTY : !draft.fluid().isEmpty()) return "rule";
        var old=find(network,draft.id());
        if (old==null && (draft.id()!=-1 || network.rules.size()>=MAX_RULES)) return draft.id()!=-1 ? "rule" : "full";
        if (old==null) {
            int id=1;
            for (var r:network.rules) id=Math.max(id,r.id()+1);
            network.rules.add(draft.withId(id).withTripped(false));
        } else replace(network,draft.withTripped(old.tripped()));
        PlantNetworkSavedData.get(server).setDirty();
        if (old!=null) refresh(server,network,old.target());
        refresh(server,network,draft.target());
        return null;
    }

    /** Deletes a rule and releases its valve. Returns false when there is no such rule. */
    public static boolean remove(MinecraftServer server,PlantNetworkSavedData.Network network,int id) {
        var old=find(network,id);
        if (old==null) return false;
        network.rules.remove(old);
        PlantNetworkSavedData.get(server).setDirty();
        refresh(server,network,old.target());
        return true;
    }

    /** Resets a tripped rule. Returns null when done, else "invalid", "unloaded" (the source is not loaded) or "condition" (still true). */
    public static String reset(MinecraftServer server,PlantNetworkSavedData.Network network,int id) {
        var rule=find(network,id);
        if (rule==null) return "invalid";
        float reading=reading(server,network,rule);
        if (Float.isNaN(reading)) return "unloaded";
        if (holds(rule,reading)) return "condition";
        replace(network,rule.withTripped(false));
        PlantNetworkSavedData.get(server).setDirty();
        refresh(server,network,rule.target());
        return null;
    }

    /** A node's transmitter was removed: the rules that use it let go of their valves. */
    public static void dropped(MinecraftServer server,PlantNetworkSavedData.Network network,String tag) {
        if (tag==null) return;
        for (var r:java.util.List.copyOf(network.rules)) if (r.tripped() && (tag.equals(r.source()) || tag.equals(r.target()))) { replace(network,r.withTripped(false));refresh(server,network,r.target()); }
        PlantNetworkSavedData.get(server).setDirty();
    }

    /** Every 20 ticks: trips the rules whose condition holds, and keeps each loaded valve in step with its rules. */
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        var server=event.getServer();
        if (server.getTickCount()%20!=0) return;
        Collection<PlantNetworkSavedData.Network> all=PlantNetworkSavedData.get(server).all();
        for (var network:all) for (var rule:java.util.List.copyOf(network.rules)) {
            var node=PlantNetworkSavedData.byTag(network,rule.target());
            if (node==null || ValveCommands.valve(server,node)==null) continue;
            if (rule.enabled() && !rule.tripped() && holds(rule,reading(server,network,rule))) {
                replace(network,rule.withTripped(true));
                PlantNetworkSavedData.get(server).setDirty();
                LOGGER.info("Interlock {} tripped: {} {} {} {} -> {} {}%",rule.id(),rule.source(),rule.metric(),rule.gt() ? ">" : "<",rule.threshold(),rule.target(),rule.tripSetting());
            }
            refresh(server,network,rule.target());
        }
    }
}
