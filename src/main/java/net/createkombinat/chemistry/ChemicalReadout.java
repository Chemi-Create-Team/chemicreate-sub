package net.createkombinat.chemistry;

import java.util.Locale;
import net.createkombinat.CreateKombinat;
import net.createkombinat.thermal.FluidState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

public final class ChemicalReadout {
    public static final String KEY = "chemical_ui." + CreateKombinat.MOD_ID + ".";

    private static final double VERY_HOT_K = 773.15;

    private ChemicalReadout() { }

    public static Component name(FluidStack fluid) {
        var name = fluid.getHoverName().copy();
        var info = FluidChemicalRegistry.of(fluid);
        if (info == null) return name;
        var formula = info.formula().equals("…") ? Component.translatable(KEY + "variable_composition") : Component.literal(info.formula());
        return name.append(Component.literal(" (").append(formula).append(")").withStyle(ChatFormatting.AQUA));
    }

    public static Component hazards(FluidStack fluid) {
        var info = FluidChemicalRegistry.of(fluid);
        if (info == null || info.hazards().isEmpty()) return null;
        var values = Component.empty();
        for (var hazard : info.hazards()) {
            if (!values.getSiblings().isEmpty()) values.append(" · ");
            values.append(Component.translatable(KEY + "hazard." + hazard.name().toLowerCase(Locale.ROOT)));
        }
        return values.withStyle(ChatFormatting.YELLOW);
    }

    public static Component contents(FluidStack fluid, int capacity) {
        return capacity > 0 ? Component.translatable(KEY + "contents", name(fluid), number(fluid.getAmount()), number(capacity))
            : Component.translatable(KEY + "amount", name(fluid), number(fluid.getAmount()));
    }

    /** The current temperature in °C, green inside the rated range (NaN bounds: no range) and gold outside it. */
    public static Component heat(double kelvin, double minimum, double maximum) {
        return reading("heat", kelvin, minimum, maximum, FluidState::temperatureText);
    }

    public static Component pressure(double pascal, double minimum, double maximum) {
        return reading("pressure", pascal, minimum, maximum, FluidState::pressureText);
    }

    /** A heated process: in range from 500 °C, where the old very hot band began. */
    public static Component processHeat(double kelvin) {
        return heat(kelvin, VERY_HOT_K, FluidState.MAX_K);
    }

    private static Component reading(String kind, double current, double minimum, double maximum, java.util.function.DoubleFunction<Component> text) {
        boolean ranged = !Double.isNaN(minimum) && !Double.isNaN(maximum);
        var value = Component.empty().append(text.apply(current)).withStyle(!ranged ? ChatFormatting.WHITE : current >= minimum && current <= maximum ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        var range = ranged ? Component.literal("(").append(text.apply(minimum)).append(" … ").append(text.apply(maximum)).append(")").withStyle(ChatFormatting.GRAY) : Component.empty();
        return Component.translatable(KEY + kind + "_bar", value, range);
    }

    public static Component warning(Component reason) {
        return Component.translatable(KEY + "warning", reason).withStyle(ChatFormatting.GOLD);
    }

    private static String number(int amount) { return String.format(Locale.ROOT, "%,d", amount); }
}
