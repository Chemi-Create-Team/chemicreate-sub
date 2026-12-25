package net.createkombinat.compat.jei;

import net.createkombinat.transport.TransportConfig;
import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.thermal.FluidForm;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.ElectrolysisProcess;
import net.createkombinat.block.entity.TankCasingBlockEntity;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.chemistry.ProcessModule;
import net.createkombinat.chemistry.ProcessRecipe;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.recipe.PressureReactionRecipe;
import net.createkombinat.recipe.SprayingRecipe;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Every conversion the plant's machines make has a category here; Create's own recipe types stay in Create's categories. */
@JeiPlugin
public class CreateKombinatJeiPlugin implements IModPlugin {
    private final SynthesisRecipeLinks synthesisLinks = new SynthesisRecipeLinks();
    /** A category, the Ponder storyboard that shows its machine, and the blocks that make the machine. */
    public record Kind(RecipeType<PlantProcess> type, String storyboard, ItemLike icon, ItemLike... catalysts) {
        public Kind(String id, String storyboard, ItemLike icon, ItemLike... catalysts) { this(RecipeType.create(CreateKombinat.MOD_ID, id, PlantProcess.class), storyboard, icon, catalysts); }
    }
    private static List<Kind> kinds;

    private static List<Kind> kinds() {
        if (kinds == null) kinds = List.of(
            new Kind("stirred_reactor", "plant/reactor_plant_stirred", CETransport.STIRRED_TANK.get(), CETransport.COVERED_STIRRED_TANK.get(), AllBlocks.BLAZE_BURNER.get()),
            new Kind("reaction_vessel", "plant/reaction_tower", CETransport.REACTION_TOWER.get(), CETransport.REACTION_TOWER.get()),
            new Kind("fractionating_column", "plant/fractionating_column", CEDistillation.COLUMN.get(), CEDistillation.COLUMN.get()),
            new Kind("cell_electrolysis", "plant/electrolysis_cell", CEElectrolysis.CELL.get(), CEElectrolysis.ELECTRODE_PLATE.get(), CEElectrolysis.HEAD.get()),
            new Kind("reduction_furnace", "plant/reduction_furnace", CEReduction.FURNACE.get(), CEReduction.FURNACE.get()),
            new Kind("solar_salt", "plant/open_tank", CEBlocks.TANK_CASING.get(), CEBlocks.TANK_CASING.get()),
            new Kind("steam_generation", "plant/horizontal_tank", CETransport.STAINLESS_BOILER.get(), CETransport.STAINLESS_BOILER.get(), AllBlocks.FLUID_TANK.get(), AllBlocks.BLAZE_BURNER.get()),
            new Kind("gas_compression", "chemistry/centrifugal_compressor", CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get(), CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get(), net.createkombinat.registry.CEReciprocating.COMPRESSOR.get()),
            new Kind("gas_expansion", "chemistry/centrifugal_expansion", CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get(), CEProcessBlocks.CENTRIFUGAL_COMPRESSOR.get()),
            new Kind("haber_bosch", "plant/reaction_tower", CETransport.REACTION_TOWER.get(), CETransport.REACTION_TOWER.get(), CEItems.IRON_CATALYST.get()),
            new Kind("absorption_tower", "plant/large_absorption_tower", CEReactor.LARGE_ABSORPTION_TOWER.get(), CEReactor.LARGE_ABSORPTION_TOWER.get()),
            new Kind("entrained_gasification", "plant/entrained_gasifier", CEGasifier.GASIFIER.get(), CEGasifier.GASIFIER.get(), AllBlocks.BLAZE_BURNER.get()),
            new Kind("spraying", "plant/agricultural_sprayer_gantry", CEAgriculture.SPRAYER.get(), CEAgriculture.SPRAYER.get()),
            new Kind("fertilizer_filling", "plant/liquid_fertilizer", AllBlocks.SPOUT.get(), AllBlocks.SPOUT.get()),
            new Kind("clarifying", "plant/wet_processing", CEWetProcessing.CLARIFIER.get(), CEWetProcessing.CLARIFIER.get()),
            new Kind("ammonia_separator", "chemistry/ammonia_separator", CETransport.AMMONIA_SEPARATOR.get(), CETransport.AMMONIA_SEPARATOR.get(), CETransport.REACTION_TOWER.get()),
            new Kind("process_heating", "plant/ore_recovery", AllBlocks.BLAZE_BURNER.get(), CETransport.STIRRED_TANK.get(), AllBlocks.BASIN.get(), AllBlocks.BLAZE_BURNER.get()),
            new Kind("heat_exchange", "plant/fluid_heat_exchanger", CEHeating.FLUID_EXCHANGER.get(), CEHeating.FLUID_EXCHANGER.get()),
            new Kind("process_cooling", "plant/module_cooling", CEProcessBlocks.COOLER_RADIATOR.get(), CEProcessBlocks.COOLER_RADIATOR.get(), CEProcessBlocks.OPEN_COOLING_RADIATOR.get(), CEProcessBlocks.COOLING_FAN.get()));
        return kinds;
    }

