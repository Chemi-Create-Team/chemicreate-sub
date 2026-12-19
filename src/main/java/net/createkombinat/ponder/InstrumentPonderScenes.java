package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.block.InstrumentLinkBlock;
import net.createkombinat.block.InstrumentPanelBlock;
import net.createkombinat.block.entity.DcsTerminalBlockEntity;
import net.createkombinat.block.entity.InstrumentLinkBlockEntity;
import net.createkombinat.block.entity.InstrumentPanelBlockEntity;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEHeating;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;

/** Smart control pipe and instrument panel; the scenes set the block entities' saved data directly, as a Ponder world runs no control loop. */
public final class InstrumentPonderScenes {
    private static final String PIPE = "ponder.create_kombinat.smart_control_pipe.", PRESSURE = "ponder.create_kombinat.smart_control_pressure.", PANEL = "ponder.create_kombinat.instrument_panel.", FIELD = "ponder.create_kombinat.instrument_link.", TERMINAL = "ponder.create_kombinat.dcs_terminal.";
    private static final java.util.UUID NETWORK = java.util.UUID.fromString("5d1c0f3e-7a52-4e0b-9a43-0c6f2b8e1d11");
    private static final BlockPos SOURCE = new BlockPos(1, 1, 3), PUMP = new BlockPos(2, 1, 3), VALVE = new BlockPos(3, 1, 3), TANK = new BlockPos(5, 1, 3),
        LEFT = new BlockPos(3, 1, 1), RIGHT = new BlockPos(4, 1, 1), LAMP = new BlockPos(2, 1, 1);
    private InstrumentPonderScenes() { }
    /** Set by each scene before it runs; Ponder builds scenes one at a time. */
    private static SceneBuildingUtil current;

