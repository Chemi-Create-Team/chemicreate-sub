package net.createkombinat.transport;

import net.createkombinat.mixture.MixtureHelper;
import net.neoforged.neoforge.fluids.FluidStack;

/** Where gas streams of different gases meet in a pipe junction they leave as one gas mixture; liquids and gas against liquid still collide as Create has it. */
public final class GasJunction {
    private GasJunction() { }

    /** What flows on from a junction that {@code carried} has reached when {@code incoming} joins it. {@code incoming} alone when they do not both carry gas or cannot mix. */
    public static FluidStack join(FluidStack carried, FluidStack incoming) {
        if (carried.isEmpty() || incoming.isEmpty() || !MixtureHelper.gas(carried) || !MixtureHelper.gas(incoming)) return incoming;
        if (!MixtureHelper.isMixture(carried) && !MixtureHelper.isMixture(incoming) && carried.getFluid() == incoming.getFluid()) return incoming;
        try {
            var have = MixtureHelper.extractContents(carried).amounts().keySet();
            var add = MixtureHelper.extractContents(incoming).amounts().keySet();
            if (have.equals(add)) return incoming;
            if (have.containsAll(add)) return carried;
            return add.containsAll(have) ? incoming : MixtureHelper.merge(carried, incoming, false);
        } catch (IllegalArgumentException error) {
            return incoming;
        }
    }

    /**
     * As {@link #join(FluidStack, FluidStack)} at the junction {@code pipe}, the mixture's shares set by how fast each gas has recently flowed through it
     * (see PipeGasFlow), not by the two streams' parcel sizes. The mixture as joined until every one of its gases has been seen passing.
     */
    public static FluidStack join(FluidStack carried, FluidStack incoming, net.minecraft.world.level.block.entity.BlockEntity pipe) {
        var joined = join(carried, incoming);
        if (!MixtureHelper.isMixture(joined) || !MixtureHelper.gas(joined) || pipe.getLevel() == null || pipe.getLevel().isClientSide
            || !(pipe instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity smart) || !(smart.getBehaviour(net.createkombinat.block.entity.PipeGasFlow.TYPE) instanceof net.createkombinat.block.entity.PipeGasFlow flow))
            return joined;
        try {
            var parts = MixtureHelper.extractContents(joined).amounts();
            long time = pipe.getLevel().getGameTime();
            var rates = new java.util.LinkedHashMap<net.minecraft.resources.ResourceLocation, Double>();
            double sum = 0;
            for (var id : parts.keySet()) {
                double rate = flow.rate(id, time);
                if (rate <= 1e-3) return joined;
                rates.put(id, rate);sum += rate;
            }
            // ponytail: rounded to whole mB of at least 1000 mB, so shares read to 0.1 %.
            int amount = Math.max(1000, joined.getAmount()), left = amount;
            var weighted = new java.util.HashMap<net.minecraft.resources.ResourceLocation, Integer>();
            var ids = new java.util.ArrayList<>(rates.keySet());
            for (int i = 0; i < ids.size(); i++) {
                int share = i == ids.size() - 1 ? left : Math.max(1, (int) Math.round(amount * rates.get(ids.get(i)) / sum));
                share = Math.min(share, left - (ids.size() - 1 - i));
                weighted.put(ids.get(i), share);left -= share;
            }
            var result = MixtureHelper.createStack(new net.createkombinat.mixture.MixtureContents(weighted), MixtureHelper.data(joined), false);
            return net.createkombinat.thermal.FluidState.with(result, net.createkombinat.thermal.FluidState.kelvin(joined), net.createkombinat.thermal.FluidState.pascal(joined));
        } catch (IllegalArgumentException error) {
            return joined;
        }
    }

    /** Whether two gas mixtures of the same gases differ in any gas's share by more than {@code tolerance} (a fraction). */
    public static boolean sharesDiffer(FluidStack a, FluidStack b, double tolerance) {
        if (!MixtureHelper.isMixture(a) || !MixtureHelper.isMixture(b) || !MixtureHelper.gas(a) || !MixtureHelper.gas(b)) return false;
        try {
            var first = MixtureHelper.extractContents(a);var second = MixtureHelper.extractContents(b);
            if (!first.amounts().keySet().equals(second.amounts().keySet())) return false;
            for (var id : first.amounts().keySet())
                if (Math.abs(first.amounts().get(id) / (double) first.totalAmount() - second.amounts().get(id) / (double) second.totalAmount()) > tolerance) return true;
            return false;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    /** Whether {@code joined} is a gas that carries everything {@code part} does and more: the pipe's flow after {@code part} met another gas. */
    public static boolean joins(FluidStack part, FluidStack joined) {
        if (!MixtureHelper.isMixture(joined) || !MixtureHelper.gas(joined) || part.isEmpty() || !MixtureHelper.gas(part)) return false;
        try {
            return MixtureHelper.extractContents(joined).amounts().keySet().containsAll(MixtureHelper.extractContents(part).amounts().keySet());
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    /** A pump's pure gas {@code stack} on its way into a pipe that has joined it with other gases, as a one-component mixture, so the receiver merges it with the rest instead of refusing it. */
    public static FluidStack component(FluidStack stack, FluidStack flow) {
        return !stack.isEmpty() && !MixtureHelper.isMixture(stack) && joins(stack, flow) ? MixtureHelper.gasPart(stack) : stack;
    }
}
