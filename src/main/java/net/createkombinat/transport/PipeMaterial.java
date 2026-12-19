package net.createkombinat.transport;

import java.util.EnumSet;
import java.util.Set;
import net.createkombinat.block.MaterialPipeBlock;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.Rating;
import net.createkombinat.transport.FluidHazards.Corrosion;
import net.minecraft.world.level.block.state.BlockState;

public enum PipeMaterial {
    COPPER(283.15,773.15,2e5),
    /** Austenitic stainless stays tough down to cryogenic temperatures and resists acids and alkalis, but not chlorine. */
    STAINLESS(0,FluidState.MAX_K,200e5,Corrosion.ACID,Corrosion.BASE),
    NICKEL_ALLOY(150,FluidState.MAX_K,200e5,Corrosion.ACID,Corrosion.FLUORIDE,Corrosion.HALOGEN,Corrosion.BASE),
    ZIRCONIUM(150,FluidState.MAX_K,200e5,Corrosion.ACID,Corrosion.HOT_ACID,Corrosion.BASE),
    /** Fired clay stoneware: proof against acids, hot ones included, and chlorine, but too brittle for pressure and etched by alkalis. */
    CERAMIC(150,773.15,2e5,Corrosion.ACID,Corrosion.HOT_ACID,Corrosion.HALOGEN),
    /** The pressure valves: an alloy body with acid-proof trim. */
    VALVE(0,FluidState.MAX_K,FluidState.MAX_PA,Corrosion.ACID,Corrosion.BASE);

    /** The temperature range and highest pressure the material carries. */
    public final Rating rating;
    private final Set<Corrosion> resists=EnumSet.of(Corrosion.NONE);
    PipeMaterial(double minKelvin,double maxKelvin,double maxPascal,Corrosion... resists) {
        this.rating=new Rating(minKelvin,maxKelvin,maxPascal);this.resists.addAll(Set.of(resists));
    }
    public boolean resists(Corrosion corrosion) { return resists.contains(corrosion); }
    /** Create's own pipe shapes: the copper ones and the stainless steel family built on them. */
    public boolean createPipe() { return this==COPPER || this==STAINLESS; }
    /** What patches a worn pipe of this material: a plate, an ingot or the resin of it. */

    public String incompatibility(FluidHazards.Properties fluid) {
        if (!resists(fluid.corrosion())) return "corrosion";
        return switch (rating.verdict(fluid.kelvin(),fluid.pascal())) { case "hot" -> "overheat";case "cold" -> "brittle";case String other -> other; };
    }
    public boolean carries(net.neoforged.neoforge.fluids.FluidStack stack) {
        return problem(stack).equals("safe");
    }
    public boolean carries(FluidHazards.Properties fluid) { return incompatibility(fluid).equals("safe"); }
    /** Why a fluid, liquid or gas, wears this material, or "safe"; a mixture wears it as its worst constituent does. */
    public String problem(net.neoforged.neoforge.fluids.FluidStack stack) {
        if(stack.isEmpty())return "safe";
        if(net.createkombinat.mixture.MixtureHelper.isMixture(stack)) {
            if(!net.createkombinat.mixture.MixtureHelper.isMixableGas(stack) && !net.createkombinat.mixture.MixtureHelper.isMixableLiquid(stack))return "fluid";
            for(var part:net.createkombinat.mixture.MixtureHelper.components(stack)) { String reason=problem(part);if(!reason.equals("safe"))return reason; }
            return "safe";
        }
        return incompatibility(FluidHazards.of(stack));
    }
    /** The material of a pipe block, Create's own or this mod's; null for anything that is not a pipe, such as a pump or a tank. */
    public static PipeMaterial pipe(BlockState state) {
        var block=state.getBlock();
        boolean pipe=block instanceof com.simibubi.create.content.fluids.pipes.FluidPipeBlock || block instanceof com.simibubi.create.content.fluids.pipes.EncasedPipeBlock
            || block instanceof com.simibubi.create.content.fluids.pipes.AxisPipeBlock;
        return pipe ? of(state) : null;
    }
    /** The material of a pipe or of a pump rated like its pipe: Create's mechanical pump is copper. Other pumps carry no rating. */
    public static PipeMaterial carrier(BlockState state) {
        var material=pipe(state);
        if (material!=null) return material;
        if (state.getBlock() instanceof net.createkombinat.block.MaterialPumpBlock pump) return pump.material();
        return state.is(com.simibubi.create.AllBlocks.MECHANICAL_PUMP.get()) ? COPPER : null;
    }
    public void describe(java.util.List<net.minecraft.network.chat.Component> lines) { rating.describe(lines); }

    /** Through goggles, only the carried fluid: its name, then its temperature, pressure and phase (red outside this pipe's rating), then a gas mixture's partial pressures. Nothing when it carries none. */
    public void describe(java.util.List<net.minecraft.network.chat.Component> lines, net.neoforged.neoforge.fluids.FluidStack contents, boolean sneaking) {
        if (contents.isEmpty()) return;
        lines.add(contents.getHoverName());
        lines.add(net.createkombinat.thermal.FluidState.describe(contents).copy().withStyle(rating.verdict(net.createkombinat.thermal.FluidState.kelvin(contents), net.createkombinat.thermal.FluidState.pascal(contents)).equals("safe")
            ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED));
        net.createkombinat.mixture.MixtureGoggleHelper.appendPartials(lines, contents);
    }
    /** An item's lines: the scale, or with Shift the ranges and the corrosive fluids the material holds against. */
    public void tooltip(java.util.List<net.minecraft.network.chat.Component> lines, boolean shift) {
        rating.describe(lines);
        if (shift) lines.add(FluidHazards.resistance(resists));
    }
    /** The corrosion that attacks this material in a fluid, from its worst constituent for a mixture; NONE when the material holds. */
    public Corrosion attacking(net.neoforged.neoforge.fluids.FluidStack stack) {
        if (stack.isEmpty()) return Corrosion.NONE;
        if (net.createkombinat.mixture.MixtureHelper.isMixture(stack)) {
            for (var part : net.createkombinat.mixture.MixtureHelper.components(stack)) { var corrosion = attacking(part);if (corrosion != Corrosion.NONE) return corrosion; }
            return Corrosion.NONE;
        }
        var corrosion = FluidHazards.of(stack).corrosion();
        return resists(corrosion) ? Corrosion.NONE : corrosion;
    }
    /** The fluid a pipe or pump is carrying now, from the flows its transport keeps on each side; empty when it carries none. */
    public static net.neoforged.neoforge.fluids.FluidStack contents(net.minecraft.world.level.block.entity.BlockEntity pipe) {
        if (!(pipe instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity smart)) return net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        var transport = smart.getBehaviour(com.simibubi.create.content.fluids.FluidTransportBehaviour.TYPE);
        if (transport != null) for (var side : net.minecraft.core.Direction.values()) {
            var flow = transport.getFlow(side);
            if (flow != null && !flow.fluid.isEmpty()) return flow.fluid;
        }
        return net.neoforged.neoforge.fluids.FluidStack.EMPTY;
    }
    public static PipeMaterial of(BlockState state) {
        if (state.getBlock() instanceof MaterialPipeBlock pipe) return pipe.material;
        if (state.getBlock() instanceof net.createkombinat.block.PressureValveBlock) return VALVE;
        if (state.getBlock() instanceof net.createkombinat.block.StainlessPipeBlock || state.getBlock() instanceof net.createkombinat.block.StainlessGlassPipeBlock
            || state.getBlock() instanceof net.createkombinat.block.StainlessEncasedPipeBlock) return STAINLESS;
        return COPPER;
    }
}
