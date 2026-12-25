package net.createkombinat.gametest;

import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.thermal.FluidForm;
import java.util.*;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.ProcessModule;
import net.createkombinat.chemistry.ProcessRecipe;
import net.createkombinat.recipe.PressureReactionRecipe;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.ThermalStreams;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.gametest.*;

/** Proves the survival bootstrap, including chemical products. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class SurvivalReachabilityGameTests {
    /** The overhaul specification requires these systems to be audited but not changed or made part of this gate. */
    private static final Set<String> REPORT_ONLY_ITEMS = Set.of(
        "serpentinite", "crane_drive", "quarry_drive");
    /** Recipe-internal stock and wood created directly in the world are not inventory goals. */
    private static final Set<String> NON_GOALS = Set.of("charred_wood");
    // Keep items recovered from old machines out of the new-world production audit.
    private static final Set<String> LEGACY_ONLY = Set.of("superheated_steam_bucket");


    private SurvivalReachabilityGameTests() { }

    /** What an installed addon adds to the audit: its recipe types, equipment and fixed processes. Registered by the addon's own extension class. */
    public interface Extension {
        default Boolean equipment(Recipe<?> recipe, Set<Item> reached) { return null; }
        default boolean blocked(Recipe<?> recipe, Set<Item> items, Set<Object> fluids) { return false; }
        default boolean produces(Recipe<?> recipe, Set<Item> items, Set<Object> fluids) { return false; }
        default boolean fixed(Set<Item> items, Set<Object> fluids) { return false; }
        default void roots(Set<Item> items) { }
        default void audit(GameTestHelper helper, Set<Item> items, Set<Object> fluids) { }
    }
    public static final List<Extension> EXTENSIONS = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Loads each addon's extension class by name, so the audit runs with whichever addons are installed. */
    private static void loadExtensions() {
        for (String addon : List.of("Logistics"))
            try { Class.forName("net.createkombinat." + addon.toLowerCase() + ".gametest." + addon + "SurvivalExtension"); } catch (ClassNotFoundException absent) { }
    }

    private static boolean ours(ResourceLocation id) { return id.getNamespace().equals(CreateKombinat.MOD_ID); }
    static Item item(String id) { return BuiltInRegistries.ITEM.get(CreateKombinat.location(id)); }
    public static boolean has(Set<Item> items, String... ids) {
        for (String id : ids) if (!BuiltInRegistries.ITEM.containsKey(CreateKombinat.location(id)) || !items.contains(item(id))) return false;
        return true;
    }
    private static boolean itemInputs(Recipe<?> recipe, Set<Item> reached) {
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) continue;
            boolean found = false;
            for (ItemStack choice : ingredient.getItems()) if (reached.contains(choice.getItem())) { found = true;break; }
            if (!found) return false;
        }
        return true;
    }
    private static boolean fluidInputs(ProcessingRecipe<?, ?> recipe, Set<Object> reached) {
        for (var ingredient : recipe.getFluidIngredients()) {
            boolean found = false;
            for (FluidStack choice : ingredient.getFluids()) if (has(reached, choice)) { found = true;break; }
            if (!found) return false;
        }
        return true;
    }
    public static boolean has(Set<Object> reached, FluidStack choice) {
        return reached.contains(choice.getFluid()) || FluidForm.of(choice.getFluid()).stream().anyMatch(form -> reached.contains(form) && form.matches(choice));
    }
    private static boolean equipmentFor(Recipe<?> recipe, Set<Item> reached) {
        for (var extension : EXTENSIONS) { var handled = extension.equipment(recipe, reached); if (handled != null) return handled; }
        if (recipe instanceof PressureReactionRecipe reaction)
            return has(reached, "stirred_tank");
        if (recipe instanceof net.createkombinat.recipe.ClarifyingRecipe) return has(reached, "clarifier_center_drive", "tank_casing");
        if (recipe instanceof net.createkombinat.recipe.EntrainedGasificationRecipe)
            return reached.contains(com.simibubi.create.AllBlocks.BLAZE_BURNER.asItem())
                && has(reached, "steam_gasifier");
        return true;
    }
    private static boolean addRecipe(RecipeHolder<?> holder, Set<Item> items, Set<Object> fluids,
        net.minecraft.core.HolderLookup.Provider registries) {
        Recipe<?> recipe = holder.value();
        if (!equipmentFor(recipe, items) || !itemInputs(recipe, items)) return false;
        for (var extension : EXTENSIONS) if (extension.blocked(recipe, items, fluids)) return false;
        if (recipe instanceof net.createkombinat.recipe.EntrainedGasificationRecipe gasifier
            && Arrays.stream(gasifier.steam().getFluids()).noneMatch(stack -> fluids.contains(stack.getFluid()))) return false;
        if (recipe instanceof ProcessingRecipe<?, ?> processing && !fluidInputs(processing, fluids)) return false;
        if (recipe instanceof com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe assembly) {
            if (Arrays.stream(assembly.getIngredient().getItems()).noneMatch(stack -> items.contains(stack.getItem()))) return false;
            for (var step : assembly.getSequence()) {
                var needed = new ArrayList<Ingredient>();
                step.getAsAssemblyRecipe().addAssemblyIngredients(needed);
                if (needed.stream().anyMatch(ingredient -> Arrays.stream(ingredient.getItems()).noneMatch(stack -> items.contains(stack.getItem())))
                    || !fluidInputs(step.getRecipe(), fluids)) return false;
            }
        }
        boolean changed = false;
        ItemStack result = recipe.getResultItem(registries);
        if (!result.isEmpty()) changed |= items.add(result.getItem());
        if (recipe instanceof com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe assembly) {
            changed |= items.add(assembly.getTransitionalItem().getItem());
            for (var step : assembly.getSequence()) for (var output : step.getRecipe().getRollableResults())
                if (!output.getStack().isEmpty() && output.getChance() > 0) changed |= items.add(output.getStack().getItem());
        }
        if (recipe instanceof ProcessingRecipe<?, ?> processing) {
            for (var output : processing.getRollableResults()) if (!output.getStack().isEmpty()) changed |= items.add(output.getStack().getItem());
            for (FluidStack output : processing.getFluidResults()) if (!output.isEmpty()) changed |= fluids.addAll(stateEntries(output));
        }
        if (recipe instanceof net.createkombinat.recipe.EntrainedGasificationRecipe gasifier) for (var part : net.createkombinat.mixture.MixtureHelper.components(gasifier.product(new ItemStack(net.minecraft.world.item.Items.COAL), 1073.15))) changed |= fluids.add(part.getFluid());
        for (var extension : EXTENSIONS) changed |= extension.produces(recipe, items, fluids);
        return changed;
    }
    private static boolean processEquipment(ProcessModule module, Set<Item> reached) {
        if (module == ProcessModule.GAS_LIQUID_SEPARATOR) return has(reached, "gas_liquid_separator");
        if (module == ProcessModule.FRACTION_SEPARATOR) return has(reached, "fractionating_column");
        if (module == ProcessModule.ABSORPTION_TRAYS) return has(reached, "large_absorption_tower");
        if (module == ProcessModule.REACTION_VESSEL || module == ProcessModule.CATALYST_UNIT) return has(reached, "reaction_tower");
        return module == ProcessModule.STIRRED_REACTOR && has(reached, "stirred_tank");
    }
    private static boolean addFixedProcesses(Set<Item> items, Set<Object> fluids) {
        boolean changed = false;
        if (has(items, "reduction_furnace") && items.contains(com.simibubi.create.AllBlocks.BLAZE_BURNER.asItem())
            && fluids.contains(CEProcessFluids.TITANIUM_TETRACHLORIDE.get()) && fluids.contains(CEProcessFluids.MOLTEN_SODIUM.get())) {
            changed |= items.add(CEMetals.SPONGE_TITANIUM.get());
            changed |= items.add(CEChlorAlkali.SALT.get());
        }
        for (ProcessRecipe process : ProcessRecipe.all()) {
            if (!processEquipment(process.module(), items) || process.catalyst() != Items.AIR && !items.contains(process.catalyst())
                || process.solids().stream().anyMatch(stack -> !items.contains(stack.getItem()))
                || process.id().equals("separate_titanium_chloride") && !has(items, "fluid_heat_exchanger") && !has(items, "closed_cooling_tower_layer", "cooling_fan")
                || process.inputs().stream().anyMatch(stack -> !fluids.contains(stack.getFluid()))) continue;
            for (FluidStack output : process.outputs()) changed |= fluids.addAll(stateEntries(output));
        }
        if (has(items, "stainless_steel_basin", "electrolysis_electrode_head", "asbestos_wrapped_electrode")) {
            for (var recipe : net.createkombinat.chemistry.ElectrolysisProcess.all()) if (fluids.contains(recipe.feed())) {
                if (recipe.moltenSalt() && !has(items, "stainless_electrode_plate")) continue;
                if (recipe.electrowinning()) { changed |= items.add(recipe.metal());changed |= fluids.add(recipe.recovered());continue; }
                changed |= fluids.add(recipe.cathode());
                if (recipe.anodeGas()) changed |= fluids.add(recipe.anode());
                if (recipe.soda() > 0) changed |= fluids.add(CEChlorAlkali.SALINE_SODA.get());
            }
        }
        if (has(items, "stainless_steel_pipe") && items.contains(com.simibubi.create.AllBlocks.NOZZLE.asItem())
            && items.contains(com.simibubi.create.AllBlocks.MECHANICAL_PUMP.asItem())) changed |= fluids.add(CEFluids.AIR_GAS.get());
        if (has(items, "fractionating_column") && fluids.contains(FluidForm.COMPRESSED_AIR)) {
            changed |= fluids.add(FluidForm.LIQUID_OXYGEN);
            changed |= fluids.add(CEFluids.ARGON_GAS.get());
            changed |= fluids.add(CEFluids.NITROGEN_GAS.get());
        }
        if (has(items, "closed_cooling_tower_layer", "cooling_fan")) for (var stream : ThermalStreams.cooledStreams().entrySet())
            if (fluids.contains(stream.getKey())) changed |= fluids.add(stream.getValue());
        if(has(items,"centrifugal_compressor"))for(var fluid:new ArrayList<>(fluids)){
            if(fluid instanceof Fluid substance)changed|=fluids.addAll(stateEntries(net.createkombinat.thermal.Compression.convert(new FluidStack(substance,1),true)));
            else if(fluid instanceof FluidForm form)changed|=fluids.addAll(stateEntries(net.createkombinat.thermal.Compression.convert(form.stack(1),true)));
        }
        if(has(items,"stainless_boiler") && fluids.contains(Fluids.WATER))changed|=fluids.add(FluidForm.HIGH_PRESSURE_STEAM);
        for (var extension : EXTENSIONS) changed |= extension.fixed(items, fluids);
        // Create boilers and the thermal plant can change physical phase without changing the chemical feedstock.
        if (fluids.contains(Fluids.WATER)) changed |= fluids.add(FluidForm.STEAM);
        if (has(items, "closed_cooling_tower_layer", "cooling_fan") && fluids.contains(CEFluids.AMMONIA_GAS.get()))
            changed |= fluids.add(FluidForm.LIQUID_AMMONIA);
        if (has(items, "pressure_reducing_valve", "centrifugal_compressor")
            && fluids.contains(FluidForm.LIQUID_OXYGEN)) {
            for (Object entry : new ArrayList<>(fluids)) {
                if (!(entry instanceof Fluid vapour)) continue;
                var pair = net.createkombinat.thermal.PhaseChange.ofVapour(new FluidStack(vapour, 1));
                if (pair != null) changed |= fluids.add(pair.liquid());
            }
        }
        if (has(items, "stirred_tank") && items.contains(com.simibubi.create.AllBlocks.BLAZE_BURNER.asItem())
            && fluids.contains(Fluids.WATER) && fluids.contains(CESharedChemicals.SULFURIC_ACID.get()))
            changed |= fluids.add(CEProcessFluids.WASTEWATER.get());
        return changed;
    }
    /** The registered entries that name a stack's state, such as compressed air for air at a raised pressure, so this audit can follow them by id. */
    private static List<Object> stateEntries(FluidStack stack) {
        var entries = new ArrayList<Object>(List.of(stack.getFluid()));
        for (var form : FluidForm.of(stack.getFluid()))
            if (form.matches(stack)) entries.add(form);
        return entries;
    }
    private static boolean addFilledBuckets(Set<Item> items, Set<Object> fluids) {
        boolean changed = false;
        if (items.contains(Items.GLASS_BOTTLE)
            && fluids.stream().anyMatch(fluid -> fluid instanceof net.minecraft.world.level.material.Fluid f
                && BuiltInRegistries.FLUID.getKey(f).getNamespace().equals("create_kombinat"))) {
            changed |= items.add(net.createkombinat.registry.CEFluidBottles.FLUID_BOTTLE.get());
            changed |= items.add(net.createkombinat.registry.CEFluidBottles.SPLASH_FLUID_BOTTLE.get());
        }
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof BucketItem) || items.contains(item)) continue;
            if (item instanceof net.createkombinat.item.ProcessBucketItem bucket && bucket.requiresStainless()
                && !items.contains(CEWorldFluids.STAINLESS_BUCKET.get())) continue;
            var contained = FluidUtil.getFluidContained(new ItemStack(item));
            if (contained.isPresent() && fluids.contains(contained.orElseThrow().getFluid())) changed |= items.add(item);
        }
        return changed;
    }

    @GameTest(template = "test_empty")
    public static void everyOrdinaryMachineAndMaterialHasASurvivalRoute(GameTestHelper helper) {
        helper.assertTrue(!BuiltInRegistries.FLUID.containsKey(CreateKombinat.location("liquid_air"))
                && !BuiltInRegistries.ITEM.containsKey(CreateKombinat.location("liquid_air_bucket")),
            "Liquid air, which no survival process made, is no longer registered");
        loadExtensions();
        Set<Item> items = new HashSet<>();
        Set<Object> fluids = new HashSet<>();
        for (Item item : BuiltInRegistries.ITEM) if (!ours(BuiltInRegistries.ITEM.getKey(item))) items.add(item);
        for (Fluid fluid : BuiltInRegistries.FLUID) if (!ours(BuiltInRegistries.FLUID.getKey(fluid))) fluids.add(fluid);
        items.remove(Items.DIAMOND);
        // The ore blocks themselves are survival roots because Silk Touch is an ordinary external resource.
        for (var ore : CEMetals.ORES.values()) {
            items.add(ore.get());
            var state = ore.get().getBlock().defaultBlockState();
            for (var drop : net.minecraft.world.level.block.Block.getDrops(state, helper.getLevel(),
                    helper.absolutePos(net.minecraft.core.BlockPos.ZERO), null, null, Items.IRON_PICKAXE.getDefaultInstance()))
                items.add(drop.getItem());
        }
        items.add(CEChlorAlkali.HALITE_ORE.get());
        items.add(CEChlorAlkali.DEEPSLATE_HALITE_ORE.get());
        for (var extension : EXTENSIONS) extension.roots(items);

        var manager = helper.getLevel().getRecipeManager();
        var registries = helper.getLevel().registryAccess();
        boolean changed;
        do {
            changed = false;
            for (RecipeHolder<?> holder : manager.getRecipes()) changed |= addRecipe(holder, items, fluids, registries);
            changed |= addFixedProcesses(items, fluids);
            changed |= addFilledBuckets(items, fluids);
        } while (changed);

        for (var extension : EXTENSIONS) extension.audit(helper, items, fluids);
        helper.assertTrue(fluids.contains(CEProcessFluids.CARBON_MONOXIDE.get()) && fluids.contains(net.createkombinat.registry.CEFluids.HYDROGEN_GAS.get()),
            "Carbon powder, steam and an external burner make the carbon monoxide and hydrogen of syngas reachable");
        List<String> missing = BuiltInRegistries.ITEM.stream()
            .filter(item -> ours(BuiltInRegistries.ITEM.getKey(item)))
            .map(BuiltInRegistries.ITEM::getKey)
            .filter(id -> !REPORT_ONLY_ITEMS.contains(id.getPath()) && !NON_GOALS.contains(id.getPath())
                && !LEGACY_ONLY.contains(id.getPath()))
            .filter(id -> !items.contains(BuiltInRegistries.ITEM.get(id)))
            .map(ResourceLocation::toString).sorted().toList();
        var upstream = REPORT_ONLY_ITEMS.stream().filter(id -> !items.contains(item(id))).sorted().toList();
        try { java.nio.file.Files.writeString(java.nio.file.Path.of("survival-production-audit.json"), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(java.util.Map.of("ordinary", missing, "upstream", upstream, "legacyOnly", LEGACY_ONLY))); } catch (java.io.IOException error) { throw new RuntimeException(error); }
        helper.assertTrue(missing.isEmpty(), "Survival-unreachable ordinary items: " + missing + "; unavailable upstream prerequisites: " + upstream);
        helper.succeed();
    }
}
