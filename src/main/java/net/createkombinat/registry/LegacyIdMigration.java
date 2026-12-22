package net.createkombinat.registry;

import com.mojang.serialization.Codec;
import java.nio.file.Files;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * TEMPORARY: loads saves from before the mod id became create_kombinat. Delete this file (and its few callers) at the public release.
 * Every registry entry answers to its old id too, so blocks, items, fluids, block entities and components saved under the old id load;
 * fluid ids kept as plain map keys (mixtures) are read under the new id; the plant network's saved data file is moved to its new name.
 */
public final class LegacyIdMigration {
    public static final String OLD_ID = "create_refinery_n_reactors";
    /** A resource id that reads an old-namespace id as the new one, and writes the new one. */
    public static final Codec<ResourceLocation> ID = ResourceLocation.CODEC.xmap(LegacyIdMigration::id, id -> id);

    private static final java.util.Map<net.minecraft.server.level.ServerLevel, java.util.Set<String>> MOVED_DATA = new java.util.WeakHashMap<>();
    private static final java.util.Set<MinecraftServer> MOVED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private LegacyIdMigration() { }

    public static void register(IEventBus modEventBus) { modEventBus.addListener(EventPriority.LOWEST, LegacyIdMigration::addAliases); }

    private static void addAliases(RegisterEvent event) {
        Registry<?> registry = event.getRegistry();
        for (ResourceLocation id : java.util.List.copyOf(registry.keySet()))
            if (id.getNamespace().equals(CreateKombinat.MOD_ID)) registry.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_ID, id.getPath()), id);
    }

    public static ResourceLocation id(ResourceLocation id) { return id.getNamespace().equals(OLD_ID) ? CreateKombinat.location(id.getPath()) : id; }

    public static ResourceLocation gasComponentId(ResourceLocation id) {
        if ((id.getNamespace().equals(CreateKombinat.MOD_ID) || id.getNamespace().equals(OLD_ID)
            || id.getNamespace().equals("create_heavy_indusstry")) && (id.getPath().equals("other_gases") || id.getPath().equals("flowing_other_gases")))
            return CreateKombinat.location("argon_gas");
        return id;
    }

    /** Renames the world's saved data file {@code oldName} to {@code newName} when only the old one exists. */
    public static void moveSavedData(MinecraftServer server, String oldName, String newName) {
        if (!MOVED.add(server)) return;
        var dir = server.getWorldPath(LevelResource.ROOT).resolve("data");
        var from = dir.resolve(oldName + ".dat");var to = dir.resolve(newName + ".dat");
        try { if (Files.exists(from) && !Files.exists(to)) Files.move(from, to); }
        catch (java.io.IOException e) { com.mojang.logging.LogUtils.getLogger().error("Could not move saved data {} to {}", from, to, e); }
    }

    /** Before the rename, the saved data files of a dimension were named createplant_*; renames {@code kombinat_x} from {@code createplant_x} when only the old one exists, once per file and level. */
    public static void moveLegacyData(net.minecraft.server.level.ServerLevel level, String newName) {
        if (!MOVED_DATA.computeIfAbsent(level, l -> new java.util.HashSet<>()).add(newName)) return;
        var dir = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("data");
        var from = dir.resolve(newName.replaceFirst("^kombinat_", "createplant_") + ".dat");var to = dir.resolve(newName + ".dat");
        try { if (Files.exists(from) && !Files.exists(to)) Files.move(from, to); }
        catch (java.io.IOException e) { com.mojang.logging.LogUtils.getLogger().error("Could not move saved data {} to {}", from, to, e); }
    }

    /** Saves under the old id load as the current objects; dropped with the rest of this file. */
    @net.neoforged.neoforge.gametest.GameTestHolder(CreateKombinat.MOD_ID)
    @net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
    public static final class Tests {
        @net.minecraft.gametest.framework.GameTest(template = "test_reactor")
        public static void oldModIdSavesLoad(net.minecraft.gametest.framework.GameTestHelper h) {
            var lookup = h.getLevel().registryAccess();
            var state = new net.minecraft.nbt.CompoundTag();state.putString("Name", OLD_ID + ":tank_casing");
            h.assertTrue(net.minecraft.nbt.NbtUtils.readBlockState(lookup.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), state).is(CEBlocks.TANK_CASING.get()), "An old chunk palette entry is the block");
            var item = new net.minecraft.nbt.CompoundTag();item.putString("id", OLD_ID + ":stainless_steel_ingot");item.putInt("count", 5);
            var stack = net.minecraft.world.item.ItemStack.parseOptional(lookup, item);
            h.assertTrue(stack.is(CEItems.STAINLESS_STEEL_INGOT.get()) && stack.getCount() == 5, "An old item stack keeps its item: " + stack);
            var fluid = new net.minecraft.nbt.CompoundTag();fluid.putString("id", OLD_ID + ":nitrogen_gas");fluid.putInt("amount", 250);
            h.assertTrue(net.neoforged.neoforge.fluids.FluidStack.parseOptional(lookup, fluid).is(CEFluids.NITROGEN_GAS.get()), "An old fluid stack keeps its fluid");
            var be = new net.minecraft.nbt.CompoundTag();be.putString("id", OLD_ID + ":tank_casing");
            h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.get(ResourceLocation.parse(be.getString("id"))) == CEBlockEntityTypes.TANK_CASING.get(), "An old block entity type resolves");
            var mixture = new net.minecraft.nbt.CompoundTag();mixture.putInt(OLD_ID + ":nitrogen_gas", 300);mixture.putInt(OLD_ID + ":hydrogen_gas", 700);
            var contents = net.createkombinat.mixture.MixtureContents.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, mixture).getOrThrow();
            h.assertTrue(contents.amounts().getOrDefault(CreateKombinat.location("nitrogen_gas"), 0) == 300, "A saved mixture keys its fluids by the new ids: " + contents);
            h.succeed();
        }
    }

    /** With -Dkombinat.legacyCheck=<file>: counts what loaded of this mod around the playtest plant in the opened world, writes it to the file and stops. */
    @net.neoforged.fml.common.EventBusSubscriber(modid = CreateKombinat.MOD_ID)
    public static final class Check {
        @net.neoforged.bus.api.SubscribeEvent
        public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
            String out = System.getProperty("kombinat.legacyCheck");
            if (out == null) return;
            var server = event.getServer();var level = server.overworld();
            int blocks = 0, foreign = 0;var entities = new java.util.TreeMap<String, Integer>();var boards = new java.util.ArrayList<Integer>();
            for (int cx = -16; cx <= 8; cx++) for (int cz = -10; cz <= 8; cz++) {
                var chunk = level.getChunk(cx, cz);
                for (var section : chunk.getSections()) {
                    if (section.hasOnlyAir()) continue;
                    for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(section.getBlockState(x, y, z).getBlock());
                        if (id.getNamespace().equals(CreateKombinat.MOD_ID)) blocks++;
                        if (id.getNamespace().equals(OLD_ID)) foreign++;
                    }
                }
                for (var be : chunk.getBlockEntities().values()) {
                    var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
                    if (id != null && !id.getNamespace().equals("minecraft")) entities.merge(id.getNamespace(), 1, Integer::sum);
                    if (be instanceof net.createkombinat.block.entity.InstrumentBoardBlockEntity board && !board.nodes.isEmpty()) boards.add(board.nodes.size());
                }
            }
            int nodes = net.createkombinat.dcs.PlantNetworkSavedData.get(server).all().stream().mapToInt(n -> n.nodes.size()).sum();
            String json = "{\"blocks\":" + blocks + ",\"oldNamespaceBlocks\":" + foreign + ",\"blockEntities\":\"" + entities + "\",\"networkNodes\":" + nodes + ",\"boardNodes\":\"" + boards + "\"}";
            try { java.nio.file.Files.writeString(java.nio.file.Path.of(out), json); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            server.halt(false);
        }
    }
}
