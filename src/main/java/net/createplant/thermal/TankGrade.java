package net.createplant.thermal;

import java.util.List;
import java.util.Set;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.block.entity.AmmoniaSeparatorBlockEntity;
import net.createplant.block.entity.GasHolderBlockEntity;
import net.createplant.block.entity.GasTankContainerBlockEntity;
import net.createplant.block.entity.HighPressureSeparatorBlockEntity;
import net.createplant.block.entity.HorizontalTankBlockEntity;
import net.createplant.registry.CETransport;
import net.createplant.transport.FluidHazards;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.FluidStack;

public enum TankGrade {
    STANDARD(150, 773.15, 20e5, Kind.ALL),
    LIQUID(150, 773.15, 20e5, Kind.LIQUID),
    REFRACTORY(773.15, FluidState.MAX_K, 2e5, Kind.LIQUID),
    GAS(150, 773.15, 200e5, Kind.GAS),
    STAINLESS(150, FluidState.MAX_K, 20e5, Kind.LIQUID, FluidHazards.Corrosion.ACID, FluidHazards.Corrosion.HALOGEN, FluidHazards.Corrosion.BASE),
    CRYOGENIC(0, 373, 20e5, Kind.LIQUID),
    OPEN(150, 373, 2e5, Kind.LIQUID),
    HOLDER(150, 373, 2e5, Kind.GAS),
    SEPARATOR(150, 773.15, 200e5, Kind.ALL);

    private enum Kind { ALL, LIQUID, GAS }
    public final Rating rating;
    private final Kind kind;
    private final Set<FluidHazards.Corrosion> resistance;

    TankGrade(double minKelvin, double maxKelvin, double maxPascal, Kind kind, FluidHazards.Corrosion... resistance) {
        this.rating=new Rating(minKelvin,maxKelvin,maxPascal);this.kind=kind;this.resistance=Set.of(resistance);
    }

    public int gasRatio() { return rating.gasRatio(); }
    public boolean accepts(FluidStack stack) { return incompatibility(stack).equals("safe"); }
    /** Whether the tank can hold the fluid at all; a fluid it is not rated for still goes in and wears it (see ContainmentWear). */
    public boolean storable(FluidStack stack) { return !incompatibility(stack).equals("fluid"); }
    public String incompatibility(FluidStack stack) {
        if (stack.isEmpty() || !FluidThermal.valid(stack)) return "fluid";
        if (net.createplant.mixture.MixtureHelper.isMixture(stack)) {
            if (!net.createplant.mixture.MixtureHelper.isMixableLiquid(stack) && !net.createplant.mixture.MixtureHelper.isMixableGas(stack)) return "fluid";

        }
        var properties=FluidHazards.of(stack);boolean gas=properties.gas();
        if (kind==Kind.GAS && !gas) return "liquid";
        if (kind==Kind.LIQUID && gas) return "gas";
        if (properties.corrosion()!=FluidHazards.Corrosion.NONE && !resistance.contains(properties.corrosion())) return "corrosion";
        return rating.verdict(properties.kelvin(),properties.pascal());
    }

    public void describe(List<Component> lines) { describe(lines, net.neoforged.neoforge.fluids.FluidStack.EMPTY, false); }

    /** The rated range and whether it holds liquids or gases, and with contents their state, green inside the rating and red outside it. */
    public void describe(List<Component> lines, net.neoforged.neoforge.fluids.FluidStack contents, boolean sneaking) {
        rating.describe(lines,contents);
        lines.add(Component.translatable("grade.create_refinery_n_reactors.tank.kind."+kind.name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** An item's lines: the scale and what it holds, or with Shift the ranges, what it holds and the corrosive fluids it holds against. */
    public void tooltip(List<Component> lines, boolean shift) {
        describe(lines, FluidStack.EMPTY, shift);
        if (shift) lines.add(FluidHazards.resistance(resistance));
    }

    /** The corrosion in a fluid that this tank is not rated for; NONE when it holds. */
    public FluidHazards.Corrosion attacking(FluidStack stack) {
        var corrosion=FluidHazards.of(stack).corrosion();
        return corrosion==FluidHazards.Corrosion.NONE || resistance.contains(corrosion) ? FluidHazards.Corrosion.NONE : corrosion;
    }

    private record Addon(Class<?> owner, java.util.function.Supplier<? extends Block> block, TankGrade grade) { }
    private static final java.util.List<Addon> ADDON = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Lets an addon give its own tank block and block entity a grade. */
    public static void register(Class<?> owner, java.util.function.Supplier<? extends Block> block, TankGrade grade) {
        ADDON.add(new Addon(owner, block, grade));
    }

    public static TankGrade of(com.simibubi.create.foundation.blockEntity.SmartBlockEntity owner) {
        if (owner instanceof AmmoniaSeparatorBlockEntity) return null;
        if (owner instanceof GasHolderBlockEntity) return HOLDER;
        if (owner instanceof HighPressureSeparatorBlockEntity) return SEPARATOR;
        if (owner instanceof GasTankContainerBlockEntity) return GAS;
        for (var addon : ADDON) if (addon.owner.isInstance(owner)) return addon.grade;
        if (owner instanceof HorizontalTankBlockEntity) return LIQUID;
        if (!(owner instanceof FluidTankBlockEntity)) return null;
        var grade=of(owner.getBlockState().getBlock());
        return grade==null ? STANDARD : grade;
    }

    /** The grade of a tank block, for its item as well as the placed tank; null for any other block. */
    public static TankGrade of(Block block) {
        for (var addon : ADDON) if (block == addon.block.get()) return addon.grade;
        if (block==com.simibubi.create.AllBlocks.FLUID_TANK.get() || block==CETransport.IRON_TANK.get()) return LIQUID;
        if (block==CETransport.GAS_RECEIVER.get() || block==CETransport.GAS_TANK_CONTAINER.get()) return GAS;
        if (block==CETransport.HIGH_PRESSURE_SEPARATOR.get()) return SEPARATOR;
        if (block==CETransport.CRYOGENIC_TANK.get()) return CRYOGENIC;
        if (block==net.createplant.registry.CEGasBell.TANK.get()) return HOLDER;
        if (block==net.createplant.registry.CEBlocks.TANK_CASING.get()) return OPEN;
        return null;
    }
}
