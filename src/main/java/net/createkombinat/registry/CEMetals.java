package net.createkombinat.registry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.createkombinat.CreateKombinat;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Ores of the seven engineering metals and the minerals, oxides and sulfate liquors between ore and metal. Each ore has a stone
 * and a deepslate form and drops its mineral; the existing engineering ingots are in {@link CEItems}.
 */
public final class CEMetals {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CreateKombinat.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CreateKombinat.MOD_ID);

    /** Ore name to the mineral it drops. */
    public static final Map<String, DeferredItem<Item>> MINERALS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<BlockItem>> ORES = new LinkedHashMap<>();
    static {
        for (String ore : new String[] { "ilmenite", "chromite", "galena" }) {
            MINERALS.put(ore, ITEMS.registerSimpleItem(switch (ore) {
                case "galena" -> "raw_lead";
                default -> ore;
            }));
            ORES.put(ore + "_ore", ore(ore + "_ore", Blocks.IRON_ORE));
            ORES.put("deepslate_" + ore + "_ore", ore("deepslate_" + ore + "_ore", Blocks.DEEPSLATE_IRON_ORE));
        }
    }
    public static final DeferredBlock<Block> TITANIUM_BLOCK = BLOCKS.registerSimpleBlock(
        "titanium_block", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK));
    public static final DeferredItem<BlockItem> TITANIUM_BLOCK_ITEM = ITEMS.registerSimpleBlockItem(TITANIUM_BLOCK);
    public static final DeferredItem<Item> TITANIUM_NUGGET = ITEMS.registerSimpleItem("titanium_nugget");
    public static final DeferredItem<Item> CRUSHED_ILMENITE = ITEMS.registerSimpleItem("crushed_ilmenite");
    public static final DeferredItem<Item> SPONGE_TITANIUM = ITEMS.registerSimpleItem("sponge_titanium");
    public static final DeferredItem<Item> TITANIUM_SHEET = ITEMS.registerSimpleItem("titanium_sheet");
    public static final DeferredItem<Item> IRON_SULFATE_HYDRATE = ITEMS.registerSimpleItem("iron_sulfate_hydrate");
    public static final DeferredItem<Item> RUTILE_POWDER = ITEMS.registerSimpleItem("rutile_powder");
    public static final DeferredItem<Item> CHROMIUM_OXIDE = ITEMS.registerSimpleItem("chromium_oxide");
    public static final DeferredItem<Item> IRON_OXIDE_RED = ITEMS.registerSimpleItem("iron_oxide_red");

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> IRON_SULFATE_SOLUTION = stream("iron_sulfate_solution", 0xEEA9C48C);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COPPER_SULFATE_SOLUTION = stream("copper_sulfate_solution", 0xEE3D86D2);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> ZINC_SULFATE_SOLUTION = stream("zinc_sulfate_solution", 0xEED6E2DE);
    public static final DeferredItem<Item> LEAD_NUGGET = ITEMS.registerSimpleItem("lead_nugget");
    public static final DeferredItem<Item> LEAD_INGOT = ITEMS.registerSimpleItem("lead_ingot");
    public static final DeferredItem<Item> SODIUM_LEAD_ALLOY = ITEMS.registerSimpleItem("sodium_lead_alloy");
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LEAD_CHLORIDE_SOLUTION = stream("lead_chloride_solution", 0xEEE6E2D2);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> DILUTE_SULFURIC_ACID = stream("dilute_sulfuric_acid", 0xEED4DB96);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COPPER_EXTRACTANT = stream("copper_extractant", 0xEEE8DC8A);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LOADED_COPPER_EXTRACTANT = stream("loaded_copper_extractant", 0xEE2F6B3E);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COPPER_EXTRACTION_EMULSION = stream("copper_extraction_emulsion", 0xEE7FA878);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COPPER_STRIP_EMULSION = stream("copper_strip_emulsion", 0xEE4F8FA6);
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> COPPER_ELECTROLYTE = stream("copper_electrolyte", 0xEE1F4FB0);

    private CEMetals() { }

    private static DeferredItem<BlockItem> ore(String name, Block like) {
        DeferredBlock<DropExperienceBlock> block = BLOCKS.registerBlock(name, properties -> new DropExperienceBlock(UniformInt.of(1, 3), properties),
            BlockBehaviour.Properties.ofFullCopy(like));
        return ITEMS.registerSimpleBlockItem(block);
    }

    private static DeferredHolder<Fluid, BaseFlowingFluid.Source> stream(String name, int color) {
        var hazard = FluidHazards.named(name);
        return new PlantFluid(TYPES, FLUIDS, name, color, () -> FluidType.Properties.create()
            .descriptionId("fluid." + CreateKombinat.MOD_ID + "." + name).supportsBoating(false)
            .temperature((int) Math.round(hazard.kelvin())).density(hazard.gas() ? -1 : 1000), UnaryOperator.identity()).source;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        FLUIDS.register(bus);
    }
}
