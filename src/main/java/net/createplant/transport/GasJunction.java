package net.createplant.transport;

import net.createplant.mixture.MixtureHelper;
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