    public static void valve(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "smart_control_pipe", PIPE);
        fill(scene, SOURCE, 8000);
        var valve = util.select().position(VALVE);
        scene.world().hideSection(valve, Direction.UP);
        scene.idle(5);
        say(scene, util, TANK, PIPE, "pair");
        click(scene, util, TANK, new ItemStack(CEHeating.SMART_PIPE.asItem()));
        outline(scene, TANK);
        say(scene, util, VALVE, PIPE, "place");
        scene.world().showSection(valve, Direction.DOWN);
        valve(scene, nbt -> { nbt.put("targetMultiblockMasterPos", NbtUtils.writeBlockPos(TANK));nbt.putInt("sv", 60); });
        say(scene, util, TANK, PIPE, "local");
        dial(scene, util, VALVE, 0, false, AllItems.WRENCH.asStack());
        say(scene, util, VALVE, PIPE, "wrench");
        dial(scene, util, VALVE, 0, false, ItemStack.EMPTY);
        say(scene, util, VALVE, PIPE, "target");
        int[][] steps = { {0, 100, 100}, {1000, 12, 100}, {3000, 37, 75}, {4300, 54, 35}, {4750, 59, 8}, {4800, 60, 0} };
        for (int[] step : steps) {
            fill(scene, TANK, step[0]);
            valve(scene, nbt -> { nbt.putFloat("pv", step[1]);nbt.putFloat("svShown", 60);nbt.putFloat("opening", step[2] / 100f);nbt.putString("status", step[2] > 10 ? "ADJUSTING" : "STABLE"); });
            scene.idle(25);
        }
        say(scene, util, VALVE, PIPE, "throttle");
        scene.overlay().showControls(util.vector().topOf(VALVE), Pointing.DOWN, 100).withItem(AllItems.GOGGLES.asStack());
        say(scene, util, VALVE, PIPE, "goggles");
        click(scene, util, VALVE, new ItemStack(CEHeating.SMART_PIPE.asItem()));
        say(scene, util, VALVE, PIPE, "follow");
        scene.world().destroyBlock(TANK);
        valve(scene, nbt -> { nbt.putFloat("opening", 0);nbt.putString("status", "LINK_BROKEN"); });
        say(scene, util, VALVE, PIPE, "failsafe");
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    public static void equalise(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "smart_control_pressure", PRESSURE);
        scene.world().hideSection(util.select().position(PUMP), Direction.UP);
        gas(scene, SOURCE, 64000);
        gas(scene, TANK, 8000);
        scene.idle(10);
        say(scene, util, SOURCE, PRESSURE, "high");
        say(scene, util, TANK, PRESSURE, "low");
        pair(scene);
        say(scene, util, VALVE, PRESSURE, "open");
        for (int[] step : new int[][] { {52000, 20000}, {43000, 29000}, {38000, 34000}, {36000, 36000} }) {
            gas(scene, SOURCE, step[0]);
            gas(scene, TANK, step[1]);
            scene.idle(25);
        }
        say(scene, util, VALVE, PRESSURE, "equal");
        valve(scene, nbt -> nbt.putFloat("opening", 0));
        say(scene, util, VALVE, PRESSURE, "closed");
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    public static void panel(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "instrument_panel", PANEL);
        fill(scene, SOURCE, 8000);
        fill(scene, TANK, 1500);
        var board = util.select().position(RIGHT);
        var first = util.select().position(LEFT);
        scene.world().hideSection(board, Direction.UP);
        scene.world().hideSection(first, Direction.UP);
        scene.idle(5);
        var item = new ItemStack(CEHeating.INSTRUMENT_PANEL.asItem());
        say(scene, util, VALVE, PANEL, "pair");
        click(scene, util, VALVE, item);
        pair(scene);
        click(scene, util, TANK, item);
        outline(scene, TANK);
        say(scene, util, LEFT, PANEL, "place");
        scene.world().showSection(first, Direction.DOWN);
        valve(scene, nbt -> { nbt.put("targetMultiblockMasterPos", NbtUtils.writeBlockPos(TANK));nbt.put("linkedPanelPos", NbtUtils.writeBlockPos(LEFT)); });
        panel(scene, nbt -> { nbt.put("targetMultiblockMasterPos", NbtUtils.writeBlockPos(TANK));nbt.put("linkedValvePos", NbtUtils.writeBlockPos(VALVE)); });
        gauge(scene, 0, 19, 50, 0.9f, "ADJUSTING", true, 50);
        say(scene, util, LEFT, PANEL, "needles");
        dial(scene, util, LEFT, 0.3, true, ItemStack.EMPTY);
        gauge(scene, 0, 20, 80, 1f, "ADJUSTING", true, 50);
        say(scene, util, LEFT, PANEL, "scroll");
        float[] pv = {20, 50, 20, 30, 0.5f};
        int[] sv = {50, 50, 25, 25, 1};
        for (int step = 1; step < 5; step++) {
            dial(scene, util, LEFT, 0.3, false, AllItems.WRENCH.asStack());
            gauge(scene, step, pv[step], sv[step], 0.5f, "STABLE", true, 50);
            scene.idle(25);
        }
        say(scene, util, LEFT, PANEL, "mode");
        dial(scene, util, LEFT, 0.3, false, AllItems.WRENCH.asStack());
        gauge(scene, 0, 20, 50, 0.4f, "STABLE", true, 40);
        dial(scene, util, LEFT, 0, false, ItemStack.EMPTY);
        gauge(scene, 0, 20, 50, 0.4f, "STABLE", false, 40);
        say(scene, util, LEFT, PANEL, "manual");
        dial(scene, util, LEFT, 0, false, ItemStack.EMPTY);
        gauge(scene, 0, 49, 50, 0.1f, "STABLE", true, 50);
        say(scene, util, LEFT, PANEL, "relink");
        gauge(scene, 0, 30, 50, 1f, "ADJUSTING", true, 50);
        scene.idle(30);
        gauge(scene, 0, 95, 50, 0f, "ALARM", true, 50);
        scene.world().modifyBlock(LAMP, state -> state.setValue(RedstoneLampBlock.LIT, true), false);
        say(scene, util, LEFT, PANEL, "lamp");
        say(scene, util, LAMP, PANEL, "redstone");
        scene.world().modifyBlock(LEFT, state -> state.setValue(InstrumentPanelBlock.RIGHT, true), false);
        scene.world().showSection(board, Direction.DOWN);
        say(scene, util, RIGHT, PANEL, "board");
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    /** Instrument links; the scene sets their saved data directly, as a Ponder world runs no server tick to link them. */
    public static void instrumentLink(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "instrument_link", FIELD);
        var tank = new BlockPos(2, 1, 3);
        var onTank = new BlockPos(2, 1, 4);
        var onValve = new BlockPos(4, 1, 4);
        var onStone = new BlockPos(5, 1, 2);
        var first = new ItemStack(Items.COPPER_INGOT);
        var last = new ItemStack(Items.IRON_INGOT);
        fill(scene, tank, 1500);
        scene.world().hideSection(sel(onTank), Direction.UP);
        scene.world().hideSection(sel(onValve), Direction.UP);
        scene.world().hideSection(sel(onStone), Direction.UP);
        scene.idle(5);
        say(scene, util, tank, FIELD, "place");
        scene.idle(40);
        scene.world().showSection(sel(onTank), Direction.DOWN);
        scene.idle(30);
        say(scene, util, onTank, FIELD, "frequency");
        slots(scene, util, onTank, first, last);
        link(scene, onTank, "TK-101", tank);
        scene.idle(20);
        say(scene, util, onTank, FIELD, "master");
        outline(scene, tank);
        scene.idle(50);
        say(scene, util, onValve, FIELD, "second");
        scene.world().showSection(sel(onValve), Direction.DOWN);
        scene.idle(25);
        slots(scene, util, onValve, first, last);
        link(scene, onValve, "CV-101", new BlockPos(4, 1, 3));
        scene.idle(30);
        say(scene, util, onValve, FIELD, "goggles");
        scene.overlay().showControls(util.vector().topOf(onValve), Pointing.DOWN, 50).rightClick().withItem(AllItems.GOGGLES.asStack());
        scene.idle(60);
        say(scene, util, onStone, FIELD, "unlinked");
        scene.world().showSection(sel(onStone), Direction.DOWN);
        scene.idle(60);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    /** Right-clicks the two frequency slots on the front of a link with an item each, as with a redstone link. */
    private static void slots(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos link, ItemStack first, ItemStack last) {
        var front = util.vector().blockSurface(link, Direction.SOUTH);
        scene.overlay().showControls(front.add(-.2, .15, 0), Pointing.RIGHT, 25).rightClick().withItem(first);
        scene.idle(30);
        scene.overlay().showControls(front.add(.2, .15, 0), Pointing.LEFT, 25).rightClick().withItem(last);
        scene.idle(30);
        // LinkBehaviour.setFrequency joins the redstone link network of the Ponder level, which has none; reading the saved frequency does not.
        scene.world().modifyBlockEntityNBT(sel(link), InstrumentLinkBlockEntity.class, nbt -> {
            var registries = Minecraft.getInstance().level.registryAccess();
            nbt.put("FrequencyFirst", first.saveOptional(registries));
            nbt.put("FrequencyLast", last.saveOptional(registries));
        });
    }

