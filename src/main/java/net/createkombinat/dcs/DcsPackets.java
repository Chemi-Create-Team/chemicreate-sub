package net.createkombinat.dcs;

import java.util.regex.Pattern;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.DcsTerminalBlockEntity;
import net.createkombinat.block.entity.InstrumentLinkBlockEntity;
import net.createkombinat.client.DcsClient;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The P&ID screen's packets. Every client-to-server packet names a terminal slot and is checked by {@link #access}; edits also by {@link PlantNetworkSavedData#mayEdit}. */
public final class DcsPackets {
    private static final Pattern TAG=Pattern.compile("[A-Z0-9-]{1,12}");
    private static final float CANVAS=4096;
    private DcsPackets() { }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String id) { return new CustomPacketPayload.Type<>(CreateKombinat.location(id)); }
    private static final StreamCodec<RegistryFriendlyByteBuf,BlockPos> POS=BlockPos.STREAM_CODEC.cast();

    /** C2S: asks for the snapshot of a terminal slot's network. */
    public record RequestSnapshot(BlockPos terminal,int slot) implements CustomPacketPayload {
        static final Type<RequestSnapshot> TYPE=DcsPackets.typeOf("request_snapshot");
        static final StreamCodec<RegistryFriendlyByteBuf,RequestSnapshot> CODEC=StreamCodec.composite(POS,RequestSnapshot::terminal,ByteBufCodecs.VAR_INT,RequestSnapshot::slot,RequestSnapshot::new);
        @Override public Type<RequestSnapshot> type() { return TYPE; }
    }

    /** S2C: the answer to {@link RequestSnapshot}. */
    public record SyncSnapshot(PidSnapshot snapshot) implements CustomPacketPayload {
        static final Type<SyncSnapshot> TYPE=DcsPackets.typeOf("sync_snapshot");
        static final StreamCodec<RegistryFriendlyByteBuf,SyncSnapshot> CODEC=PidSnapshot.CODEC.map(SyncSnapshot::new,SyncSnapshot::snapshot);
        @Override public Type<SyncSnapshot> type() { return TYPE; }
    }

    /** C2S, edit: moves a node on the canvas. */
    public record UpdateNodeLayout(BlockPos terminal,int slot,String tag,float x,float y) implements CustomPacketPayload {
        static final Type<UpdateNodeLayout> TYPE=DcsPackets.typeOf("update_node_layout");
        static final StreamCodec<RegistryFriendlyByteBuf,UpdateNodeLayout> CODEC=StreamCodec.composite(POS,UpdateNodeLayout::terminal,ByteBufCodecs.VAR_INT,UpdateNodeLayout::slot,
            ByteBufCodecs.STRING_UTF8,UpdateNodeLayout::tag,ByteBufCodecs.FLOAT,UpdateNodeLayout::x,ByteBufCodecs.FLOAT,UpdateNodeLayout::y,UpdateNodeLayout::new);
        @Override public Type<UpdateNodeLayout> type() { return TYPE; }
    }

    /** C2S, edit: gives a node a new tag. */
    public record RenameNode(BlockPos terminal,int slot,String oldTag,String newTag) implements CustomPacketPayload {
        static final Type<RenameNode> TYPE=DcsPackets.typeOf("rename_node");
        static final StreamCodec<RegistryFriendlyByteBuf,RenameNode> CODEC=StreamCodec.composite(POS,RenameNode::terminal,ByteBufCodecs.VAR_INT,RenameNode::slot,
            ByteBufCodecs.STRING_UTF8,RenameNode::oldTag,ByteBufCodecs.STRING_UTF8,RenameNode::newTag,RenameNode::new);
        @Override public Type<RenameNode> type() { return TYPE; }
    }

    /** C2S, edit: scans the pipes of the network again. */
    public record Rescan(BlockPos terminal,int slot) implements CustomPacketPayload {
        static final Type<Rescan> TYPE=DcsPackets.typeOf("rescan");
        static final StreamCodec<RegistryFriendlyByteBuf,Rescan> CODEC=StreamCodec.composite(POS,Rescan::terminal,ByteBufCodecs.VAR_INT,Rescan::slot,Rescan::new);
        @Override public Type<Rescan> type() { return TYPE; }
    }

    /** C2S: the slot's face shows this node. */
    public record SetTerminalNode(BlockPos terminal,int slot,String tag) implements CustomPacketPayload {
        static final Type<SetTerminalNode> TYPE=DcsPackets.typeOf("set_terminal_node");
        static final StreamCodec<RegistryFriendlyByteBuf,SetTerminalNode> CODEC=StreamCodec.composite(POS,SetTerminalNode::terminal,ByteBufCodecs.VAR_INT,SetTerminalNode::slot,
            ByteBufCodecs.STRING_UTF8,SetTerminalNode::tag,SetTerminalNode::new);
        @Override public Type<SetTerminalNode> type() { return TYPE; }
    }

    /** C2S, edit: sets a valve's setting (opening or SV), see {@link ValveCommands#command}. */
    public record CommandValve(BlockPos terminal,int slot,String tag,int value) implements CustomPacketPayload {
        static final Type<CommandValve> TYPE=DcsPackets.typeOf("command_valve");
        static final StreamCodec<RegistryFriendlyByteBuf,CommandValve> CODEC=StreamCodec.composite(POS,CommandValve::terminal,ByteBufCodecs.VAR_INT,CommandValve::slot,
            ByteBufCodecs.STRING_UTF8,CommandValve::tag,ByteBufCodecs.VAR_INT,CommandValve::value,CommandValve::new);
        @Override public Type<CommandValve> type() { return TYPE; }
    }

    /** C2S, edit: stores the current valve settings in preset {@code index}. */
    public record SavePreset(BlockPos terminal,int slot,int index,String name) implements CustomPacketPayload {
        static final Type<SavePreset> TYPE=DcsPackets.typeOf("save_preset");
        static final StreamCodec<RegistryFriendlyByteBuf,SavePreset> CODEC=StreamCodec.composite(POS,SavePreset::terminal,ByteBufCodecs.VAR_INT,SavePreset::slot,
            ByteBufCodecs.VAR_INT,SavePreset::index,ByteBufCodecs.STRING_UTF8,SavePreset::name,SavePreset::new);
        @Override public Type<SavePreset> type() { return TYPE; }
    }

    /** C2S, edit: applies preset {@code index} valve by valve. */
    public record ApplyPreset(BlockPos terminal,int slot,int index) implements CustomPacketPayload {
        static final Type<ApplyPreset> TYPE=DcsPackets.typeOf("apply_preset");
        static final StreamCodec<RegistryFriendlyByteBuf,ApplyPreset> CODEC=StreamCodec.composite(POS,ApplyPreset::terminal,ByteBufCodecs.VAR_INT,ApplyPreset::slot,ByteBufCodecs.VAR_INT,ApplyPreset::index,ApplyPreset::new);
        @Override public Type<ApplyPreset> type() { return TYPE; }
    }

    /** C2S, edit: empties preset {@code index}. */
    public record ClearPreset(BlockPos terminal,int slot,int index) implements CustomPacketPayload {
        static final Type<ClearPreset> TYPE=DcsPackets.typeOf("clear_preset");
        static final StreamCodec<RegistryFriendlyByteBuf,ClearPreset> CODEC=StreamCodec.composite(POS,ClearPreset::terminal,ByteBufCodecs.VAR_INT,ClearPreset::slot,ByteBufCodecs.VAR_INT,ClearPreset::index,ClearPreset::new);
        @Override public Type<ClearPreset> type() { return TYPE; }
    }

    private static final StreamCodec<RegistryFriendlyByteBuf,Interlocks.Rule> RULE=StreamCodec.of((b,r)->r.write(b),Interlocks.Rule::read);

    /** C2S, edit: creates (rule id -1) or replaces an interlock rule; the tripped flag in it is ignored. */
    public record UpdateInterlock(BlockPos terminal,int slot,Interlocks.Rule rule) implements CustomPacketPayload {
        static final Type<UpdateInterlock> TYPE=DcsPackets.typeOf("update_interlock");
        static final StreamCodec<RegistryFriendlyByteBuf,UpdateInterlock> CODEC=StreamCodec.composite(POS,UpdateInterlock::terminal,ByteBufCodecs.VAR_INT,UpdateInterlock::slot,RULE,UpdateInterlock::rule,UpdateInterlock::new);
        @Override public Type<UpdateInterlock> type() { return TYPE; }
    }

    /** C2S, edit: deletes an interlock rule and releases its valve. */
    public record DeleteInterlock(BlockPos terminal,int slot,int id) implements CustomPacketPayload {
        static final Type<DeleteInterlock> TYPE=DcsPackets.typeOf("delete_interlock");
        static final StreamCodec<RegistryFriendlyByteBuf,DeleteInterlock> CODEC=StreamCodec.composite(POS,DeleteInterlock::terminal,ByteBufCodecs.VAR_INT,DeleteInterlock::slot,ByteBufCodecs.VAR_INT,DeleteInterlock::id,DeleteInterlock::new);
        @Override public Type<DeleteInterlock> type() { return TYPE; }
    }

    /** C2S, edit: resets a tripped rule, see {@link Interlocks#reset}. */
    public record ResetInterlock(BlockPos terminal,int slot,int id) implements CustomPacketPayload {
        static final Type<ResetInterlock> TYPE=DcsPackets.typeOf("reset_interlock");
        static final StreamCodec<RegistryFriendlyByteBuf,ResetInterlock> CODEC=StreamCodec.composite(POS,ResetInterlock::terminal,ByteBufCodecs.VAR_INT,ResetInterlock::slot,ByteBufCodecs.VAR_INT,ResetInterlock::id,ResetInterlock::new);
        @Override public Type<ResetInterlock> type() { return TYPE; }
    }

    /** C2S: a graphic panel node's settings from its screen: target and restart fill in percent, pull mode, emergency stop. */
    public record GraphicNodeSettings(BlockPos controller,int node,int target,int restart,boolean pull,boolean estop) implements CustomPacketPayload {
        static final Type<GraphicNodeSettings> TYPE=DcsPackets.typeOf("graphic_node_settings");
        static final StreamCodec<RegistryFriendlyByteBuf,GraphicNodeSettings> CODEC=StreamCodec.composite(POS,GraphicNodeSettings::controller,ByteBufCodecs.VAR_INT,GraphicNodeSettings::node,ByteBufCodecs.VAR_INT,GraphicNodeSettings::target,
            ByteBufCodecs.VAR_INT,GraphicNodeSettings::restart,ByteBufCodecs.BOOL,GraphicNodeSettings::pull,ByteBufCodecs.BOOL,GraphicNodeSettings::estop,GraphicNodeSettings::new);
        @Override public Type<GraphicNodeSettings> type() { return TYPE; }
    }

    /** Applies {@link GraphicNodeSettings} for a player: the screen must be loaded and within 8 blocks, the player allowed to build there, and the values valid. */
    public static boolean applyGraphic(net.minecraft.world.entity.player.Player player,GraphicNodeSettings p) {
        if (!(player.level() instanceof net.minecraft.server.level.ServerLevel level)) return false;
        if (!level.hasChunkAt(p.controller()) || !(level.getBlockEntity(p.controller()) instanceof net.createkombinat.block.entity.InstrumentBoardBlockEntity screen) || !screen.isController()) return false;
        var box=screen.screenBounds().deflate(1);var eye=player.getEyePosition();
        if (eye.distanceToSqr(Math.clamp(eye.x,box.minX,box.maxX),Math.clamp(eye.y,box.minY,box.maxY),Math.clamp(eye.z,box.minZ,box.maxZ))>64 || !player.getAbilities().mayBuild || !player.mayInteract(level,p.controller())) return false;
        return screen.apply(p.node(),p.target(),p.restart(),p.pull(),p.estop());
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1");
        registrar.playToServer(RequestSnapshot.TYPE,RequestSnapshot.CODEC,(p,c)->c.enqueueWork(()->{
            if (c.player() instanceof ServerPlayer player && access(player,p.terminal(),p.slot()) instanceof PlantNetworkSavedData.Network network)
                PacketDistributor.sendToPlayer(player,new SyncSnapshot(PidSnapshot.build(player.serverLevel(),network,player)));
        }));
        registrar.playToServer(GraphicNodeSettings.TYPE,GraphicNodeSettings.CODEC,(p,c)->c.enqueueWork(()->{ if (c.player() instanceof ServerPlayer player) applyGraphic(player,p); }));
        registrar.playToClient(SyncSnapshot.TYPE,SyncSnapshot.CODEC,(p,c)->c.enqueueWork(()->DcsClient.onSnapshot(p.snapshot())));
        registrar.playToServer(UpdateNodeLayout.TYPE,UpdateNodeLayout.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            var node=network==null ? null : PlantNetworkSavedData.byTag(network,p.tag());
            if (node==null || !Float.isFinite(p.x()) || !Float.isFinite(p.y())) return;
            node.canvasX=Math.clamp(p.x(),-CANVAS,CANVAS);node.canvasY=Math.clamp(p.y(),-CANVAS,CANVAS);node.placed=true;
            PlantNetworkSavedData.get(c.player().getServer()).setDirty();
        }));
        registrar.playToServer(RenameNode.TYPE,RenameNode.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            var node=network==null ? null : PlantNetworkSavedData.byTag(network,p.oldTag());
            if (node==null || !TAG.matcher(p.newTag()).matches() || PlantNetworkSavedData.byTag(network,p.newTag())!=null) return;
            var server=c.player().getServer();
            PlantNetworkSavedData.get(server).rename(network,node,p.newTag());
            // The transmitter would re-read the tag within a second; this just does it now when its chunk is loaded.
            for (var entry:network.nodes.entrySet()) if (entry.getValue()==node) {
                var home=server.getLevel(entry.getKey().dimension());
                if (home!=null && home.hasChunkAt(entry.getKey().pos()) && home.getBlockEntity(entry.getKey().pos()) instanceof InstrumentLinkBlockEntity transmitter) transmitter.retag(p.newTag());
            }
            if (c.player().level().getBlockEntity(p.terminal()) instanceof DcsTerminalBlockEntity terminal && p.oldTag().equals(terminal.slots[p.slot()].nodeTag)) terminal.show(p.slot(),p.newTag());
        }));
        registrar.playToServer(Rescan.TYPE,Rescan.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            if (network!=null) PlantNetworkSavedData.get(c.player().getServer()).rescan(((ServerPlayer)c.player()).serverLevel(),network);
        }));
        registrar.playToServer(SetTerminalNode.TYPE,SetTerminalNode.CODEC,(p,c)->c.enqueueWork(()->{
            if (c.player() instanceof ServerPlayer player && access(player,p.terminal(),p.slot()) instanceof PlantNetworkSavedData.Network network && PlantNetworkSavedData.byTag(network,p.tag())!=null
                && player.level().getBlockEntity(p.terminal()) instanceof DcsTerminalBlockEntity terminal) terminal.show(p.slot(),p.tag());
        }));
        registrar.playToServer(CommandValve.TYPE,CommandValve.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            var reason=network==null ? null : ValveCommands.command(c.player().getServer(),network,p.tag(),p.value());
            if (reason!=null) ValveCommands.refuse((ServerPlayer)c.player(),reason);
        }));
        registrar.playToServer(SavePreset.TYPE,SavePreset.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            if (network!=null) ValveCommands.save(c.player().getServer(),network,p.index(),p.name());
        }));
        registrar.playToServer(ApplyPreset.TYPE,ApplyPreset.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            var skipped=network==null ? null : ValveCommands.apply(c.player().getServer(),network,p.index());
            if (skipped!=null) ValveCommands.summary((ServerPlayer)c.player(),network,p.index(),skipped);
        }));
        registrar.playToServer(UpdateInterlock.TYPE,UpdateInterlock.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            var reason=network==null ? null : Interlocks.update(c.player().getServer(),network,p.rule());
            if (reason!=null) ValveCommands.refuse((ServerPlayer)c.player(),reason);
        }));
        registrar.playToServer(DeleteInterlock.TYPE,DeleteInterlock.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            if (network!=null) Interlocks.remove(c.player().getServer(),network,p.id());
        }));
        registrar.playToServer(ResetInterlock.TYPE,ResetInterlock.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            var reason=network==null ? null : Interlocks.reset(c.player().getServer(),network,p.id());
            if (reason!=null) ValveCommands.refuse((ServerPlayer)c.player(),reason);
        }));
        registrar.playToServer(ClearPreset.TYPE,ClearPreset.CODEC,(p,c)->c.enqueueWork(()->{
            var network=edit(c,p.terminal(),p.slot());
            if (network!=null) ValveCommands.clear(c.player().getServer(),network,p.index());
        }));
    }

    private static PlantNetworkSavedData.Network edit(IPayloadContext context,BlockPos terminal,int slot) {
        return context.player() instanceof ServerPlayer player ? edit(player,terminal,slot) : null;
    }

    /** Like {@link #access}, and the player must also be allowed to edit the network. */
    public static PlantNetworkSavedData.Network edit(ServerPlayer player,BlockPos terminal,int slot) {
        var network=access(player,terminal,slot);
        return network!=null && PlantNetworkSavedData.mayEdit(player,network) ? network : null;
    }

    /** The network of a terminal slot the player may use: the chunk is loaded, the player is within 8 blocks and the slot is filled with a network that exists. Null otherwise. */
    public static PlantNetworkSavedData.Network access(ServerPlayer player,BlockPos terminal,int slot) {
        var level=player.serverLevel();
        if (slot<0 || slot>3 || !level.hasChunkAt(terminal) || player.distanceToSqr(Vec3.atCenterOf(terminal))>64) return null;
        if (!(level.getBlockEntity(terminal) instanceof DcsTerminalBlockEntity be) || !be.slots[slot].present || be.slots[slot].network==null) return null;
        return PlantNetworkSavedData.get(level.getServer()).network(be.slots[slot].network);
    }
}
