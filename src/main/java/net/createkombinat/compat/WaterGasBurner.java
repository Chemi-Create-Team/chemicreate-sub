package net.createkombinat.compat;

import com.mojang.serialization.Codec;
import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.safety.FlammableGas;
import net.createkombinat.thermal.Steam;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class WaterGasBurner {
    private static final int CHARGE = FluidType.BUCKET_VOLUME;
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, CreateKombinat.MOD_ID);
    private static final Supplier<AttachmentType<Integer>> PENDING = ATTACHMENTS.register("burner_water_gas",
        () -> AttachmentType.builder(() -> 0).serialize(Codec.intRange(0, CHARGE - 1)).build());

    private WaterGasBurner() { }

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        bus.addListener(WaterGasBurner::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, AllBlockEntityTypes.HEATER.get(),
            (burner, side) -> side != null && side != Direction.UP && available(burner) ? new Inlet(burner) : null);
    }

    private static boolean available(BlazeBurnerBlockEntity burner) {
        return !burner.isRemoved() && burner.getLevel() != null && !burner.stockKeeper
            && burner.getHeatLevelFromBlock() != HeatLevel.NONE;
    }

    /** The combustible part of a gas, by its components: what the burner burns, while steam and other gases only ride along. */
    private static int fuelVolume(FluidStack stack) {
        if (!MixtureHelper.gas(stack)) return 0;
        int volume=0;
        for (var part:MixtureHelper.components(stack)) if (FlammableGas.fuel(part)) volume+=part.getAmount();
        return volume;
    }

    /** A slice with no fuel in it that rides with the fuel gas: steam, alone or with the other gases of a mixture. */
    private static boolean steamOnly(FluidStack stack) {
        return Steam.is(stack) || MixtureHelper.isMixture(stack) && MixtureHelper.gas(stack) && MixtureHelper.components(stack).stream().anyMatch(Steam::is);
    }

    /** The fuel gas, in mB, that the burner has taken toward its next litre. */
    public static int held(BlazeBurnerBlockEntity burner) {
        return burner.getExistingData(PENDING).orElse(0);
    }

    private record Inlet(BlazeBurnerBlockEntity burner) implements IFluidHandler {
        private int pending() {
            return held(burner);
        }

        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return tank == 0 && available(burner) ? CHARGE : 0; }
        @Override public FluidStack getFluidInTank(int tank) {
            return getTankCapacity(tank) == 0 ? FluidStack.EMPTY : new FluidStack(CEProcessFluids.WATER_GAS.get(), pending());
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            return getTankCapacity(tank) != 0 && (fuelVolume(stack)>0 || steamOnly(stack));
        }

        @Override public int fill(FluidStack stack, FluidAction action) {
            if (stack.isEmpty() || !available(burner) || burner.getLevel().isClientSide) return 0;
            int dry=fuelVolume(stack);
            // Steam rides with the fuel gas by the thousand to the mB, so a small slice of it can be steam alone; the burner lets that go as it does the steam in a mixture.
            if (dry<=0) return steamOnly(stack) ? stack.getAmount() : 0;
            int held = pending();
            int accepted = (int)Math.min(stack.getAmount(),(long)(CHARGE-held)*stack.getAmount()/dry);
            int consumed=fuelVolume(MixtureHelper.portion(stack,accepted));
            if (consumed<=0) return 0;
            boolean complete = held + consumed >= CHARGE;

            // Route each full charge through the same fuel rules and burn time as a right-clicked bucket.
            var fuel = new ItemStack(CEProcessFluids.WATER_GAS.get().getBucket());
            if (!BlazeBurnerBlock.tryInsert(burner.getBlockState(), burner.getLevel(), burner.getBlockPos(),
                fuel, true, false, action.simulate() || !complete).getResult().consumesAction()) return 0;
            if (action.execute()) {
                if (complete) burner.removeData(PENDING);
                else burner.setData(PENDING, held + consumed);
                burner.setChanged();
            }
            return accepted;
        }

        @Override public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    }
}
