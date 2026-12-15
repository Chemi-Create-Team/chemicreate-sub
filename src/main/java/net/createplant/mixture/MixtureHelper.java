package net.createplant.mixture;

import java.util.Map;
import java.util.TreeMap;
import net.createplant.thermal.FluidIdentity;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.FluidThermal;
import net.createplant.registry.CEThermal;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.resources.ResourceLocation;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CEMixtures;
import net.createplant.registry.CEProcessFluids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public final class MixtureHelper {
    public record Removal(FluidStack sample, FluidStack remaining) { }
    private MixtureHelper() { }
    public static boolean isMixture(FluidStack stack) { return stack.getFluid() instanceof MixtureFluid; }
    public static MixtureContents extractContents(FluidStack stack) {
        if (stack.isEmpty()) return MixtureContents.EMPTY;
        if (isAir(stack)) return airContents(stack.getAmount());
        if (legacy(stack)) return legacyContents(stack);
        if (!isMixture(stack)) return new MixtureContents(Map.of(BuiltInRegistries.FLUID.getKey(source(stack.getFluid())), stack.getAmount()));
        var contents = stack.get(CEMixtures.MIXTURE_CONTENTS.get());
        if (contents == null || contents.totalAmount() != stack.getAmount()) throw new IllegalArgumentException("Mixture component volume does not match its stack");
        return contents;
    }
    /** Air is a mixture too: 780 nitrogen, 210 oxygen and 10 other gases (argon and the rest) in every 1000 mB. */
    public static boolean composite(FluidStack stack) { return isMixture(stack) || isAir(stack) || legacy(stack); }
    private static boolean isAir(FluidStack stack) { return !stack.isEmpty() && source(stack.getFluid()).isSame(net.createplant.registry.CEFluids.AIR_GAS.get()); }
    public static MixtureContents airContents(int amount) {
        if (amount <= 0) return MixtureContents.EMPTY;
        return new MixtureContents(Map.of(BuiltInRegistries.FLUID.getKey(net.createplant.registry.CEFluids.NITROGEN_GAS.get()), 780,
            BuiltInRegistries.FLUID.getKey(net.createplant.registry.CEFluids.OXYGEN_GAS.get()), 210,
            BuiltInRegistries.FLUID.getKey(CEMixtures.OTHER_GASES.get()), 10)).resized(amount);
    }
    private static boolean legacy(FluidStack stack) {
        if (stack.isEmpty()) return false;
        var fluid = source(stack.getFluid());
        return fluid.isSame(CEProcessFluids.WATER_GAS.get()) || fluid.isSame(CEProcessFluids.PURIFIED_SYNGAS.get())
            || fluid.isSame(CEProcessFluids.SYNTHESIS_GAS.get()) || fluid.isSame(CEProcessFluids.COLD_SYNTHESIS_MIXTURE.get());
    }
    /** The four fixed syngas fluids of old worlds are mixtures too: water gas and purified syngas CO 1 : H2 1, synthesis gas N2 1 : H2 3, cold synthesis mixture NH3 1 : N2 2 : H2 6. */
    private static MixtureContents legacyContents(FluidStack stack) {
        var fluid = source(stack.getFluid());
        var carbonMonoxide = BuiltInRegistries.FLUID.getKey(CEProcessFluids.CARBON_MONOXIDE.get());
        var hydrogen = BuiltInRegistries.FLUID.getKey(CEFluids.HYDROGEN_GAS.get());
        var nitrogen = BuiltInRegistries.FLUID.getKey(CEFluids.NITROGEN_GAS.get());
        var parts = fluid.isSame(CEProcessFluids.SYNTHESIS_GAS.get()) ? Map.of(nitrogen, 1, hydrogen, 3)
            : fluid.isSame(CEProcessFluids.COLD_SYNTHESIS_MIXTURE.get()) ? Map.of(BuiltInRegistries.FLUID.getKey(CEFluids.AMMONIA_GAS.get()), 1, nitrogen, 2, hydrogen, 6)
            : Map.of(carbonMonoxide, 1, hydrogen, 1);
        return new MixtureContents(parts).resized(stack.getAmount());
    }
    private static Fluid source(Fluid fluid) { return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid; }
    public static FluidStack createStack(MixtureContents contents, boolean unwrapIfPure) {
        return createStack(contents,MixtureData.EMPTY,unwrapIfPure);
    }

    public static boolean gas(FluidStack stack) {
        if(stack.isEmpty())return false;
        return isMixture(stack) ? stack.getFluidType()==CEMixtures.GAS_TYPE.get() : FluidState.gas(stack);
    }

    public static boolean isMixableGas(FluidStack stack) {
        return gas(stack) && (!isMixture(stack) || validContents(stack));
    }

    private static boolean validContents(FluidStack stack) {
        try {
            return extractContents(stack).amounts().keySet().stream().allMatch(id ->
                BuiltInRegistries.FLUID.containsKey(id) && !(BuiltInRegistries.FLUID.get(id) instanceof MixtureFluid));
        } catch (IllegalArgumentException error) { return false; }
    }

    private static Map<ResourceLocation,FluidStack> parts(MixtureContents contents,MixtureData data) {
        var parts=new TreeMap<ResourceLocation,FluidStack>();
        for(var entry:contents.amounts().entrySet()) {
            var id=entry.getKey();
            if(!BuiltInRegistries.FLUID.containsKey(id))throw new IllegalArgumentException("Unknown mixture component "+id);
            var fluid=BuiltInRegistries.FLUID.get(id);
            if(fluid instanceof MixtureFluid || fluid.defaultFluidState().isEmpty())throw new IllegalArgumentException("Invalid mixture component "+id);
            var part=new FluidStack(fluid.builtInRegistryHolder(),entry.getValue(),data.components().getOrDefault(id,DataComponentPatch.EMPTY));
            parts.merge(BuiltInRegistries.FLUID.getKey(source(part.getFluid())),part,(first,second)->{
                if(FluidThermal.mixable(first,second))return FluidThermal.mix(first,second,second.getAmount());
                return first.copyWithAmount(Math.addExact(first.getAmount(),second.getAmount()));
            });
        }
        return parts;
    }

    private static void writeComponents(FluidStack stack,Map<ResourceLocation,FluidStack> parts) {
        var amounts=new TreeMap<ResourceLocation,Integer>();
        var patches=new TreeMap<ResourceLocation,DataComponentPatch>();
        parts.forEach((id,part)->{
            amounts.put(id,part.getAmount());
            patches.put(id,part.getComponentsPatch());
        });
        stack.set(CEMixtures.MIXTURE_CONTENTS.get(),new MixtureContents(amounts));
        var data=new MixtureData(patches);
        if(!data.components().isEmpty())stack.set(CEMixtures.MIXTURE_DATA.get(),data);
        else stack.remove(CEMixtures.MIXTURE_DATA.get());
    }

    private static void applyAverageState(FluidStack stack,Map<ResourceLocation,FluidStack> parts) {
        double kelvin=0,pascal=0;long amount=0;
        for(var part:parts.values()) {
            kelvin+=FluidState.kelvin(part)*part.getAmount();
            pascal+=FluidState.pascal(part)*part.getAmount();
            amount+=part.getAmount();
        }
        if(amount==0)return;
        if(!stack.has(CEThermal.KELVIN.get()))FluidState.setKelvin(stack,kelvin/amount);
        if(!stack.has(CEThermal.PASCAL.get()))FluidState.setPascal(stack,pascal/amount);
    }

    public static MixtureData data(FluidStack stack) {
        if (stack.isEmpty()) return MixtureData.EMPTY;
        if(isMixture(stack))return stack.getOrDefault(CEMixtures.MIXTURE_DATA.get(),MixtureData.EMPTY).forContents(extractContents(stack));
        var copy = stack.copy();net.createplant.safety.RadiationHooks.get().stamp(copy);
        if (isAir(stack) || legacy(stack)) {
            var patches = new java.util.TreeMap<net.minecraft.resources.ResourceLocation, net.minecraft.core.component.DataComponentPatch>();
            for (var id : extractContents(stack).amounts().keySet()) patches.put(id, copy.getComponentsPatch());
            return new MixtureData(patches);
        }
        return new MixtureData(Map.of(BuiltInRegistries.FLUID.getKey(source(copy.getFluid())), copy.getComponentsPatch()));
    }
    /** The parts of a mixture, or none when the stack carries no matching contents, for checks that must not throw on a bare mixture. */
    public static java.util.List<FluidStack> partsOrNone(FluidStack stack) {
        var contents = isMixture(stack) ? stack.get(CEMixtures.MIXTURE_CONTENTS.get()) : null;
        return contents == null || contents.totalAmount() != stack.getAmount() ? java.util.List.of() : components(stack);
    }
    public static java.util.List<FluidStack> components(FluidStack stack) {
        var contents = extractContents(stack);var data = data(stack);
        // A gas mixture has one temperature and pressure, the carrier's, whatever the components carried when they were mixed.
        boolean shared = isMixture(stack) && gas(stack);
        return contents.amounts().entrySet().stream().map(entry -> {
            var part = new FluidStack(BuiltInRegistries.FLUID.get(entry.getKey()).builtInRegistryHolder(), entry.getValue(),
                data.components().getOrDefault(entry.getKey(), net.minecraft.core.component.DataComponentPatch.EMPTY));
            if (shared) {
                var kelvin = stack.get(CEThermal.KELVIN.get());var pascal = stack.get(CEThermal.PASCAL.get());
                if (kelvin != null) FluidState.setKelvin(part, kelvin);
                if (pascal != null) FluidState.setPascal(part, pascal);
            }
            return part;
        }).toList();
    }

    /** Removes one selected constituent for reactions and liquid layers, preserving the rest of the parcel. */
    public static Removal removeComponent(FluidStack mixture, FluidStack component, int amount) {
        if (amount <= 0 || component.isEmpty() || !composite(mixture)) return new Removal(FluidStack.EMPTY, mixture);
        var id = BuiltInRegistries.FLUID.getKey(component.getFluid());
        var contents = extractContents(mixture);
        int available = contents.amounts().getOrDefault(id, 0);
        int extracted = Math.min(amount, available);
        if (extracted <= 0) return new Removal(FluidStack.EMPTY, mixture);
        var remaining = new TreeMap<>(contents.amounts());
        remaining.put(id, available - extracted);
        var data = data(mixture);
        var sample = new FluidStack(component.getFluid().builtInRegistryHolder(), extracted,
            data.components().getOrDefault(id, DataComponentPatch.EMPTY));
        return new Removal(sample, createStack(new MixtureContents(remaining), data, true, gas(mixture)));
    }
    public static FluidStack createStack(MixtureContents contents,MixtureData data,boolean unwrap) {
        return createStack(contents,data,unwrap,null);
    }

    private static FluidStack createStack(MixtureContents contents,MixtureData data,boolean unwrap,Boolean gasCarrier) {
        int total=contents.totalAmount();
        if(total==0)return FluidStack.EMPTY;
        var parts=parts(contents,data);
        boolean gaseous=gasCarrier!=null ? gasCarrier : gas(parts.values().iterator().next());
        if(gasCarrier==null && parts.values().stream().anyMatch(part->gas(part)!=gaseous))
            throw new IllegalArgumentException("A mixture cannot hold both gases and liquids");
        if(unwrap && parts.size()==1) {
            var single=parts.values().iterator().next();
            if(gas(single)==gaseous)return single;
        }
        var result=new FluidStack(gaseous ? CEMixtures.GAS_MIXTURE.get() : CEMixtures.CHEMICAL_MIXTURE.get(),total);
        writeComponents(result,parts);
        applyAverageState(result,parts);
        return result;
    }

    public static FluidStack merge(FluidStack first, FluidStack second, boolean unwrap) {
        if(second.isEmpty())return first.copy();
        if(first.isEmpty())return isMixture(second) ? second.copy() : createStack(extractContents(second),data(second),unwrap,gas(second));
        if(gas(first)!=gas(second))throw new IllegalArgumentException("A mixture cannot hold both gases and liquids");
        var a = extractContents(first);var b = extractContents(second);var patches = new java.util.TreeMap<>(data(first).components());
        var incoming = data(second);
        for (var entry : b.amounts().entrySet()) {
            var id = entry.getKey();var patch = incoming.components().getOrDefault(id, net.minecraft.core.component.DataComponentPatch.EMPTY);
            if (a.amounts().containsKey(id)) {
                var original = new FluidStack(BuiltInRegistries.FLUID.get(id).builtInRegistryHolder(), a.amounts().get(id), patches.getOrDefault(id, net.minecraft.core.component.DataComponentPatch.EMPTY));
                var added = new FluidStack(BuiltInRegistries.FLUID.get(id).builtInRegistryHolder(), entry.getValue(), patch);
                if (!net.createplant.thermal.FluidThermal.mixable(original, added)) throw new IllegalArgumentException("Incompatible properties of mixture component " + id);
                patch = net.createplant.thermal.FluidThermal.mix(original, added, added.getAmount()).getComponentsPatch();
            }
            patches.put(id, patch);
        }
        var result=createStack(a.merge(b),new MixtureData(patches),unwrap,gas(first));
        double kelvin=FluidState.average(FluidState.kelvin(first),first.getAmount(),FluidState.kelvin(second),second.getAmount());
        double pascal=FluidState.average(FluidState.pascal(first),first.getAmount(),FluidState.pascal(second),second.getAmount());
        if(!isMixture(result) && FluidState.gas(result,kelvin,pascal)!=gas(first))
            result=createStack(a.merge(b),new MixtureData(patches),false,gas(first));
        return FluidState.with(result,kelvin,pascal);
    }
    /** A part of a gas stream as part of a gas mixture, even when cold and alone its own state would read as liquid, so it joins the gas held beside it. */
    public static FluidStack gasPart(FluidStack part) {
        return isMixture(part) || gas(part) ? part.copy() : createStack(extractContents(part),data(part),false,true);
    }
    public static boolean isMixableLiquid(FluidStack stack) {
        return !stack.isEmpty() && !gas(stack) && (!isMixture(stack) || validContents(stack));
    }

    public static FluidStack portion(FluidStack stack, int amount) {
        return isMixture(stack) ? withContents(stack,extractContents(stack).split(amount).extracted()) : stack.copyWithAmount(amount);
    }

    public static FluidStack remainder(FluidStack stack, int removed) {
        return isMixture(stack) ? withContents(stack,extractContents(stack).split(removed).remaining()) : stack.copyWithAmount(stack.getAmount()-removed);
    }

    private static FluidStack withContents(FluidStack original,MixtureContents contents) {
        int amount=contents.totalAmount();
        if(amount==0)return FluidStack.EMPTY;
        var result=original.copyWithAmount(amount);
        result.set(CEMixtures.MIXTURE_CONTENTS.get(),contents);
        var patches=data(original).forContents(contents);
        result.set(CEMixtures.MIXTURE_DATA.get(),patches.components().isEmpty() ? null : patches);
        return result;
    }
}
