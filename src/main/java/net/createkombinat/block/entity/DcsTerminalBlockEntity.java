package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import java.util.UUID;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.dcs.PidSnapshot;
import net.createkombinat.dcs.PlantNetworkSavedData;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** A DCS terminal's four gauge slots: the plant network each belongs to, the node it shows on its face, and the values the face draws (copied from the snapshot builder once a second). */
public class DcsTerminalBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    private static final String KEY="dcs.create_kombinat.";

    /** One slot. The fields below {@code nodeTag} are display values, only valid on the client after a sync. */
    public static class Slot {
        public boolean present;
        public UUID network;
        public String nodeTag;
        public String name="",label="";
        public int nodes;
        /** The level ratio of a vessel or the opening of a valve, NaN when the face shows no bar. */
        public float bar=Float.NaN;
        public boolean alarm;

        private boolean sameDisplay(Slot o) { return nodes==o.nodes && alarm==o.alarm && name.equals(o.name) && label.equals(o.label) && Float.compare(bar,o.bar)==0; }
    }

    public final Slot[] slots={new Slot(),new Slot(),new Slot(),new Slot()};

    public DcsTerminalBlockEntity(BlockPos pos,BlockState state) { super(CEHeating.DCS_TERMINAL_ENTITY.get(),pos,state); }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    public int present() { int n=0;for (var slot:slots) if (slot.present) n++;return n; }

    /** Fills an empty slot; false when it is taken. */
    public boolean addSlot(int index,UUID network) {
        if (slots[index].present) return false;
        slots[index].present=true;slots[index].network=network;slots[index].nodeTag=null;
        setChanged();sendData();
        return true;
    }

    public void show(int index,String tag) { slots[index].nodeTag=tag;setChanged();sendData(); }

    @Override public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server) || level.getGameTime()%20!=0) return;
        var data=PlantNetworkSavedData.get(server.getServer());
        boolean changed=false;
        for (var slot:slots) {
            if (!slot.present) continue;
            var group=slot.network==null ? null : data.network(slot.network);
            var shown=new Slot();
            shown.name=group==null ? "" : group.name;shown.nodes=group==null ? 0 : group.nodes.size();
            var node=group==null || slot.nodeTag==null ? null : PlantNetworkSavedData.byTag(group,slot.nodeTag);
            shown.label=node==null ? "" : node.tag;
            if (node!=null) {
                var view=PidSnapshot.view(server,node);
                shown.alarm=view.alarm();
                shown.bar=DeviceType.CONTROL_VALVE.name().equals(view.type()) ? view.opening() : view.level();
            }
            if (shown.sameDisplay(slot)) continue;
            slot.name=shown.name;slot.nodes=shown.nodes;slot.label=shown.label;slot.bar=shown.bar;slot.alarm=shown.alarm;changed=true;
        }
        if (changed) { setChanged();sendData(); }
    }

    @Override protected void write(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.write(nbt,lookup,packet);
        for (int i=0;i<slots.length;i++) {
            var slot=slots[i];
            if (!slot.present) continue;
            var tag=new CompoundTag();
            if (slot.network!=null) tag.putUUID("network",slot.network);
            if (slot.nodeTag!=null) tag.putString("nodeTag",slot.nodeTag);
            tag.putString("name",slot.name);tag.putString("label",slot.label);tag.putInt("nodes",slot.nodes);tag.putFloat("bar",slot.bar);tag.putBoolean("alarm",slot.alarm);
            nbt.put("slot"+i,tag);
        }
    }

    @Override protected void read(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.read(nbt,lookup,packet);
        for (int i=0;i<slots.length;i++) {
            var slot=slots[i]=new Slot();
            if (!nbt.contains("slot"+i)) continue;
            var tag=nbt.getCompound("slot"+i);
            slot.present=true;
            slot.network=tag.hasUUID("network") ? tag.getUUID("network") : null;
            slot.nodeTag=tag.contains("nodeTag") ? tag.getString("nodeTag") : null;
            slot.name=tag.getString("name");slot.label=tag.getString("label");slot.nodes=tag.getInt("nodes");slot.bar=tag.getFloat("bar");slot.alarm=tag.getBoolean("alarm");
        }
    }

    @Override public boolean addToGoggleTooltip(List<Component> text,boolean sneaking) { return true; }

    /** The network of the first slot that has one, with its node count. */
    @Override public GoggleSpec.Readout readout() {
        Slot first=null;
        for (var slot:slots) if (slot.present && slot.network!=null) { first=slot;break; }
        var readout=GoggleSpec.readout(true,"running",Component.translatable(KEY+"transmitter.status.running"),null,-1,List.of(),Double.NaN,Double.NaN,null,null);
        return readout.shown(first==null ? Component.translatable(KEY+"terminal.no_network") : Component.translatable(KEY+"terminal.network",first.name,first.nodes),null);
    }
}
