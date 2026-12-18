package net.createplant.client;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.GsonBuilder;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in creative flat world with one integrated chemical complex: the ammonia-gunpowder line in the middle (as {@link AmmoniaGunpowderPlaytestWorld}
 * builds it), the petrochemical and synthetic rubber area to its north and the industrial potion area to its south. Every area builds on the server,
 * the whole complex runs at once at a raised tick rate until each area's product has arrived, then it takes the screenshots and saves the world.
 * {@code -Dcreateplant.kombinatSections=petro,potions} builds only the named areas, for working on one.
 */
public final class KombinatPlaytestWorld {
    static final Logger LOG = LoggerFactory.getLogger(KombinatPlaytestWorld.class);
    static final int Y = -60, TICK_RATE = Integer.getInteger("createplant.kombinatTickRate", 1000), TIMEOUT = Integer.getInteger("createplant.kombinatTicks", 150_000);
    private static final String WORLD = "createplant-kombinat-" + System.currentTimeMillis();
    private static final List<String> NAMES = List.of(System.getProperty("createplant.kombinatSections", "ammonia,petro,potions").split(","));
    static final Map<String, Object> REPORT = new LinkedHashMap<>();

    /** One area of the complex: it builds its units, is told every server tick, and says when its product has arrived. */
    interface Section {
        String name();
        void build(ServerLevel level);
        void tick(ServerLevel level, long serverTicks);
        boolean done();
        /** Where to stand and what to look at for this area's screenshot, x y z of the eye then of the target; y counts from the floor. */
        double[] view();
    }

    /** Client ticks to wait after each move before the screenshot, for the chunks around the new place to arrive. */
    private static final int SHOT_WAIT = 200;
    private static final List<Section> SECTIONS = new ArrayList<>();
    private static final List<String> SHOTS = new ArrayList<>();
    private static final List<double[]> VIEWS = new ArrayList<>();
    private static volatile String failure;
    private static volatile boolean done;
    private static int phase, ticks;
    private static long serverTicks;

    private KombinatPlaytestWorld() { }

