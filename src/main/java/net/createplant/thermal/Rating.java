package net.createplant.thermal;

import java.util.List;
import net.createplant.CreatePlant;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** What a tank or pipe material holds: a temperature range and a highest pressure. */
public record Rating(double minKelvin,double maxKelvin,double maxPascal) {
    public String verdict(double kelvin,double pascal) { return kelvin<minKelvin ? "cold" : kelvin>maxKelvin ? "hot" : pascal>maxPascal ? "pressure" : "safe"; }
    /** How many times a gas is compressed into the same volume at the highest rated pressure. */
    public int gasRatio() { return (int)Math.clamp(maxPascal/1.25e5,1,64); }
    /** The range, then the contents' state in green inside it and red outside it. */
    public void describe(List<Component> lines,net.neoforged.neoforge.fluids.FluidStack contents) {
        describe(lines);
        if(!contents.isEmpty())lines.add(FluidState.describe(contents).copy().withStyle(verdict(FluidState.kelvin(contents),FluidState.pascal(contents)).equals("safe") ? ChatFormatting.GREEN : ChatFormatting.RED));
        net.createplant.mixture.MixtureGoggleHelper.appendPartials(lines,contents);
    }
    public void describe(List<Component> lines) {
        lines.add(Component.translatable("fluid_state."+CreatePlant.MOD_ID+".rating",FluidState.temperatureText(minKelvin),FluidState.temperatureText(maxKelvin),FluidState.pressureText(maxPascal)));
    }
}
