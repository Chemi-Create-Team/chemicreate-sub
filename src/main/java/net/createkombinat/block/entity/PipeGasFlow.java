package net.createkombinat.block.entity;

import net.createkombinat.thermal.FluidForm;
import java.util.List;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.api.event.BlockEntityBehaviourEvent;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.createkombinat.registry.CETransport;
import net.createkombinat.cloud.GasClouds;
import net.createkombinat.registry.CEFluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** Recent committed gas throughput. Only the audible bands are sent to tracking clients. */
public final class PipeGasFlow extends BlockEntityBehaviour {
    public static final BehaviourType<PipeGasFlow> TYPE = new BehaviourType<>();
    private static final int SYNC_INTERVAL = 8;
    private static final int SILENCE_DELAY = 10;
    private long observed = Long.MIN_VALUE / 2;
    private long steamObserved = Long.MIN_VALUE / 2;
    private int volume, loud, synced;
    private static final double HIGH_PRESSURE_PA = 20e5;

    private PipeGasFlow(SmartBlockEntity pipe) { super(pipe); }

    public static void attach(BlockEntityBehaviourEvent event) {
        for (var type : List.of(AllBlockEntityTypes.FLUID_PIPE.get(), AllBlockEntityTypes.GLASS_FLUID_PIPE.get(),
                AllBlockEntityTypes.ENCASED_FLUID_PIPE.get(), AllBlockEntityTypes.SMART_FLUID_PIPE.get(),
                CETransport.PIPE.get(), CETransport.STAINLESS_PIPE_ENTITY.get(),
                CETransport.STAINLESS_ENCASED_PIPE_ENTITY.get(), CETransport.STAINLESS_GLASS_PIPE_ENTITY.get(), CETransport.STAINLESS_STRAIGHT_PIPE_ENTITY.get()))
            event.forType(type, pipe -> event.attach(new PipeGasFlow(pipe)));
    }

    @Override public BehaviourType<?> getType() { return TYPE; }
    public boolean highPressure() { return (synced & 8) != 0; }
    public boolean liquid() { return (synced & 16) != 0; }
    public int flowBand() { return synced & 7; }

    public void observe(long time, double pascal, int amount, boolean gas) {
        if (observed != time) {
            observed = time;
            volume = loud = 0;
        }
        if (!gas) loud = 2;
        else if (pascal >= HIGH_PRESSURE_PA) loud = 1;
        volume += Math.min(128 - volume, amount);
    }

    public void observeHighPressureSteam(long time) { steamObserved = time; }

    /** Each gas's recent throughput, decayed by RATE_DECAY a tick: what a junction weighs the gases meeting in it by. Server only, not saved. */
    private final java.util.Map<net.minecraft.resources.ResourceLocation, double[]> rates = new java.util.HashMap<>();
    private static final double RATE_DECAY = .9;

    /** Notes {@code amount} mB of {@code fluid} (a gas or gas mixture) passing this pipe at {@code time}, each component by its share. */
    public void observeGas(long time, FluidStack fluid, int amount) {
        net.createkombinat.mixture.MixtureContents contents;
        try { contents = net.createkombinat.mixture.MixtureHelper.extractContents(fluid); } catch (IllegalArgumentException error) { return; }
        int total = contents.totalAmount();
        if (total <= 0 || amount <= 0) return;
        for (var part : contents.amounts().entrySet()) {
            var rate = rates.computeIfAbsent(part.getKey(), id -> new double[]{0, time});
            rate[0] = rate[0] * Math.pow(RATE_DECAY, time - rate[1]) + (1 - RATE_DECAY) * amount * part.getValue() / (double) total;
            rate[1] = time;
        }
    }

    /** The recent throughput of the gas {@code id} at {@code time}, in mB a tick; 0 when none passed lately. */
    public double rate(net.minecraft.resources.ResourceLocation id, long time) {
        var rate = rates.get(id);
        return rate == null ? 0 : rate[0] * Math.pow(RATE_DECAY, time - rate[1]);
    }

    @Override public void unload() {
        // Create's copper pipe removes its block entity directly. The site must already be air,
        // which excludes chunk unloads and replacements such as adding casing.
        if (getWorld() instanceof ServerLevel level && level.getGameTime() - steamObserved < SILENCE_DELAY
            && level.hasChunkAt(getPos()) && level.getBlockState(getPos()).isAir())
            GasClouds.release(level, getPos(), FluidForm.STEAM.stack(250));
    }

    @Override public void tick() {
        var level = getWorld();
        if (level == null || level.isClientSide || (synced == 0 && volume == 0)) return;
        long time = level.getGameTime();
        var pos = getPos();
        if (Math.floorMod(time + pos.getX() + pos.getY() + pos.getZ(), SYNC_INTERVAL) != 0) return;
        int next = 0;
        if (time - observed < SILENCE_DELAY && volume > 0) {
            int band = volume < 8 ? 1 : volume < 32 ? 2 : volume < 128 ? 3 : 4;
            if (loud != 2 || volume >= 64) next = loud << 3 | band;
        } else {
            volume = 0;
        }
        if (next != synced) {
            synced = next;
            blockEntity.sendData();
        }
    }

    @Override public void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        if (packet && synced != 0) tag.putByte("GasFlow", (byte) synced);
    }

    @Override public void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        if (packet) synced = tag.getByte("GasFlow") & 31;
    }
}
