package net.createplant.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import net.createplant.block.FieldTransmitterBlock;
import net.createplant.client.GoggleSpec;
import net.createplant.control.ControlText;
import net.createplant.control.ProcessMeasurement;
import net.createplant.dcs.DeviceType;
import net.createplant.dcs.PlantNetworkSavedData;
import net.createplant.registry.CEHeating;
import net.createplant.registry.CEWorldFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** A field transmitter's state: the plant network it joins, and the device (machine, valve or pipe) it reads, re-resolved once a second. */
public class FieldTransmitterBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    private static final String KEY="dcs.create_refinery_n_reactors.";
    private UUID network,owner;
    private BlockPos device;
    private String type="",tag="",networkName="";
    private boolean registered;

    public FieldTransmitterBlockEntity(BlockPos pos,BlockState state) { super(CEHeating.FIELD_TRANSMITTER_ENTITY.get(),pos,state); }

    public UUID network() { return network; }
    public BlockPos device() { return device; }
    public String type() { return type; }
    /** Takes a tag renamed on the P&ID without waiting for the next resync. */
    public void retag(String tag) { this.tag=tag;setChanged();sendData(); }
    public String tag() { return tag; }
    public String networkName() { return networkName; }
    public void placedBy(UUID player) { owner=player;setChanged(); }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var id=input.get(CEWorldFluids.PLANT_NETWORK_ID.get());
        if (id!=null) network=id;
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (network!=null) builder.set(CEWorldFluids.PLANT_NETWORK_ID.get(),network);
    }

    @Override public void tick() {
        super.tick();
        if (level==null || level.isClientSide || registered && level.getGameTime()%20!=0) return;
        var data=PlantNetworkSavedData.get(level.getServer());
        var self=GlobalPos.of(level.dimension(),worldPosition);
        if (!registered) {
            if (network==null) network=UUID.randomUUID();
            data.register(network,owner,self);
            registered=true;
        }
        var block=(FieldTransmitterBlock)getBlockState().getBlock();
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
            if (getBlockState().getValue(FieldTransmitterBlock.LINKED)!=(found!=null)) level.setBlock(worldPosition,getBlockState().setValue(FieldTransmitterBlock.LINKED,found!=null),3);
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