    /** Lets the link read its device: lamp on, tag and network name as the server tick would resolve them. */
    private static void link(CreateSceneBuilder scene, BlockPos at, String tag, BlockPos device) {
        scene.world().modifyBlock(at, state -> state.setValue(InstrumentLinkBlock.LINKED, true), false);
        transmitter(scene, at, tag, device);
    }

    public static void dcsTerminal(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "dcs_terminal", TERMINAL);
        var tank = new BlockPos(2, 1, 3);
        var transmitter = new BlockPos(2, 1, 4);
        var terminal = new BlockPos(5, 1, 3);
        var item = new ItemStack(CEHeating.DCS_TERMINAL.asItem());
        fill(scene, tank, 1500);
        transmitter(scene, transmitter, "TK-101", tank);
        scene.world().hideSection(sel(terminal), Direction.UP);
        scene.idle(5);
        say(scene, util, terminal, TERMINAL, "place");
        slot(scene, terminal, 2, "", .0f);
        scene.world().showSection(sel(terminal), Direction.DOWN);
        scene.idle(30);
        say(scene, util, transmitter, TERMINAL, "copy");
        scene.overlay().showControls(util.vector().topOf(transmitter), Pointing.DOWN, 50).rightClick().withItem(item);
        scene.idle(60);
        say(scene, util, terminal, TERMINAL, "slots");
        for (int i : new int[] {3, 0, 1}) {
            scene.overlay().showControls(util.vector().centerOf(terminal), Pointing.RIGHT, 20).rightClick().withItem(item);
            slot(scene, terminal, i, "", .0f);
            scene.idle(25);
        }
        say(scene, util, terminal, TERMINAL, "open");
        scene.overlay().showControls(util.vector().centerOf(terminal), Pointing.RIGHT, 50).rightClick();
        scene.idle(60);
        say(scene, util, terminal, TERMINAL, "commands");
        scene.idle(60);
        say(scene, util, terminal, TERMINAL, "interlock");
        scene.idle(60);
        slot(scene, terminal, 0, "TK-101", .6f);
        slot(scene, terminal, 1, "CV-101", .5f);
        say(scene, util, terminal, TERMINAL, "face");
        outline(scene, terminal);
        scene.idle(50);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    /** Fills a terminal slot with the demo network; the face shows {@code tag} with a bar, or the network name while the tag is empty. */
    private static void slot(CreateSceneBuilder scene, BlockPos terminal, int index, String tag, float bar) {
        scene.world().modifyBlockEntityNBT(sel(terminal), DcsTerminalBlockEntity.class, nbt -> {
            var slot = new CompoundTag();
            slot.putUUID("network", NETWORK);
            if (!tag.isEmpty()) slot.putString("nodeTag", tag);
            slot.putString("name", "PLANT-1");slot.putString("label", tag);slot.putInt("nodes", 2);slot.putFloat("bar", tag.isEmpty() ? Float.NaN : bar);
            nbt.put("slot" + index, slot);
        });
    }

