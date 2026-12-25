package net.createkombinat.event;

import java.util.List;
import java.util.function.Predicate;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.*;
import net.createkombinat.registry.CEHeating;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Grants the "facilities/" advancements to players standing near a finished multiblock. The structures are checked in about
 * the loaded chunks within two of round each player twice a second, using each controller's own formed check, so no structure needs a hook.
 * ponytail: scans block entities per player; a server with many players in one big plant scans it once each. Upgrade path: a formed-event on the controllers.
 */
public final class FacilityAchievements {
    private record Facility(String id, Predicate<BlockEntity> built) { }
    private static final int RANGE = 24, CHUNKS = 2, PERIOD = 40;
    private static final String HUB = "hub", CRITERION = "built";
    private static final List<Facility> ALL = new java.util.concurrent.CopyOnWriteArrayList<>(List.of(
        of("fractionating_column", FractionatingColumnBlockEntity.class, FractionatingColumnBlockEntity::ready),
        of("ammonia_separator", AmmoniaSeparatorBlockEntity.class, AmmoniaSeparatorBlockEntity::ready),
        of("reaction_tower", ReactionTowerBlockEntity.class, tower -> tower.owner() == tower),
        of("gas_holder", GasHolderBlockEntity.class, GasHolderBlockEntity::formed),
        of("stirred_tank", StirredTankBlockEntity.class, StirredTankBlockEntity::formed),
        of("absorption_tower", AbsorptionTowerBlockEntity.class, AbsorptionTowerBlockEntity::formed),
        of("heat_exchanger", ReactorMachineBlockEntity.class, be -> be.formed() && be.getBlockState().is(CEHeating.EXCHANGER_CONTROLLER)),
        of("electrolysis_cell", ElectrolysisControllerBlockEntity.class, ElectrolysisControllerBlockEntity::formed),
        of("gasifier", GasifierBlockEntity.class, GasifierBlockEntity::formed),
        of("clarifier", WetProcessBlockEntity.class, WetProcessBlockEntity::formed),
        of("flare", FlareTipBlockEntity.class, FlareTipBlockEntity::formed),
        of("quarry", QuarryDriveBlockEntity.class, QuarryDriveBlockEntity::built)));
    private FacilityAchievements() { }
    /** Lets an addon add a facility whose advancement is facilities/<id>. */
    public static <T extends BlockEntity> void register(String id, Class<T> type, Predicate<T> built) { ALL.add(of(id, type, built)); }
    private static <T extends BlockEntity> Facility of(String id, Class<T> type, Predicate<T> built) {
        return new Facility(id, be -> type.isInstance(be) && built.test(type.cast(be)));
    }
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % PERIOD != 0) return;
        var pending = ALL.stream().filter(facility -> !done(player, facility.id)).toList();
        checkInventory(player);
        boolean sleep = player.isSleeping() && !done(player, "challenges/live_in_factory");
        boolean tower = !done(player, "challenges/skyscraper_tower");
        boolean pipes = !done(player, "challenges/pipe_spaghetti");
        boolean flares = !done(player, "challenges/not_eco_friendly");
        if (pending.isEmpty() && !sleep && !tower && !pipes && !flares) return;
        int radius = flares ? 4 : CHUNKS;
        int burning = 0;
        var chunks = player.serverLevel().getChunkSource();
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            var chunk = chunks.getChunkNow(player.chunkPosition().x + x, player.chunkPosition().z + z);
            if (chunk == null) continue;
            int count = 0;
            for (var be : chunk.getBlockEntities().values()) {
                if (pipes && Math.abs(x) <= 1 && Math.abs(z) <= 1
                    && (be.getBlockState().getBlock() instanceof net.createkombinat.block.StainlessPipeBlock
                        || be.getBlockState().getBlock() instanceof net.createkombinat.block.MaterialPipeBlock)
                    && ++count == 100) {
                    award(player, "challenges/pipe_spaghetti");
                    pipes = false;
                }
                if (flares && be instanceof FlareTipBlockEntity tip && tip.burning()
                    && be.getBlockPos().distSqr(player.blockPosition()) <= 4096 && ++burning == 10)
                    award(player, "challenges/not_eco_friendly");
                if (be.getBlockPos().distSqr(player.blockPosition()) > RANGE * RANGE) continue;
                if (tower && be instanceof ReactionTowerBlockEntity reactor && reactor.owner() == reactor
                    && reactor.layers() == ReactionTowerBlockEntity.MAX_LAYERS) award(player, "challenges/skyscraper_tower");
                if (sleep && be.getBlockPos().distSqr(player.blockPosition()) <= 256 && ALL.stream().anyMatch(f -> f.built.test(be)))
                    award(player, "challenges/live_in_factory");
                for (var facility : pending) if (facility.built.test(be) && award(player, facility.id)) award(player, HUB);
            }
        }
    }
    private static void checkInventory(ServerPlayer player) {
        if (!done(player, "challenges/kombinat_master")) {
            boolean complete = true;
            for (var entry : player.server.getAdvancements().getAllAdvancements()) {
                var id = entry.id();
                if (!id.getNamespace().equals(CreateKombinat.MOD_ID) || !id.getPath().startsWith("fluids/")) continue;
                if (id.getPath().equals("fluids/liquids") || id.getPath().equals("fluids/gases") || id.getPath().equals("fluids/mineral_slurry")) continue;
                if (!player.getAdvancements().getOrStartProgress(entry).isDone()) { complete = false; break; }
            }
            if (complete) award(player, "challenges/kombinat_master");
        }
        if (done(player, "challenges/heavy_pockets") && done(player, "challenges/stainless_buckets")) return;
        var buckets = new java.util.HashSet<net.minecraft.world.item.Item>();
        var stainless = new java.util.HashSet<net.minecraft.world.item.Item>();
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (id.getNamespace().equals(CreateKombinat.MOD_ID) && id.getPath().endsWith("_bucket")) buckets.add(stack.getItem());
            if (net.createkombinat.item.StainlessBuckets.marked(stack)
                || stack.getItem() instanceof net.createkombinat.item.ProcessBucketItem bucket
                && bucket.emptyBucket(stack).is(net.createkombinat.registry.CEWorldFluids.STAINLESS_BUCKET.get()))
                stainless.add(stack.getItem());
        }
        if (buckets.size() >= 27) award(player, "challenges/heavy_pockets");
        if (stainless.size() >= 5) award(player, "challenges/stainless_buckets");
    }

    public static void nearbyProcess(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, String name) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server) || server.players().isEmpty()) return;
        var advancement = server.getServer().getAdvancements().get(CreateKombinat.location("guide/" + name));
        if (advancement == null) return;
        for (var player : server.players())
            if (pos.closerToCenterThan(player.position(), 32) && !player.getAdvancements().getOrStartProgress(advancement).isDone())
                player.getAdvancements().award(advancement, CRITERION);
    }

    private static AdvancementHolder holder(ServerPlayer player, String id) {
        return player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(CreateKombinat.MOD_ID, id.startsWith("challenges/") ? id : "facilities/" + id));
    }
    private static boolean done(ServerPlayer player, String id) {
        var holder = holder(player, id);
        return holder == null || player.getAdvancements().getOrStartProgress(holder).isDone();
    }
    private static boolean award(ServerPlayer player, String id) {
        var holder = holder(player, id);
        return holder != null && player.getAdvancements().award(holder, CRITERION);
    }
}
