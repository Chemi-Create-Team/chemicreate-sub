package net.createkombinat.thermal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.createkombinat.registry.CEThermal;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.fluids.FluidStack;

/** Water vapour and CO2 carried by air, in mole ppm. Absent component means perfectly dry, CO2-free air. */
public final class AirImpurities {
    public record Content(int waterPpm,int co2Ppm) {
        public static final Content NONE=new Content(0,0);
        public static final Codec<Content> CODEC=RecordCodecBuilder.create(i->i.group(Codec.intRange(0,1_000_000).fieldOf("water").forGetter(Content::waterPpm),Codec.intRange(0,1_000_000).fieldOf("co2").forGetter(Content::co2Ppm)).apply(i,Content::new));
        public static final StreamCodec<RegistryFriendlyByteBuf,Content> STREAM_CODEC=StreamCodec.composite(ByteBufCodecs.VAR_INT,Content::waterPpm,ByteBufCodecs.VAR_INT,Content::co2Ppm,Content::new);
    }
    public static final Content NONE=Content.NONE;
    public static final Content AMBIENT=new Content(11500,420);
    private AirImpurities() { }
    public static Content of(FluidStack stack) { return stack.isEmpty() ? NONE : stack.getOrDefault(CEThermal.AIR_IMPURITIES.get(),NONE); }
    public static FluidStack with(FluidStack stack,Content content) {
        var copy=stack.copy();
        if(content.waterPpm()==0 && content.co2Ppm()==0)copy.remove(CEThermal.AIR_IMPURITIES.get());else if(!copy.isEmpty())copy.set(CEThermal.AIR_IMPURITIES.get(),content);
        return copy;
    }
    public static boolean dry(FluidStack stack) { var c=of(stack);return c.waterPpm()<=1 && c.co2Ppm()<=1; }
    /** Sets result's impurities to the amount-weighted average of stored (its current amount) and incoming (accepted). */
    static void mixInto(FluidStack result,FluidStack stored,FluidStack incoming,int accepted) {
        var a=of(stored);var b=of(incoming);
        if(a.equals(NONE) && b.equals(NONE))return;
        long total=(long)stored.getAmount()+accepted,half=total/2;
        var mixed=new Content((int)((a.waterPpm()*(long)stored.getAmount()+b.waterPpm()*(long)accepted+half)/total),(int)((a.co2Ppm()*(long)stored.getAmount()+b.co2Ppm()*(long)accepted+half)/total));
        if(mixed.equals(NONE))result.remove(CEThermal.AIR_IMPURITIES.get());else result.set(CEThermal.AIR_IMPURITIES.get(),mixed);
    }
    /** Water vapour at saturation as mole ppm of the gas at that pressure: Magnus over water above 273.15 K, over ice below. */
    public static int saturationWaterPpm(double kelvin,double pascal) {
        double c=kelvin-273.15;
        double sat=kelvin>273.15 ? 611.2*Math.exp(17.62*c/(243.12+c)) : 611.2*Math.exp(22.46*c/(272.62+c));
        return (int)Math.min(1_000_000,sat/pascal*1e6);
    }
}
