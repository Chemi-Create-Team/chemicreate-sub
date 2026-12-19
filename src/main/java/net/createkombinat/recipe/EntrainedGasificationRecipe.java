package net.createkombinat.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CERecipeTypes;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.Steam;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * Steam gasification of one fuel item: C + H2O gives {@code carbon} mB each of CO and H2, then the water-gas shift CO + H2O = CO2 + H2 settles
 * at the furnace's temperature in the steam that rides along, and the fuel's sulfur leaves as H2S. A mB of every gas, steam included, is the same
 * number of moles ({@code Moles.PER_GAS_MILLIBUCKET}), so the equilibrium is solved in mB.
 */
public record EntrainedGasificationRecipe(Ingredient ingredient, SizedFluidIngredient steam,
    int duration, int carbon, List<Sulfur> sulfur, int steamCarryover) implements Recipe<RecipeInput> {

    /** The parts per thousand of the carbon amount that the fuel gives as hydrogen sulfide. */
    public record Sulfur(Ingredient ingredient, int permille) {
        private static final Codec<Sulfur> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(Sulfur::ingredient),
            Codec.intRange(1, 1000).fieldOf("permille").forGetter(Sulfur::permille)
        ).apply(instance, Sulfur::new));
    }

    private static final double OUTLET_KELVIN = 573.15, REACTION_KELVIN = 1073.15;

    private static final MapCodec<EntrainedGasificationRecipe> CODEC = RecordCodecBuilder.<EntrainedGasificationRecipe>mapCodec(instance -> instance.group(
        Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(EntrainedGasificationRecipe::ingredient),
        SizedFluidIngredient.FLAT_CODEC.fieldOf("steam").forGetter(EntrainedGasificationRecipe::steam),
        Codec.intRange(1, 72000).fieldOf("duration").forGetter(EntrainedGasificationRecipe::duration),
        Codec.intRange(1, 8000).fieldOf("carbon").forGetter(EntrainedGasificationRecipe::carbon),
        Sulfur.CODEC.listOf().optionalFieldOf("sulfur", List.of()).forGetter(EntrainedGasificationRecipe::sulfur),
        Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("steam_carryover", 0).forGetter(EntrainedGasificationRecipe::steamCarryover)
    ).apply(instance, EntrainedGasificationRecipe::new)).validate(recipe ->
        recipe.steamCarryover() <= recipe.steam().amount()
            ? DataResult.success(recipe) : DataResult.error(() -> "Steam carryover exceeds the steam feed"));
    private static final StreamCodec<RegistryFriendlyByteBuf, EntrainedGasificationRecipe> STREAM =
        ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

    /** The equilibrium constant of CO + H2O = CO2 + H2: log10 K = 2073 / T - 2.029. */
    public static double shiftConstant(double kelvin) { return Math.pow(10, 2073 / kelvin - 2.029); }

    /** How far CO + H2O = CO2 + H2 runs forward from the given amounts to equilibrium at the temperature (bisection; the quotient grows with the extent). */
    public static double shiftExtent(double carbonMonoxide, double hydrogen, double carbonDioxide, double water, double kelvin) {
        double k = shiftConstant(kelvin), low = -Math.min(carbonDioxide, hydrogen), high = Math.min(carbonMonoxide, water);
        for (int i = 0; i < 60; i++) {
            double x = (low + high) / 2;
            if ((carbonDioxide + x) * (hydrogen + x) > k * (carbonMonoxide - x) * (water - x)) high = x;
            else low = x;
        }
        return (low + high) / 2;
    }

    /** The gas of one batch of the given fuel at the furnace temperature: a CO / H2 / CO2 / H2S / steam mixture leaving hot with the carried steam. */
    public FluidStack product(ItemStack fuel, double kelvin) {
        int shifted = (int) Math.round(shiftExtent(carbon, carbon, 0, steamCarryover, kelvin));
        int hydrogenSulfide = 0;
        for (var entry : sulfur) if (entry.ingredient().test(fuel)) hydrogenSulfide = Math.round(carbon * entry.permille() / 1000f);
        var product = FluidStack.EMPTY;
        for (var part : List.of(gas(CEProcessFluids.CARBON_MONOXIDE.get(), carbon - shifted), gas(CEFluids.HYDROGEN_GAS.get(), carbon + shifted),
            gas(CEProcessFluids.CARBON_DIOXIDE.get(), shifted), gas(CEProcessFluids.HYDROGEN_SULFIDE.get(), hydrogenSulfide),
            Steam.stack(OUTLET_KELVIN, FluidState.ATMOSPHERIC_PA, steamCarryover - shifted)))
            if (!part.isEmpty()) product = MixtureHelper.merge(product, part, true);
        return product;
    }

    private static FluidStack gas(Fluid fluid, int amount) { return FluidState.with(new FluidStack(fluid, amount), OUTLET_KELVIN, FluidState.ATMOSPHERIC_PA); }

    /** What a sulfur-free batch gives at the lowest temperature the furnace reacts at, for displays. */
    public FluidStack hotGasResult() { return product(ItemStack.EMPTY, REACTION_KELVIN); }
    @Override public NonNullList<Ingredient> getIngredients() { return NonNullList.of(Ingredient.EMPTY, ingredient); }
    @Override public boolean matches(RecipeInput input, Level level) { return false; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider lookup) { return ItemStack.EMPTY; }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public ItemStack getResultItem(HolderLookup.Provider lookup) { return ItemStack.EMPTY; }
    @Override public boolean isSpecial() { return true; }
    @Override public RecipeSerializer<?> getSerializer() { return CERecipeTypes.ENTRAINED_GASIFICATION.getSerializer(); }
    @Override public RecipeType<?> getType() { return CERecipeTypes.ENTRAINED_GASIFICATION.getType(); }

    public static final class Serializer implements RecipeSerializer<EntrainedGasificationRecipe> {
        @Override public MapCodec<EntrainedGasificationRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, EntrainedGasificationRecipe> streamCodec() { return STREAM; }
    }
}
