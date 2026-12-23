package net.createkombinat.registry;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Resolves ids saved under the previous mod id to the current entries, so blocks, items, block entities and fluids in worlds
 * from before the mod got its current name load instead of being dropped.
 */
public final class CELegacyIds {
    private static final String PREVIOUS_MOD_ID = "create_heavy_indusstry";
    private static final ResourceLocation NOZZLE = ResourceLocation.fromNamespaceAndPath("create", "nozzle");
    /** Retired entries merged into another one: saved blocks, items and block entities of the old id load as the new one. */
    private static final Map<String, String> MERGED = Map.ofEntries(
        Map.entry("electrolysis_cell", "stainless_steel_basin"),
        Map.entry("lead_acid_battery_terminal", "lead_acid_battery"),
        Map.entry("pentlandite", "raw_nickel"),
        Map.entry("galena", "raw_lead"),
        Map.entry("ammonia_separator", "gas_liquid_separator"),
        Map.entry("cooler_radiator", "closed_cooling_tower_layer"),
        Map.entry("open_cooling_radiator", "open_cooling_tower_layer"),
        Map.entry("chlorobenzene", "benzene"), Map.entry("chlorotoluene", "toluene"),
        Map.entry("flowing_chlorobenzene", "flowing_benzene"), Map.entry("flowing_chlorotoluene", "flowing_toluene"),
        Map.entry("chlorobenzene_bucket", "benzene_bucket"), Map.entry("chlorotoluene_bucket", "toluene_bucket"),
        Map.entry("gasifier_casing", "steam_gasifier"), Map.entry("water_cooled_refractory_wall", "steam_gasifier"), Map.entry("entrained_burner_nozzle", "steam_gasifier"),
        Map.entry("slag_tap_hearth", "steam_gasifier"), Map.entry("quench_sight_glass", "steam_gasifier"),
        // Retired pipe materials load as the remaining pipe that covers their duty: metal lines as stainless steel, plastic and ceramic ones as nickel alloy.
        Map.entry("gas_pipe", "stainless_steel_pipe"), Map.entry("large_gas_pipe", "stainless_steel_pipe"), Map.entry("reinforced_pipe", "stainless_steel_pipe"),
        Map.entry("cryogenic_pipe", "stainless_steel_pipe"), Map.entry("resin_pipe", "nickel_alloy_pipe"), Map.entry("pvc_pipe", "nickel_alloy_pipe"), Map.entry("ceramic_pipe", "nickel_alloy_pipe"),
        Map.entry("reinforced_pump", "stainless_steel_pump"), Map.entry("cryogenic_pump", "stainless_steel_pump"), Map.entry("gas_pump", "stainless_steel_pump"),
        Map.entry("large_gas_pump", "stainless_steel_pump"), Map.entry("resin_pump", "stainless_steel_pump"), Map.entry("pvc_pump", "stainless_steel_pump"),
        Map.entry("clarifier_feed_port", "tank_casing"),
        Map.entry("overflow_weir", "tank_casing"),
        Map.entry("underflow_drain", "tank_casing"),
        Map.entry("clarifier_basin_wall", "tank_casing"),
        // The tube piped tank was the shell-and-tube exchanger's casing before it was named for its job; its saved cells fit the fluid heat exchanger.
        Map.entry("tube_piped_tank", "fluid_heat_exchanger"),
        // Plain steel was removed; every use became stainless steel, so saved steel stays as its stainless counterpart.
        Map.entry("steel_ingot", "stainless_steel_ingot"), Map.entry("cast_steel_slab", "cast_stainless_steel_slab"),
        Map.entry("electrical_steel_sheet", "electrical_stainless_sheet"),
        Map.entry("steel_rail_stock", "stainless_rail_stock"), Map.entry("thick_steel_plate", "thick_stainless_plate"));

    /** The dyed large flywheels were retired with their recoloured Create texture; saved ones load as the plain large flywheel. */
    private static final List<String> DYED_FLYWHEELS = Arrays.stream(DyeColor.values()).filter(color -> color != DyeColor.YELLOW)
        .map(color -> color.getName() + "_large_flywheel").toList();

