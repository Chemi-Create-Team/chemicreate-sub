package net.createkombinat.cloud;

import net.createkombinat.CreateKombinat;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.PlantWarnings;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record PipeJet(Vec3 mouth, Direction face, boolean narrow, int color, int buoyancy, float speed) implements CustomPacketPayload {
    private static final Type<PipeJet> TYPE = new Type<>(CreateKombinat.location("pipe_jet"));
    private static final StreamCodec<RegistryFriendlyByteBuf, PipeJet> CODEC = StreamCodec.of((buf, jet) -> {
        buf.writeVec3(jet.mouth);
        buf.writeEnum(jet.face);
        buf.writeBoolean(jet.narrow);
        buf.writeInt(jet.color);
        buf.writeByte(jet.buoyancy);
        buf.writeFloat(jet.speed);
    }, buf -> new PipeJet(buf.readVec3(), buf.readEnum(Direction.class), buf.readBoolean(), buf.readInt(), buf.readByte(), buf.readFloat()));

    @Override public Type<PipeJet> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (jet, context) ->
            context.enqueueWork(() -> net.createkombinat.client.GasCloudRenderer.jet(jet)));
    }

    public static void release(ServerLevel level, BlockPos exit, Vec3 mouth, Direction face, boolean narrow, FluidStack gas) {
        var parts = MixtureHelper.isMixture(gas) ? MixtureHelper.components(gas) : java.util.List.of(gas);
        for (var part : parts) if (GasClouds.supported(part)) GasClouds.release(level, exit, part);
        if (parts.isEmpty() || !PlantWarnings.pipe(level, mouth, gas)) return;
        int pick = level.random.nextInt(Math.max(1, gas.getAmount()));
        for (var part : parts) {
            if ((pick -= part.getAmount()) >= 0) continue;
            var style = GasCloudStyles.find(GasCloudStyles.id(part));
            int color = style == null ? GasCloudStyles.COLORLESS_PARTICLE : style.particleColor();
            int rise = style == null ? 0 : style.ceiling() ? 1 : -1;
            float speed = (float) Math.clamp(.05 + (FluidState.pascal(gas) - 101325) / 1500000, .05, .52);
            var jet = new PipeJet(mouth, face, narrow, color, rise, speed);
            PacketDistributor.sendToPlayersNear(level, null, mouth.x, mouth.y, mouth.z, 32, jet);
            break;
        }
    }
}
