package net.createkombinat.dcs;

import net.createkombinat.CreateKombinat;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class DcsPackets {
    private DcsPackets() { }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String id) { return new CustomPacketPayload.Type<>(CreateKombinat.location(id)); }
    private static final StreamCodec<RegistryFriendlyByteBuf,BlockPos> POS=BlockPos.STREAM_CODEC.cast();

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
        registrar.playToServer(GraphicNodeSettings.TYPE,GraphicNodeSettings.CODEC,(p,c)->c.enqueueWork(()->{ if (c.player() instanceof ServerPlayer player) applyGraphic(player,p); }));
    }
}