    private CELegacyIds() { }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(EventPriority.LOWEST, CELegacyIds::addAliases);
    }

    public static boolean wasAirFilter(String id) {
        return id.equals(CreateKombinat.MOD_ID + ":air_filter") || id.equals(PREVIOUS_MOD_ID + ":air_filter");
    }

    private static void merge(Registry<?> registry, String retiredPath, String targetPath) {
        var target = ResourceLocation.fromNamespaceAndPath(CreateKombinat.MOD_ID, targetPath);
        if (!registry.containsKey(target)) return;
        var namespaces = (targetPath.equals("nickel_alloy_pipe") || targetPath.equals("argon_gas") || targetPath.equals("flowing_argon_gas"))
            ? List.of(CreateKombinat.MOD_ID, PREVIOUS_MOD_ID, LegacyIdMigration.OLD_ID)
            : List.of(CreateKombinat.MOD_ID, PREVIOUS_MOD_ID);
        for (String namespace : namespaces) {
            var retired = ResourceLocation.fromNamespaceAndPath(namespace, retiredPath);
            if (!registry.containsKey(retired)) registry.addAlias(retired, target);
        }
    }

    private static void aliasRetiredMaterials(Registry<?> registry) {
        if (!registry.key().equals(Registries.ITEM)) return;
        var replacements = new java.util.HashMap<>(Map.of(
            "unfired_ceramic_pipe", ResourceLocation.withDefaultNamespace("clay_ball"),
            "industrial_resin", CreateKombinat.location("polypropylene"),
            "plastic_sheet", CreateKombinat.location("polyethylene"),
            "rubber_gasket", CreateKombinat.location("synthetic_rubber_sheet"),
            "heat_resistant_gasket", CreateKombinat.location("synthetic_rubber_sheet"),
            "flame_retardant_pellet", CreateKombinat.location("polypropylene"),
            "paraffin_wax", ResourceLocation.withDefaultNamespace("honeycomb"),
            "phenolic_resin", CreateKombinat.location("polypropylene"),
            "phenolic_board", CreateKombinat.location("polypropylene"),
            "reagent_bottle", ResourceLocation.withDefaultNamespace("glass_bottle")));
        replacements.put("ammonium_sulfate", CreateKombinat.location("urea"));
        replacements.put("phosphate_compound", CreateKombinat.location("phosphate_fertilizer"));
        replacements.put("chromium_ingot", CreateKombinat.location("ferrochrome"));
        replacements.put("corrosion_resistant_bucket", CreateKombinat.location("stainless_steel_bucket"));
        replacements.put("water_gas_bucket", CreateKombinat.location("hydrogen_gas_bucket"));
        replacements.put("lead_sinter", CreateKombinat.location("lead_ingot"));
        replacements.put("cement_clinker", ResourceLocation.withDefaultNamespace("brick"));
        replacements.put("ground_clinker", ResourceLocation.withDefaultNamespace("brick"));
        replacements.forEach((path, target) -> {
            if (!registry.containsKey(target)) return;
            for (String namespace : List.of(CreateKombinat.MOD_ID, PREVIOUS_MOD_ID, LegacyIdMigration.OLD_ID)) {
                var retired = ResourceLocation.fromNamespaceAndPath(namespace, path);
                if (!registry.containsKey(retired)) registry.addAlias(retired, target);
            }
        });
    }

    private static void aliasRetiredCables(Registry<?> registry) {
        ResourceLocation target;
        if (registry.key().equals(Registries.ITEM)) {
            target = ResourceLocation.fromNamespaceAndPath("electroenergetics", "heavily_insulated_wire_spool");
        } else if (registry == com.george_vi.electroenergetics.CEERegistries.WIRE_TYPE) {
            target = ResourceLocation.fromNamespaceAndPath("electroenergetics", "heavily_insulated");
        } else {
            return;
        }
        if (!registry.containsKey(target)) return;
        for (String namespace : List.of(CreateKombinat.MOD_ID, PREVIOUS_MOD_ID, LegacyIdMigration.OLD_ID)) {
            for (String path : List.of("high_voltage_cable", "fire_resistant_cable")) {
                registry.addAlias(ResourceLocation.fromNamespaceAndPath(namespace, path), target);
            }
        }
    }

    private static void addAliases(RegisterEvent event) {
        Registry<?> registry = event.getRegistry();
        for (ResourceLocation id : registry.keySet()) {
            if (id.getNamespace().equals(CreateKombinat.MOD_ID))
                registry.addAlias(ResourceLocation.fromNamespaceAndPath(PREVIOUS_MOD_ID, id.getPath()), id);
        }
        for (var merged : MERGED.entrySet()) merge(registry, merged.getKey(), merged.getValue());
        for (String dyed : DYED_FLYWHEELS) merge(registry, dyed, "large_flywheel");
        aliasRetiredCables(registry);
        aliasRetiredMaterials(registry);
        var key = registry.key();
        if (key.equals(Registries.FLUID) || key.equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.FLUID_TYPES)) {
            merge(registry, "other_gases", "argon_gas");
            if (key.equals(Registries.FLUID)) merge(registry, "flowing_other_gases", "flowing_argon_gas");
        }
        // The retired resin pipe had its own block entity type; its nickel alloy replacement uses the material pipe one.
        var materialPipe = CreateKombinat.location("material_pipe");
        if (key.equals(Registries.BLOCK_ENTITY_TYPE) && registry.containsKey(materialPipe))
            for (String namespace : List.of(CreateKombinat.MOD_ID, PREVIOUS_MOD_ID, LegacyIdMigration.OLD_ID)) registry.addAlias(ResourceLocation.fromNamespaceAndPath(namespace, "resin_pipe"), materialPipe);
        if ((key.equals(Registries.BLOCK) || key.equals(Registries.ITEM) || key.equals(Registries.BLOCK_ENTITY_TYPE)) && registry.containsKey(NOZZLE)) {
            for (String namespace : List.of(CreateKombinat.MOD_ID, PREVIOUS_MOD_ID))
                registry.addAlias(ResourceLocation.fromNamespaceAndPath(namespace, "air_filter"), NOZZLE);
        }
    }
}