    private static void transmitter(CreateSceneBuilder scene, BlockPos at, String tag, BlockPos device) {
        scene.world().modifyBlockEntityNBT(sel(at), InstrumentLinkBlockEntity.class, nbt -> {
            nbt.putUUID("network", NETWORK);
            nbt.put("device", NbtUtils.writeBlockPos(device));
            nbt.putString("type", tag.startsWith("TK") ? "TANK" : "CONTROL_VALVE");
            nbt.putString("tag", tag);
            nbt.putString("networkName", "PLANT-1");
        });
    }

    private static CreateSceneBuilder start(SceneBuilder builder, SceneBuildingUtil util, String id, String lang) {
        current = util;
        var scene = new CreateSceneBuilder(builder);
        scene.title(id, PonderText.title(lang + "title", id));
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.8f);
        PonderText.startYaw(scene, -35);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 3, 6), Direction.DOWN);
        scene.idle(15);
        return scene;
    }

    private static void say(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, String lang, String key) { PonderText.caption(scene, util.vector().centerOf(pos), lang + key, 110); }
    /** A right-click with the item in hand. */
    private static void click(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, ItemStack item) {
        scene.overlay().showControls(util.vector().topOf(pos), Pointing.DOWN, 40).rightClick().withItem(item);
        scene.idle(45);
    }
    private static void dial(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos at, double dx, boolean scroll, ItemStack item) {
        var click = scene.overlay().showControls(util.vector().centerOf(at).add(dx, 0.1, 0.5), Pointing.DOWN, 25);
        if (scroll) click.scroll(); else click.rightClick();
        if (!item.isEmpty()) click.withItem(item);
        scene.idle(25);
    }
    private static void pair(CreateSceneBuilder scene) { scene.overlay().chaseBoundingBoxOutline(PonderPalette.INPUT, "valve", new AABB(VALVE).deflate(.05), 90); }
    private static void outline(CreateSceneBuilder scene, BlockPos pos) { scene.overlay().chaseBoundingBoxOutline(PonderPalette.GREEN, "machine", new AABB(pos), 60); }
    private static void fill(CreateSceneBuilder scene, BlockPos pos, int amount) {
        scene.world().modifyBlockEntity(pos, FluidTankBlockEntity.class, be -> be.getTankInventory().setFluid(amount == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, amount)));
    }
    private static void gas(CreateSceneBuilder scene, BlockPos pos, int amount) {
        scene.world().modifyBlockEntity(pos, FluidTankBlockEntity.class, be -> be.getTankInventory().setFluid(new FluidStack(CEFluids.NITROGEN_GAS.get(), amount)));
    }
    private static net.createmod.ponder.api.scene.Selection sel(BlockPos pos) { return current.select().position(pos); }
    private static void valve(CreateSceneBuilder scene, java.util.function.Consumer<CompoundTag> edit) {
        scene.world().modifyBlockEntityNBT(sel(VALVE), SmartControlPipeBlockEntity.class, edit);
    }
    private static void panel(CreateSceneBuilder scene, java.util.function.Consumer<CompoundTag> edit) {
        scene.world().modifyBlockEntityNBT(sel(LEFT), InstrumentPanelBlockEntity.class, edit);
    }
    /** Mode wheel step 0..4 = LEVEL, RATIO, TEMP cooling, TEMP heating, PRESS; the valve only knows LEVEL and RATIO, so it keeps LEVEL. */
    private static void gauge(CreateSceneBuilder scene, int mode, float pv, int sv, float opening, String status, boolean auto, int manual) {
        panel(scene, nbt -> {
            nbt.putString("mode", new String[] {"LEVEL", "RATIO", "TEMP", "TEMP", "PRESS"}[mode]);
            nbt.putString("action", new String[] {"AUTO", "AUTO", "DIRECT", "REVERSE", "AUTO"}[mode]);
            var all = new int[] {50, 50, 25, 1};
            all[new int[] {0, 1, 2, 2, 3}[mode]] = sv;
            nbt.putIntArray("sv", all);
            nbt.putFloat("pv", pv);nbt.putFloat("opening", opening);nbt.putString("status", status);nbt.putBoolean("auto", auto);nbt.putInt("manualOpening", manual);
        });
        valve(scene, nbt -> { nbt.putFloat("pv", pv);nbt.putFloat("svShown", sv);nbt.putInt("sv", sv);nbt.putFloat("opening", opening);nbt.putString("status", status); });
    }
}