    public static RecipeType<PlantProcess> type(String id) {
        return RecipeType.create(CreateKombinat.MOD_ID, id, PlantProcess.class);
    }

    public static Component note(String key, Object... args) { return Component.translatable("jei." + CreateKombinat.MOD_ID + ".note." + key, args); }
    public static FluidStack f(Fluid fluid, int amount) { return new FluidStack(fluid, amount); }
    private static FluidStack f(FluidForm form, int amount) { return form.stack(amount); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) { addCategories(registration, kinds()); }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) { addCatalysts(registration, kinds()); }

    /** Addon plugins register their own categories the same way. */
    public static void addCategories(IRecipeCategoryRegistration registration, List<Kind> kinds) {
        for (Kind kind : kinds) registration.addRecipeCategories(new PlantProcessCategory(kind.type(), kind.icon(), kind.storyboard(), registration.getJeiHelpers().getGuiHelper()));
    }

    public static void addCatalysts(IRecipeCatalystRegistration registration, List<Kind> kinds) {
        for (Kind kind : kinds) registration.addRecipeCatalysts(kind.type(), kind.catalysts());
    }

    /** Each fluid in a bottle is its own entry. */
    @Override public void registerItemSubtypes(ISubtypeRegistration registration) {
        var byFluid = new ISubtypeInterpreter<ItemStack>() {
            @Override public Object getSubtypeData(ItemStack stack, UidContext context) { return stack.get(CEFluidBottles.CONTENTS.get()); }
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                var contents = stack.get(CEFluidBottles.CONTENTS.get());
                return contents == null ? "" : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(contents.getFluid()).toString();
            }
        };
        registration.registerSubtypeInterpreter(CEFluidBottles.FLUID_BOTTLE.get(), byFluid);
        registration.registerSubtypeInterpreter(CEFluidBottles.SPLASH_FLUID_BOTTLE.get(), byFluid);
    }

    @Override public void registerAdvanced(IAdvancedRegistration registration) {
        registration.addRecipeManagerPlugin(synthesisLinks);
    }

    public static ItemStack stack(String name) { return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(CreateKombinat.location(name)).getDefaultInstance(); }
    public static PlantProcess service(String input, String output, String key) { return new PlantProcess(List.of(List.of(stack(input))), List.of(), List.of(), List.of(stack(output)), List.of(), note(key)); }
    private static void registerFluidBottleBrewing(IRecipeRegistration registration, net.minecraft.world.item.alchemy.PotionBrewing brewing) {
        var recipes = new ArrayList<IJeiBrewingRecipe>();
        var gunpowder = new ItemStack(Items.GUNPOWDER);
        var factory = registration.getVanillaRecipeFactory();
        // JEI cannot enumerate the custom IBrewingRecipe registered by CEFluidBottles.
        CEFluidBottles.display((stack, visibility) -> {
            if (!stack.is(CEFluidBottles.FLUID_BOTTLE.get()) || !brewing.hasMix(stack, gunpowder)) return;
            var output = brewing.mix(gunpowder, stack);
            if (!output.is(CEFluidBottles.SPLASH_FLUID_BOTTLE.get())) return;
            var fluid = stack.get(CEFluidBottles.CONTENTS.get());
            if (fluid == null || fluid.isEmpty()) return;
            var id = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getFluid());
            recipes.add(factory.createBrewingRecipe(List.of(gunpowder), stack, output,
                CreateKombinat.location("brewing/splash_fluid_bottle/" + id.getNamespace() + "/" + id.getPath())));
        });
        registration.addRecipes(RecipeTypes.BREWING, recipes);
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        var world = Minecraft.getInstance().level;
        if (world != null) registerFluidBottleBrewing(registration, world.potionBrewing());
        if (world != null) registration.addRecipes(type("spraying"), SprayingRecipe.available(world).stream().flatMap(holder -> {
            var recipe = holder.value();
            var fluids = Arrays.asList(recipe.liquid().getFluids());
            if (fluids.isEmpty()) return java.util.stream.Stream.empty();
            return java.util.stream.Stream.of(PlantProcess.fluids(List.of(fluids.getFirst()), List.of(),
                recipe.effect().description(recipe.liquid().amount())).withFluidOptions(List.of(fluids)));
        }).toList());
        if (Minecraft.getInstance().level != null) registration.addRecipes(type("entrained_gasification"), Minecraft.getInstance().level.getRecipeManager()
            .getAllRecipesFor(CERecipeTypes.ENTRAINED_GASIFICATION.<net.minecraft.world.item.crafting.RecipeInput, net.createkombinat.recipe.EntrainedGasificationRecipe>getType())
            .stream().flatMap(holder -> {
                var recipe = holder.value();
                var steam = Arrays.asList(recipe.steam().getFluids());
                if (steam.isEmpty()) return java.util.stream.Stream.empty();
                return java.util.stream.Stream.of(new PlantProcess(List.of(Arrays.asList(recipe.ingredient().getItems())),
                    List.of(steam.getFirst()), List.of(), List.of(), List.of(recipe.hotGasResult()),
                    note("entrained_gasification", recipe.duration())).withFluidOptions(List.of(steam)));
            }).toList());
        registration.addRecipes(type("clarifying"), ordinaryRoutesFirst(wetReactions(CERecipeTypes.CLARIFYING)));
        if (Minecraft.getInstance().level != null) {
            registration.addRecipes(type("cell_electrolysis"), ElectrolysisProcess.all().stream().filter(ElectrolysisProcess::electrowinning).map(recipe -> new PlantProcess(List.of(), List.of(f(recipe.feed(), recipe.input())), List.of(), List.of(new ItemStack(recipe.metal(), recipe.metalAmount())), List.of(f(recipe.recovered(), recipe.recoveredAmount())), note(recipe.metalAmount() == 4 ? "electrowinning_sx" : "electrowinning", Math.round(recipe.cycleWork() / 1000)))).toList());
        }
        registration.addRecipes(type("stirred_reactor"), reactions());
        var sprayerItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(CreateKombinat.location("chemical_sprayer"));
        if (sprayerItem.isPresent()) {
            var sprayer = sprayerItem.get().getDefaultInstance();
            var filled = sprayer.copy();
            var fertilizer = f(CEProcessFluids.LIQUID_FERTILIZER.get(), 1000);
            new net.createkombinat.item.PortableToolFluidHandler(filled).fill(fertilizer,
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            registration.addRecipes(type("fertilizer_filling"), List.of(new PlantProcess(
                List.of(List.of(sprayer)), List.of(fertilizer), List.of(), List.of(filled), List.of(), note("fertilizer_filling"))));
        }
        for (var module : List.of(ProcessModule.REACTION_VESSEL, ProcessModule.FRACTION_SEPARATOR, ProcessModule.ABSORPTION_TRAYS)) {
            List<PlantProcess> list = new ArrayList<>();
            for (ProcessRecipe recipe : ProcessRecipe.all()) if (recipe.module() == module) {
                boolean fractionation=module==ProcessModule.FRACTION_SEPARATOR;
                var inputs=recipe.inputs();
                Component conditions = fractionation ? note("fractionation",recipe.ticks(),DistillationProfile.requiredHeight(recipe.id()))
                    : module == ProcessModule.ABSORPTION_TRAYS ? note("absorption_tower", recipe.ticks()) : note("reactor", recipe.ticks());
                if(recipe.requiredHeat()!=com.simibubi.create.content.processing.recipe.HeatCondition.NONE) conditions=conditions.copy().append(" · ").append(Component.translatable("create."+recipe.requiredHeat().getTranslationKey()));
                if(inputs.stream().anyMatch(input->PlantProcess.acceptedFluids(input).size()>1))conditions=note("cooled_feed").copy().append(" ").append(conditions);
                var solids = recipe.solids().stream().map(List::of).toList();
                var entry = new PlantProcess(solids, inputs, recipe.catalyst() == Items.AIR ? List.of() : List.of(new ItemStack(recipe.catalyst())),
                    List.of(), fractionation ? DistillationProfile.fraction(recipe.id()).outputs() : recipe.outputs(), conditions)
                    .withFluidOptions(inputs.stream().map(PlantProcess::acceptedFluids).toList());
                int levels = fractionation ? DistillationProfile.requiredHeight(recipe.id()) : module == ProcessModule.ABSORPTION_TRAYS
                    ? ReactorModule.TOWER.minSections : net.createkombinat.block.entity.ReactionTowerBlockEntity.MIN_LAYERS;
                entry = entry.withConditions(recipe.ticks(), recipe.requiredHeat(), levels);
                list.add(entry);
            }
            if (module == ProcessModule.FRACTION_SEPARATOR) for (var fraction : DistillationProfile.registered())
                list.add(new PlantProcess(List.of(), List.of(fraction.input()), List.of(), List.of(), DistillationProfile.fraction(fraction.id()).outputs(), note("fractionation", fraction.ticks())));
            registration.addRecipes(type(module == ProcessModule.REACTION_VESSEL ? "reaction_vessel" : module == ProcessModule.FRACTION_SEPARATOR ? "fractionating_column" : "absorption_tower"), ordinaryRoutesFirst(list));
        }
        int ticks = 100;long energy = Math.round(ticks * ElectrolysisProcess.JOULES_PER_PLATE / 1000);
        int diaphragmTicks = 5000;long diaphragmEnergy = Math.round(diaphragmTicks * ElectrolysisProcess.JOULES_PER_PLATE / 1000);
        registration.addRecipes(type("cell_electrolysis"), List.of(
            new PlantProcess(List.of(), List.of(f(CEProcessFluids.MOLTEN_SALT.get(), 2 * ticks)),
                List.of(CEElectrolysis.STAINLESS_ELECTRODE_PLATE.toStack()), List.of(),
                List.of(f(CEProcessFluids.MOLTEN_SODIUM.get(), ticks), f(CEChlorAlkali.CHLORINE.get(), ticks)),
                note("electrolysis_molten_salt", ticks, Math.round(ticks * ElectrolysisProcess.STAINLESS_JOULES_PER_PLATE / 1000))),
            PlantProcess.fluids(List.of(f(Fluids.WATER, ElectrolysisProcess.WATER_PER_PLATE * ticks)), List.of(f(CEFluids.HYDROGEN_GAS.get(), 2 * ticks), f(CEFluids.OXYGEN_GAS.get(), ticks)), note("electrolysis", ticks, energy)),
            PlantProcess.fluids(List.of(f(CEChlorAlkali.BRINE.get(), ElectrolysisProcess.BRINE_PER_PLATE * ticks)), List.of(f(CEFluids.HYDROGEN_GAS.get(), ticks), f(CEChlorAlkali.CHLORINE.get(), ticks),
                f(CEChlorAlkali.SALINE_SODA.get(), ElectrolysisProcess.SODA_PER_PLATE * ticks)), note("electrolysis_brine", ticks, energy)),
            new PlantProcess(List.of(List.of(CEItems.ASBESTOS.toStack())), List.of(f(CEChlorAlkali.BRINE.get(), ElectrolysisProcess.BRINE_PER_PLATE * diaphragmTicks)), List.of(), List.of(),
                List.of(f(CEFluids.HYDROGEN_GAS.get(), diaphragmTicks), f(CEChlorAlkali.CHLORINE.get(), diaphragmTicks),
                    f(CEChlorAlkali.SALINE_SODA.get(), ElectrolysisProcess.SODA_PER_PLATE * diaphragmTicks * 5 / 4)), note("electrolysis_brine_diaphragm", diaphragmTicks, diaphragmEnergy)),
            PlantProcess.fluids(List.of(f(CESharedChemicals.SULFUROUS_ACID.get(), ElectrolysisProcess.SULFUROUS_PER_PLATE * ticks)), List.of(f(CEFluids.HYDROGEN_GAS.get(), ticks), f(CESharedChemicals.SULFURIC_ACID.get(), ticks)),
                note("electrolysis_sulfurous", ticks, Math.round(ticks * ElectrolysisProcess.SULFUROUS_JOULES_PER_PLATE / 1000)))));
        registration.addRecipes(type("reduction_furnace"), List.of(new PlantProcess(List.of(),
            List.of(f(CEProcessFluids.TITANIUM_TETRACHLORIDE.get(), 250), f(CEProcessFluids.MOLTEN_SODIUM.get(), 500)),
            List.of(), List.of(CEMetals.SPONGE_TITANIUM.toStack(), net.createkombinat.block.entity.ReductionFurnaceBlockEntity.recoveredSalt()),
            List.of(), note("reduction_furnace")).withConditions(net.createkombinat.block.entity.ReductionFurnaceBlockEntity.DURATION,
                com.simibubi.create.content.processing.recipe.HeatCondition.HEATED, 1)));
        registration.addRecipes(type("solar_salt"), List.of(new PlantProcess(List.of(), List.of(f(Fluids.WATER, TankCasingBlockEntity.WATER_PER_SALT)), List.of(),
            List.of(new ItemStack(CEChlorAlkali.SALT.get())), List.of(), note("solar_salt", TankCasingBlockEntity.EVAPORATION_PER_CELL))));
        registration.addRecipes(type("gas_compression"), net.createkombinat.thermal.Compression.steps().stream().map(step -> {
            boolean air = step.low().is(CEFluids.AIR_GAS.get());
            int amount = air ? 1600 : 1000;
            int speed = net.createkombinat.block.entity.CentrifugalTurbomachineBlockEntity.MIN_RPM;
            return PlantProcess.fluids(List.of(step.low().copyWithAmount(amount)), List.of(step.high().copyWithAmount(amount)),
                air ? note("air_compression", speed, amount, (int)Math.round(amount / net.createkombinat.thermal.ThermalFluidTank.gasPerVolume(20e5, net.createkombinat.thermal.FluidState.AMBIENT_K)))
                    : note("compression", speed));
        }).toList());
        registration.addRecipes(type("gas_expansion"), net.createkombinat.thermal.Compression.steps().stream().map(step ->
            PlantProcess.fluids(List.of(step.high().copyWithAmount(1000)), List.of(step.low().copyWithAmount(1000)),
                note("expansion", net.createkombinat.block.entity.CentrifugalTurbomachineBlockEntity.MIN_RPM))).toList());
        registration.addRecipes(type("haber_bosch"), PlantProcess.ammoniaSynthesis());
        var ordinarySteam = net.createkombinat.thermal.Steam.stack(373.15,net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA,net.createkombinat.thermal.Steam.mb(1000));
        var highPressureSteam = net.createkombinat.thermal.Steam.stack(548.7,60e5,net.createkombinat.thermal.Steam.mb(1000));
        var water = List.of(f(Fluids.WATER,1000));
        var burner = AllBlocks.BLAZE_BURNER.asStack();
        var generation = List.of(
            new PlantProcess(List.of(), water, List.of(AllBlocks.FLUID_TANK.asStack(), burner), List.of(), List.of(ordinarySteam), note("steam_generation_ordinary")),
            new PlantProcess(List.of(), water, List.of(CETransport.STAINLESS_BOILER.toStack(), burner), List.of(), List.of(highPressureSteam), note("steam_generation_high_pressure")));
        registration.addRecipes(type("steam_generation"),generation);
        registration.addRecipes(type("ammonia_separator"),net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity.recipes().stream().map(recipe->PlantProcess.fluids(recipe.inputs(),recipe.outputs(),note("ammonia_separator"))).toList());
        // A hundred batches, so that the oxygen leaving as liquid shows in whole mB.
        int airBatches = 100, perLiquid = DistillationProfile.gasPerLiquid(DistillationProfile.OXYGEN);
        List<FluidStack> fractions = new ArrayList<>();
        for (int i = 0; i < DistillationProfile.PRODUCT.length; i++) {
            int slot = DistillationProfile.PRODUCT[i], amount = DistillationProfile.PRODUCT_AMOUNT[i] * airBatches;
            fractions.add(slot == DistillationProfile.OXYGEN ? f(DistillationProfile.liquid(slot), amount / perLiquid) : f(DistillationProfile.fluid(slot), amount));
        }
        var air=List.of(f(FluidForm.LIQUID_AIR,DistillationProfile.AIR_BATCH*airBatches/net.createkombinat.thermal.PhaseChange.ofLiquid(FluidForm.LIQUID_AIR.stack(1)).ratio()));
        registration.addRecipes(type("fractionating_column"),List.of(PlantProcess.fluids(air,fractions,note("air_separation",DistillationProfile.CYCLE_TICKS,perLiquid))));
        List<PlantProcess> heating=new ArrayList<>(), cooling=new ArrayList<>(), exchanges=new ArrayList<>();
        for(var fluid:List.of(Fluids.WATER,CEPetroFluids.CRUDE_OIL.get())) {
            var sample=f(fluid,1000);
            var transfer=net.createkombinat.thermal.PhaseChange.transfer(sample,FluidForm.WARM_WATER.kelvin(),FluidForm.WARM_WATER.pascal());
            int batches=transfer.batches(sample.getAmount());
            if(batches>0)heating.add(PlantProcess.fluids(List.of(sample.copyWithAmount(batches*transfer.consumed())),
                List.of(transfer.output(batches)),Component.translatable("fluid_state.create_kombinat.jei.heating")));
        }
        for(var hot:List.of(f(FluidForm.WARM_WATER,1000),f(FluidForm.STEAM,net.createkombinat.thermal.Steam.mb(1000)),
            f(FluidForm.HIGH_PRESSURE_STEAM,net.createkombinat.thermal.Steam.mb(1000)),f(FluidForm.HOT_NITRIC_OXIDE_MIXTURE,1000))) {
            double kelvin=net.createkombinat.thermal.FluidState.kelvin(hot), pascal=net.createkombinat.thermal.FluidState.pascal(hot);
            var pass=net.createkombinat.block.entity.RadiatorBlockEntity.cooling(hot,kelvin);
            var coolingStep=net.createkombinat.thermal.PhaseChange.transfer(hot,pass.kelvin(),pascal);
            int batches=coolingStep.batches(hot.getAmount());
            if(batches>0) {
                var charge=hot.copyWithAmount(batches*coolingStep.consumed());
                int makeup=(int)Math.ceil(pass.sprayWaterFor(charge.getAmount()));
                cooling.add(PlantProcess.fluids(makeup>0 ? List.of(charge,f(Fluids.WATER,makeup)) : List.of(charge),
                    List.of(coolingStep.output(batches)),Component.translatable(net.createkombinat.block.entity.RadiatorBlockEntity.wetFeed(hot)?"fluid_state.create_kombinat.jei.radiator":"fluid_state.create_kombinat.jei.forced_draft")));
            }
            for(boolean counterflow:List.of(false,true)) {
                var cold=net.createkombinat.thermal.FluidState.with(f(Fluids.WATER,1000),260.65,8e5);
                var exchange=net.createkombinat.thermal.ThermalEquipment.exchange(hot,kelvin,cold,260.65,counterflow);
                var a=net.createkombinat.thermal.PhaseChange.transfer(hot,exchange.first().kelvin(),pascal);
                var b=net.createkombinat.thermal.PhaseChange.transfer(cold,exchange.second().kelvin(),8e5);
                if(hot.getAmount()%a.consumed()!=0 || 1000%b.consumed()!=0)continue;
                exchanges.add(PlantProcess.fluids(List.of(hot,cold),List.of(a.output(a.batches(hot.getAmount())),b.output(b.batches(1000))),
                    Component.translatable("fluid_state.create_kombinat.jei.exchange")));
            }
        }
        registration.addRecipes(type("heat_exchange"),exchanges);
        registration.addRecipes(type("process_heating"), heating);
        registration.addRecipes(type("process_cooling"), cooling);
    }

    private static List<PlantProcess> reactions() {
        List<PlantProcess> list = new ArrayList<>();
        var level = Minecraft.getInstance().level;
        if (level == null) return list;
        for (RecipeHolder<PressureReactionRecipe> holder : level.getRecipeManager().getAllRecipesFor(CERecipeTypes.PRESSURE_REACTION.<net.minecraft.world.item.crafting.RecipeInput, PressureReactionRecipe>getType())) {
            var recipe = holder.value();
            boolean heatOnly = recipe.module() == ReactorModule.NONE;
            if (recipe.module() != ReactorModule.STIRRED && !heatOnly) continue;
            List<List<ItemStack>> items = recipe.getIngredients().stream().map(ingredient -> Arrays.asList(ingredient.getItems())).toList();
            List<FluidStack> fluids = recipe.getFluidIngredients().stream().map(ingredient -> ingredient.getFluids()[0]).toList();
            int ticks = recipe.getProcessingDuration() > 0 ? recipe.getProcessingDuration() : 100;
            Component conditions=note(heatOnly ? "heated_tank" : "stirred_reactor",ticks,Component.translatable("create."+recipe.getRequiredHeat().getTranslationKey()));
            if(recipe.reactionHeat()!=0)conditions=conditions.copy().append(" · ").append(Component.translatable("reaction_heat.create_kombinat."+(recipe.reactionHeat()>0 ? "exothermic" : "endothermic")));
            var products = recipe.getRollableResults().stream().map(ProcessingOutput::getStack).toList();
            var entry = new PlantProcess(items, fluids, List.of(), products, recipe.getFluidResults(), conditions)
                .withFluidOptions(recipe.getFluidIngredients().stream().map(ingredient->Arrays.asList(ingredient.getFluids())).toList());
            if (!heatOnly && items.size() + fluids.size() <= 6 && products.size() + recipe.getFluidResults().size() <= 6)
                entry = entry.withConditions(ticks, recipe.getRequiredHeat(), ReactorModule.STIRRED.minSections);
            list.add(heatOnly ? entry.withConditions(ticks, recipe.getRequiredHeat(), 0) : entry);
        }
        return ordinaryRoutesFirst(list);
    }

    public static List<PlantProcess> ordinaryRoutesFirst(List<PlantProcess> list) {
        return list.stream().sorted(java.util.Comparator.comparingInt(CreateKombinatJeiPlugin::routeCost)).toList();
    }

    public static int routeCost(PlantProcess recipe) {
        int cost = recipe.conditions() != null && recipe.conditions().minimumLevels() > 0 ? 2 : 0;
        for (var options : recipe.items()) cost += 1 + options.stream().mapToInt(CreateKombinatJeiPlugin::itemCost).min().orElse(4);
        for (var stack : recipe.kept()) cost += 1 + itemCost(stack);
        for (var options : recipe.fluidOptions()) cost += 1 + options.stream().mapToInt(CreateKombinatJeiPlugin::fluidCost).min().orElse(4);
        return cost + Math.max(0, recipe.results().size() + recipe.fluidResults().size() - 1);
    }

    private static int itemCost(ItemStack stack) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        String name = id.getPath();
        if (id.getNamespace().equals("minecraft") || name.startsWith("crushed_") || name.endsWith("_ore")
            || name.startsWith("raw_") || name.equals("sulfur") || name.equals("sulfur_dust") || name.equals("salt")) return 0;
        return name.contains("waste") || name.contains("spent") || name.contains("residue") ? 6 : 3;
    }

    private static int fluidCost(FluidStack stack) {
        String name = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(stack.getFluid()).getPath();
        return switch (name) {
            case "water", "air_gas", "crude_oil", "brine" -> 0;
            case "oxygen_gas", "hydrogen_gas", "nitrogen_gas", "compressed_air", "lava" -> 1;
            default -> name.contains("waste") || name.contains("spent") || name.contains("residue") || name.contains("offgas") ? 6 : 3;
        };
    }

    private static List<PlantProcess> wetReactions(CERecipeTypes type) {
        var level = Minecraft.getInstance().level;if (level == null) return List.of();
        return level.getRecipeManager().getAllRecipesFor(type.<net.minecraft.world.item.crafting.RecipeInput, com.simibubi.create.content.processing.recipe.StandardProcessingRecipe<net.minecraft.world.item.crafting.RecipeInput>>getType()).stream().map(holder -> {
            var recipe = holder.value();
            return new PlantProcess(recipe.getIngredients().stream().map(ingredient -> Arrays.asList(ingredient.getItems())).toList(),
                recipe.getFluidIngredients().stream().map(ingredient -> ingredient.getFluids()[0]).toList(),
                type == CERecipeTypes.CLARIFYING ? List.of(CEWetProcessing.FLOCCULANT.toStack()) : List.of(),
                recipe.getRollableResults().stream().map(ProcessingOutput::getStack).toList(), recipe.getFluidResults(), note(type.getId().getPath() + (recipe.getFluidResults().size() > 1 ? "_two_phase" : ""), recipe.getProcessingDuration(), TransportConfig.cleanRpm(), TransportConfig.flocculantBoost()))
                .withFluidOptions(recipe.getFluidIngredients().stream().map(ingredient -> Arrays.asList(ingredient.getFluids())).toList());
        }).toList();
    }

    private static void verifyRecipeTrace(mezz.jei.api.runtime.IJeiRuntime runtime) {
        var manager=runtime.getRecipeManager();
        var focus=runtime.getJeiHelpers().getFocusFactory();
        for(var feed:List.of(FluidForm.PRESSURISED_NITROGEN,FluidForm.PRESSURISED_HYDROGEN)) {
            var feedFocus=focus.createFocus(mezz.jei.api.recipe.RecipeIngredientRole.INPUT,mezz.jei.api.neoforge.NeoForgeTypes.FLUID_STACK,f(feed,1000));
            var synthesis=manager.createRecipeLookup(type("haber_bosch")).limitFocus(List.of(feedFocus)).get().toList();
            if(synthesis.isEmpty() || synthesis.stream().noneMatch(r->r.kept().stream().anyMatch(i->i.is(CEItems.IRON_CATALYST.get()))))throw new IllegalStateException("JEI cannot trace "+feed.id()+" into Haber-Bosch with iron catalyst");
        }
        var gasFocus=focus.createFocus(mezz.jei.api.recipe.RecipeIngredientRole.INPUT,mezz.jei.api.neoforge.NeoForgeTypes.FLUID_STACK,new net.neoforged.neoforge.fluids.FluidStack(CEFluids.NITROGEN_GAS.get(),1000));
        if(manager.createRecipeLookup(type("gas_compression")).limitFocus(List.of(gasFocus)).get().noneMatch(r->r.fluidResults().stream().anyMatch(f->FluidForm.PRESSURISED_NITROGEN.matches(f))))
            throw new IllegalStateException("JEI cannot trace nitrogen through the compressor");
        var counts=new java.util.LinkedHashMap<String,Integer>();
        for(var kind:kinds()) {
            var recipes=manager.createRecipeLookup(kind.type()).get().toList();counts.put(kind.type().getUid().getPath(),recipes.size());
            for(var recipe:recipes)for(int i=0;i<recipe.fluids().size();i++) {
                var options=recipe.fluidOptions().get(i);
                int amount=recipe.fluids().get(i).getAmount();
                if(options.isEmpty() || options.stream().anyMatch(f->f.isEmpty() || f.getAmount()!=amount))throw new IllegalStateException("Missing or mis-sized JEI fluid alternatives");
            }
        }
        var level=Minecraft.getInstance().level;
        int expected=(int)level.getRecipeManager().getAllRecipesFor(CERecipeTypes.PRESSURE_REACTION.<net.minecraft.world.item.crafting.RecipeInput,PressureReactionRecipe>getType()).stream()
            .filter(r->r.value().module()==ReactorModule.STIRRED || r.value().module()==ReactorModule.NONE).count();
        if(counts.get("stirred_reactor")!=expected)throw new IllegalStateException("A pressure reaction is missing from JEI");
        try {java.nio.file.Files.writeString(java.nio.file.Path.of("recipe-trace-audit.json"),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(counts));}catch(java.io.IOException e){throw new RuntimeException(e);}
        org.slf4j.LoggerFactory.getLogger(CreateKombinatJeiPlugin.class).info("RECIPE TRACE PASSED: H2 + N2 -> synthesis gas -> Haber-Bosch; recipe counts {}",counts);
    }

    private static mezz.jei.api.runtime.IJeiRuntime checkRuntime;
    private static void auditAvailability(mezz.jei.api.runtime.IJeiRuntime runtime) {
        var missing = new java.util.TreeSet<String>();var names = new java.util.TreeMap<String, String>();var keys = new java.util.TreeMap<String, String>();var itemNames = new java.util.TreeMap<String, String>();
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(CreateKombinat.MOD_ID) || item instanceof com.simibubi.create.content.processing.sequenced.SequencedAssemblyItem) continue;
            itemNames.put(id.toString(), item.getDefaultInstance().getHoverName().getString());
            var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, item.getDefaultInstance());
            if (runtime.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get().findAny().isEmpty()) missing.add(id.getPath());
        }
        for (var fluid : net.minecraft.core.registries.BuiltInRegistries.FLUID) {
            var id = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid);
            if ((!id.getNamespace().equals(CreateKombinat.MOD_ID) && !id.getNamespace().equals("createdieselgenerators")) || id.getPath().startsWith("flowing_")) continue;
            names.put(id.toString(), fluid.getFluidType().getDescription().getString());keys.put(id.toString(), fluid.getFluidType().getDescriptionId());
        }
        var untranslated = new java.util.TreeMap<String, String>();
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var name = item.getDefaultInstance().getHoverName().getString();
            if (!name.codePoints().anyMatch(c -> c >= 0x3040)) untranslated.put("item " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item) + " " + item.getDescriptionId(), name);
        }
        for (var fluid : net.minecraft.core.registries.BuiltInRegistries.FLUID) {
            if (fluid.defaultFluidState().isEmpty() || !fluid.isSource(fluid.defaultFluidState())) continue;
            var name = fluid.getFluidType().getDescription().getString();
            if (!name.codePoints().anyMatch(c -> c >= 0x3040)) untranslated.put("fluid " + net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid) + " " + fluid.getFluidType().getDescriptionId(), name);
        }
        var jeiTooltips = new java.util.TreeMap<String, List<String>>();
        var fluidRenderer = runtime.getIngredientManager().getIngredientRenderer(mezz.jei.api.neoforge.NeoForgeTypes.FLUID_STACK);
        for (var fluid : List.of(CESharedChemicals.SULFUROUS_ACID.get(), CESharedChemicals.SULFUR_DIOXIDE.get())) {
            @SuppressWarnings("removal") var lines = fluidRenderer.getTooltip(new FluidStack(fluid, 200), net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            jeiTooltips.put(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid).toString(), lines.stream().map(Component::getString).toList());
        }
        var variants = new java.util.ArrayList<ItemStack>();
        CEFluidBottles.display((stack, visibility) -> {
            if (stack.is(CEFluidBottles.FLUID_BOTTLE.get()) || stack.is(CEFluidBottles.SPLASH_FLUID_BOTTLE.get()))
                variants.add(stack);
        });
        var ingredients = runtime.getIngredientManager().getAllIngredients(mezz.jei.api.constants.VanillaTypes.ITEM_STACK);
        var missingVariants = new java.util.ArrayList<String>();
        var noOutput = new java.util.ArrayList<String>();
        for (var stack : variants) {
            var label = stack.getItem().getDescriptionId() + " " + stack.getHoverName().getString();
            if (ingredients.stream().noneMatch(entry -> ItemStack.isSameItemSameComponents(entry, stack))) missingVariants.add(label);
            var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT,
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, stack);
            if (runtime.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get().findAny().isEmpty())
                noOutput.add(label);
        }
        try {java.nio.file.Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("recipe-availability.json"), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(java.util.Map.of("bottlesChecked", variants.size(), "bottlesMissing", missingVariants, "bottlesWithoutOutput", noOutput, "withoutRecipe", missing, "fluidNames", names, "fluidKeys", keys, "itemNames", itemNames, "jeiTooltips", jeiTooltips, "untranslated", untranslated)));} catch (java.io.IOException error) {throw new RuntimeException(error);}
    }

    public static void showCheckCategory(String id) {
        if(checkRuntime==null)throw new IllegalStateException("JEI trace check is not ready");
        if (id.startsWith("item/")) {
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id.substring(5)));
            var focus = checkRuntime.getJeiHelpers().getFocusFactory().createFocus(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT,
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, new ItemStack(item));
            checkRuntime.getRecipesGui().show(focus);
        } else if (id.startsWith("fluid=")) {
            var fluid = net.minecraft.core.registries.BuiltInRegistries.FLUID.get(net.minecraft.resources.ResourceLocation.parse(id.substring(6)));
            checkRuntime.getRecipesGui().show(checkRuntime.getJeiHelpers().getFocusFactory().createFocus(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT,
                mezz.jei.api.neoforge.NeoForgeTypes.FLUID_STACK, new net.neoforged.neoforge.fluids.FluidStack(fluid, 1000)));
        } else checkRuntime.getRecipesGui().showTypes(List.of(type(id)));
    }
    @Override public void onRuntimeUnavailable() {
        synthesisLinks.runtime(null);
        checkRuntime = null;
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        // JEI may collect empty bottle stacks outside the creative tab.
        var manager = runtime.getIngredientManager();
        var items = mezz.jei.api.constants.VanillaTypes.ITEM_STACK;
        var obsolete = manager.getAllIngredients(items).stream().filter(stack -> {
            if (!stack.is(CEFluidBottles.FLUID_BOTTLE.get()) && !stack.is(CEFluidBottles.SPLASH_FLUID_BOTTLE.get())) return false;
            var contents = stack.get(CEFluidBottles.CONTENTS.get());
            return contents == null || contents.isEmpty();
        }).toList();
        if (!obsolete.isEmpty()) manager.removeIngredientsAtRuntime(items, obsolete);
        synthesisLinks.runtime(runtime);
        if (Boolean.getBoolean("kombinat.recipeTraceCheck") || Boolean.getBoolean("kombinat.recipeScreenCheck")) checkRuntime = runtime;
        if (Boolean.getBoolean("kombinat.recipeTraceCheck")) verifyRecipeTrace(runtime);
        if (Boolean.getBoolean("kombinat.recipeAvailabilityCheck")) auditAvailability(runtime);
    }

    @Override
    public ResourceLocation getPluginUid() {
        return CreateKombinat.location("jei_plugin");
    }

}