    /** A saved complex to open and run for a while instead of building one ({@code -Dcreateplant.kombinatReload=<save folder>}), as a player reopening the world does. */
    private static final String RELOAD = System.getProperty("createplant.kombinatReload");

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (RELOAD != null) {
                if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) { phase = 1; ticks = 0; mc.options.pauseOnLostFocus = false; mc.createWorldOpenFlows().openWorld(RELOAD, () -> { }); }
                else if (phase == 1 && mc.level != null && ++ticks > 2400) { phase = -2; LOG.info("KOMBINAT RELOAD RAN {} ticks", ticks); mc.stop(); }
                return;
            }
            if (phase == 0 && mc.screen != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 1;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance().set(Math.max(16, mc.options.renderDistance().get()));
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings("Create-Plant kombinat", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            } else if (phase == 1 && mc.level != null && mc.getOverlay() == null && ++ticks > 80) {
                phase = 2;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        build(server.overworld());
                        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, KombinatPlaytestWorld::serverTick);
                    } catch (RuntimeException error) {
                        LOG.error("KOMBINAT build failed", error);
                        failure = error.toString();
                    }
                });
            } else if (phase == 2) {
                if (failure != null) throw new IllegalStateException(failure);
                if (!done) return;
                phase = 3;
                ticks = 0;
                mc.options.fov().set(90);
                mc.options.hideGui = true;
                look(mc, VIEWS.getFirst());
            } else if (phase == 3 && ++ticks % SHOT_WAIT == 0 && ticks / SHOT_WAIT <= SHOTS.size()) {
                if (mc.getToasts() != null) mc.getToasts().clear();
                int shot = ticks / SHOT_WAIT - 1;
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "kombinat-" + SHOTS.get(shot) + ".png", mc.getMainRenderTarget(), message -> { });
                if (shot + 1 < SHOTS.size()) {
                    // A board shot ending in "tags" is taken without goggles, so its plates show the tags instead of the readings.
                    mc.player.setItemSlot(EquipmentSlot.HEAD, SHOTS.get(shot + 1).endsWith("tags") ? net.minecraft.world.item.ItemStack.EMPTY : AllItems.GOGGLES.asStack());
                    look(mc, VIEWS.get(shot + 1));
                }
                else {
                    mc.options.hideGui = false;
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> server.saveEverything(false, true, true));
                    phase = 4;
                    ticks = 0;
                }
            } else if (phase == 4 && ++ticks > 60) {
                phase = -2;
                Files.writeString(mc.gameDirectory.toPath().resolve("kombinat-playtest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
                LOG.info("KOMBINAT PLAYTEST VERIFIED: {}", REPORT);
                mc.stop();
            }
        } catch (Exception error) {
            phase = -1;
            LOG.error("KOMBINAT PLAYTEST FAILED: {}", REPORT, error);
            mc.stop();
        }
    }

    private static void build(ServerLevel level) {
        var server = level.getServer();
        var player = server.getPlayerList().getPlayers().getFirst();
        if (NAMES.contains("ammonia")) {
            GunpowderPlant.dieselDriven = NAMES.contains("petro");
            AmmoniaGunpowderPlaytestWorld.build(level, player);
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, AmmoniaGunpowderPlaytestWorld::serverTick);
            SECTIONS.add(new Section() {
                public String name() { return "ammonia"; }
                public void build(ServerLevel l) { }
                public void tick(ServerLevel l, long t) {
                    if (AmmoniaGunpowderPlaytestWorld.failure != null) throw new IllegalStateException("ammonia: " + AmmoniaGunpowderPlaytestWorld.failure);
                }
                public boolean done() { return AmmoniaGunpowderPlaytestWorld.done; }
                public double[] view() { return new double[] {29, 7, 8, 21, 2, -3}; }
            });
        }
        if (NAMES.contains("petro")) SECTIONS.add(new KombinatPetrochem());
        if (NAMES.contains("potions")) SECTIONS.add(new KombinatPotions());
        if (NAMES.contains("ammonia") && (NAMES.contains("petro") || NAMES.contains("potions"))) SECTIONS.add(new KombinatControlRoom());
        for (var section : SECTIONS) if (!section.name().equals("ammonia")) section.build(level);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        server.tickRateManager().setTickRate(TICK_RATE);
        SHOTS.add("overview");
        VIEWS.add(new double[] {105, 45, 60, 55, 0, -20});
        SHOTS.add("aerial");
        // Straight down, north at the top; at this height the picture covers about 240 blocks from top to bottom, the 210 from z -130 to 80, and sits about 12 blocks north of the eye.
        VIEWS.add(new double[] {60, 90, -13, 60, 0, -13.01});
        for (var section : SECTIONS) { SHOTS.add(section.name()); VIEWS.add(section.view()); }
        if (NAMES.contains("ammonia")) {
            // Both boards head on from the middle of the room: the petrochemical and potion board on the south wall, the ammonia board on the north wall.
            SHOTS.add("board-south");
            VIEWS.add(new double[] {24.5, 3, 10, 24.5, 3, 19});
            SHOTS.add("board-north");
            VIEWS.add(new double[] {25.5, 3, 18, 25.5, 3, 9});
            SHOTS.add("board-north-tags");
            VIEWS.add(new double[] {25.5, 3, 18, 25.5, 3, 9});
        }
        BlockPos spawn = new BlockPos(48, Y, 24);
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 180, 12);
        player.setRespawnPosition(Level.OVERWORLD, spawn, 180, true, false);
        level.setDefaultSpawnPos(spawn, 180);
        player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
        player.getInventory().setItem(1, AllItems.WRENCH.asStack());
        REPORT.put("world", WORLD);
        REPORT.put("sections", NAMES);
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (done || failure != null) return;
        try {
            var level = event.getServer().overworld();
            serverTicks++;
            // The ammonia line drops the rate to normal once its gunpowder is in; the rest of the complex still runs.
            if (level.getServer().tickRateManager().tickrate() != TICK_RATE) level.getServer().tickRateManager().setTickRate(TICK_RATE);
            boolean all = true;
            for (var section : SECTIONS) {
                if (section.done()) { mark(section.name() + "Done"); continue; }
                all = false;
                section.tick(level, serverTicks);
            }
            if (serverTicks % 400 == 0) LOG.info("KOMBINAT tick {} {}", serverTicks, REPORT);
            PlaytestPlant.require(serverTicks < TIMEOUT, "The complex stalled: " + REPORT);
            if (!all) return;
            level.getServer().tickRateManager().setTickRate(20);
            if (NAMES.contains("ammonia")) REPORT.put("ammonia", new LinkedHashMap<>(AmmoniaGunpowderPlaytestWorld.REPORT));
            REPORT.put("ticks", serverTicks);
            done = true;
        } catch (RuntimeException error) {
            LOG.error("KOMBINAT tick failed", error);
            failure = error.getMessage();
        }
    }

    /** Whether every area but {@code except} is done. */
    static boolean sectionsDone(Section except) {
        for (var section : SECTIONS) if (section != except && !section.done()) return false;
        return true;
    }

    /** Notes the tick an event first happened in the report. */
    static void mark(String key) {
        if (!REPORT.containsKey(key + "At")) {
            REPORT.put(key + "At", serverTicks);
            LOG.info("KOMBINAT {} at tick {}", key, serverTicks);
        }
    }

    /** Stands at the first three coordinates of the view and looks at the last three. */
    private static void look(Minecraft mc, double[] v) {
        double dx = v[3] - v[0], dy = v[4] - v[1], dz = v[5] - v[2];
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(v[0] + .5, Y + v[1], v[2] + .5, yaw, pitch);
        });
    }
}
