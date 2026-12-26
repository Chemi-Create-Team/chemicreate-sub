package net.createkombinat.cloud;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.createkombinat.thermal.FluidForm;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public final class GasCloudStyles {
    public static final int COLORLESS_PARTICLE = 0x70E4EFF7;

    public record Style(boolean ceiling, Integer color, int outdoorDivisor) {
        // A colorless gas has a visible tracer but does not tint the camera fog.
        public int particleColor() { return color == null ? COLORLESS_PARTICLE : 0x99000000 | color; }

        public Style {
            if (outdoorDivisor < 1 || outdoorDivisor > 2400) throw new IllegalArgumentException("Invalid outdoor divisor");
            if (color != null && (color < 0 || color > 0xFFFFFF)) throw new IllegalArgumentException("Expected a 24-bit RGB color");
        }
    }

    private static final class Styles {
        private static final Map<String, Style> BY_ID = defaults();

        private static Map<String, Style> defaults() {
            var result = new ConcurrentHashMap<String, Style>();
            var steam = new Style(true, 0xF5F8FF, 6);
            for (var form : new FluidForm[] {FluidForm.STEAM, FluidForm.HIGH_PRESSURE_STEAM, FluidForm.SUPERHEATED_STEAM}) result.put(id(form), steam);
            return result;
        }
    }

    /** Styles registered by fluid id during mod construction, before the fluids themselves can be resolved. */
    private static final Map<String, Style> NAMED = new ConcurrentHashMap<>();

    private GasCloudStyles() { }

    public static void register(Fluid fluid, Style style) { Styles.BY_ID.put(id(fluid), style); }
    public static void register(String fluidId, Style style) { NAMED.put(fluidId, style); }

    static String id(Fluid fluid) {
        var key = BuiltInRegistries.FLUID.getKey(fluid);
        return key.getNamespace() + ":" + key.getPath().replace("flowing_", "");
    }
    /** A substance in a state it once had its own entry for keeps that entry's style, so gaseous water clouds as steam. */
    static String id(FluidStack stack) {
        for (var form : FluidForm.of(stack.getFluid()))
            if (find(id(form)) != null && form.matches(stack)) return id(form);
        return id(stack.getFluid());
    }
    static String id(FluidForm form) { return net.createkombinat.CreateKombinat.MOD_ID + ":" + form.id(); }
    static Style find(String fluidId) {
        var style = Styles.BY_ID.get(fluidId);
        return style != null ? style : NAMED.get(fluidId);
    }
}
