package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import net.createkombinat.block.InstrumentLinkBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.control.ControlText;
import net.createkombinat.control.ProcessMeasurement;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.dcs.PlantNetworkSavedData;
import net.createkombinat.registry.CEHeating;
import net.createkombinat.registry.CEWorldFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkFrequencySlot;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** An instrument link's state: its frequency (whose plant network it joins), and the device (machine, valve or pipe) it reads, re-resolved once a second. */
public class InstrumentLinkBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    private static final String KEY="dcs.create_kombinat.";
    private UUID network,owner;
    private BlockPos device;
    private String type="",tag="",networkName="";
    private boolean registered;
    private LinkBehaviour link;

    public InstrumentLinkBlockEntity(BlockPos pos,BlockState state) { super(CEHeating.INSTRUMENT_LINK_ENTITY.get(),pos,state); }

    public UUID network() { return network; }
    public BlockPos device() { return device; }
    public String type() { return type; }
    /** Takes a tag renamed on the P&ID without waiting for the next resync. */
    public void retag(String tag) { this.tag=tag;setChanged();sendData(); }
    public String tag() { return tag; }
    // Only compact the local readout. Network lookups and goggles retain the original tag.
    private String displayedTag, displayId;
    public String displayId() {
        if (tag.equals(displayedTag)) return displayId;
        displayedTag = tag;
        String id = tag.replace("-", "");
        int count = id.codePointCount(0, id.length());
        if (count > 5) displayId = id.substring(id.offsetByCodePoints(0, count - 5));
        else displayId = " ".repeat((5-count)/2) + id + " ".repeat((6-count)/2);
        return displayId;
    }

    private static final class FaceSlot extends RedstoneLinkFrequencySlot {
        private final boolean left;
        FaceSlot(boolean first) { super(first); left = first; }

        @Override public float getScale() { return .34f; }

        @Override public Vec3 getLocalOffset(LevelAccessor level,
                BlockPos pos, BlockState state) {
            var face = state.getValue(InstrumentLinkBlock.FACING);
            var up = face.getAxis().isVertical() ? (face == Direction.UP
                ? Direction.SOUTH : Direction.NORTH) : Direction.UP;
            var right = face.getAxis().isVertical() ? Direction.WEST : face.getCounterClockWise();
            return new Vec3(.5,.5,.5).relative(face, -3.99/16 + InstrumentLinkBlock.offset(level, pos, state))
                .relative(up, -3.5/16).relative(right, (left ? -3 : 3)/16d);
        }
    }

    public String networkName() { return networkName; }
    public void placedBy(UUID player) { owner=player;setChanged(); }

    /** The two frequency items, set like a redstone link's; the received redstone signal is ignored. */
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        link=LinkBehaviour.receiver(this,ValueBoxTransform.Dual.makeSlots(FaceSlot::new),signal->{});
        behaviours.add(link);
    }

    /**
     * The plant network of a frequency: the same id for every link and board set to these two items.
     * ponytail: keyed by item id only, so two stacks of one item with different names share a network; key on the components too if that matters.
     */
    public static UUID networkOf(Couple<RedstoneLinkNetworkHandler.Frequency> key) {
        return UUID.nameUUIDFromBytes(("instrument:"+BuiltInRegistries.ITEM.getKey(key.getFirst().getStack().getItem())+"|"+BuiltInRegistries.ITEM.getKey(key.getSecond().getStack().getItem())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Sets the two frequency items, as clicking them into the slots does. */
    public void frequency(net.minecraft.world.item.ItemStack first,net.minecraft.world.item.ItemStack last) { link.setFrequency(true,first);link.setFrequency(false,last); }

    /** Takes a link out of its network, as when it is removed or its frequency changes. */
    public static void leave(ServerLevel server,GlobalPos self) {
        var data=PlantNetworkSavedData.get(server.getServer());
        var group=data.networkOf(self);
        var tag=group==null ? null : group.nodes.get(self).tag;
        data.unregister(self);
        if (group!=null) { net.createkombinat.dcs.Interlocks.dropped(server.getServer(),group,tag);data.rescan(server,group); }
    }

    @Override public void tick() {
        super.tick();
        if (level==null || level.isClientSide || registered && level.getGameTime()%20!=0) return;
        var data=PlantNetworkSavedData.get(level.getServer());
        var self=GlobalPos.of(level.dimension(),worldPosition);
        var want=networkOf(link.getNetworkKey());
        if (registered && !want.equals(network)) { leave((ServerLevel)level,self);registered=false;networkName=""; }
        if (!registered) {
            network=want;
            data.register(network,owner,self);
            registered=true;
        }
        var block=(InstrumentLinkBlock)getBlockState().getBlock();
        var target=block.getTargetPos(getBlockState(),worldPosition);
        BlockPos found=null;
        DeviceType kind=null;
        if (level.getBlockEntity(target) instanceof SmartControlPipeBlockEntity) { found=target;kind=DeviceType.CONTROL_VALVE; }
        else if (ProcessMeasurement.master(level,target) instanceof BlockPos master) { found=master;kind=DeviceType.classify(level.getBlockEntity(master)); }
        else if (FluidPropagator.getPipe(level,target)!=null) { found=target;kind=level.getBlockEntity(target) instanceof com.simibubi.create.content.fluids.pump.PumpBlockEntity ? DeviceType.PUMP : DeviceType.PIPE_SENSOR; }
        var node=data.network(network).nodes.get(self);
        if (!Objects.equals(found,device) || kind==null && !type.isEmpty() || kind!=null && !kind.name().equals(type) || node==null || networkName.isEmpty() || !Objects.equals(node.tag==null ? "" : node.tag,tag)) {
            data.update(network,self,found==null ? null : GlobalPos.of(level.dimension(),found),kind);
            node=data.network(network).nodes.get(self);
            data.rescan((net.minecraft.server.level.ServerLevel)level,data.network(network));
            device=found;type=kind==null ? "" : kind.name();tag=node.tag==null ? "" : node.tag;
            networkName=data.network(network).name;
            if (getBlockState().getValue(InstrumentLinkBlock.LINKED)!=(found!=null)) level.setBlock(worldPosition,getBlockState().setValue(InstrumentLinkBlock.LINKED,found!=null),3);
            setChanged();sendData();
        }
    }

    @Override protected void write(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.write(nbt,lookup,packet);
        if (network!=null) nbt.putUUID("network",network);
        if (owner!=null) nbt.putUUID("owner",owner);
        if (device!=null) nbt.put("device",NbtUtils.writeBlockPos(device));
        nbt.putString("type",type);nbt.putString("tag",tag);nbt.putString("networkName",networkName);
    }

    @Override protected void read(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.read(nbt,lookup,packet);
        network=nbt.hasUUID("network") ? nbt.getUUID("network") : null;
        owner=nbt.hasUUID("owner") ? nbt.getUUID("owner") : null;
        device=NbtUtils.readBlockPos(nbt,"device").orElse(null);
        type=nbt.getString("type");tag=nbt.getString("tag");networkName=nbt.getString("networkName");
    }

    @Override public boolean addToGoggleTooltip(List<Component> text,boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        boolean linked=device!=null;
        var process=linked ? Component.literal(tag+" ").append(Component.translatable(KEY+"type."+type.toLowerCase(Locale.ROOT))) : null;
        var readout=GoggleSpec.readout(linked,linked ? "running" : "unlinked",Component.translatable(KEY+"transmitter.status."+(linked ? "running" : "unlinked")),process,-1,List.of(),Double.NaN,Double.NaN,linked ? ControlText.machine(level,device) : null,null);
        return readout.shown(Component.translatable(KEY+"transmitter.network",networkName),null);
    }
}
