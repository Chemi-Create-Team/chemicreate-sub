package net.createplant.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createplant.block.entity.ReactionTowerBlockEntity;
import net.createplant.registry.CEItems;
import net.createplant.thermal.FluidForm;
import net.createplant.registry.CEProcessFluids;
import net.createplant.registry.CEReactor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.material.Fluid;

/** A four-layer reaction tower: with a tray, catalyst and gauges per layer, loaded through its roof hatch, as a reactor; with trays of solid feed; and without trays as a gas-liquid separator behind its sight glasses. */
public final class ReactionTowerPonderScenes {
    private static final String LANG = "ponder.create_kombinat.reaction_tower.", SEPARATOR = "ponder.create_kombinat.reaction_tower_separator.";
    private static final String SYNTHESIS = "ponder.create_kombinat.synthetic_reactions.";
    private static final String MATERIALS = "ponder.create_kombinat.downstream_materials.";
    private static final String TRAYS = "ponder.create_kombinat.reaction_tower_trays.";
    private static final int LAYERS = 4;

    private ReactionTowerPonderScenes() { }

    public static void tower(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("reaction_tower", PonderText.title(LANG + "title", "Reaction tower"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.65f);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1);
        form(scene, util);

        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        caption(scene, util, top, "layers");

        hatch(scene, util, centre, top, true);
        caption(scene, util, top, "hatch");

        for (int y = 0; y < LAYERS; y++) {
            scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 20).rightClick().withItem(CEReactor.TRAY.get().getDefaultInstance());
            scene.world().modifyBlockEntityNBT(util.select().position(centre.above(y)), ReactionTowerBlockEntity.class, tag -> tag.putBoolean("Basket", true));
            scene.idle(12);
        }
        caption(scene, util, top, "baskets");

        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 50).rightClick().withItem(CEItems.IRON_CATALYST.get().getDefaultInstance());
        caption(scene, util, top, "catalyst");
        hatch(scene, util, centre, top, false);

        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        caption(scene, util, util.grid().at(2, 2, 4), "feed");
        caption(scene, util, util.grid().at(2, 2, 4), "mixture");
        PonderText.build(scene, util, 6, 1, 4, 8, 2, 4, Direction.WEST);
        caption(scene, util, util.grid().at(6, 2, 4), "product");

        var burners = util.select().position(3, 1, 3).add(util.select().position(5, 1, 3)).add(util.select().position(3, 1, 5)).add(util.select().position(5, 1, 5));
        scene.world().showSection(burners, Direction.UP);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "burners", burners, 100);
        caption(scene, util, util.grid().at(3, 1, 3), "heat");

        // Readings of a fresh tower in the loop, then of the same tower with worn catalyst: the heat moves down from the upper layers.
        BlockPos gauges = util.grid().at(4, 4, 3);
        readings(scene, util, centre, 21, 384, 393, 422, 520);
        caption(scene, util, gauges, "gauges");
        readings(scene, util, centre, 21, 395, 407, 430, 470);
        caption(scene, util, gauges, "aging");

        hatch(scene, util, centre, top, true);
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 50).withItem(AllItems.WRENCH.asStack());
        caption(scene, util, top, "wear");
        hatch(scene, util, centre, top, false);

        BlockPos corner = util.grid().at(5, 5, 3);
        scene.overlay().showControls(util.vector().topOf(corner), Pointing.DOWN, 60).withItem(AllItems.GOGGLES.asStack());
        caption(scene, util, corner, "observe");
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    /** Trays without catalyst: solid feed through a funnel on the bottom layer's side lies on the trays, reacts with the gas over the burners' heat, and the product comes back out the side. */
    public static void trays(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("reaction_tower_trays", PonderText.title(TRAYS + "title", "Solid feed on the reaction tower's trays"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.65f);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1), side = util.grid().at(4, 2, 2);
        form(scene, util);
        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        for (int y = 0; y < LAYERS; y++) scene.world().modifyBlockEntityNBT(util.select().position(centre.above(y)), ReactionTowerBlockEntity.class, tag -> tag.putBoolean("Basket", true));
        caption(scene, util, TRAYS, top, "trays");
        scene.world().setBlock(side, com.simibubi.create.AllBlocks.ANDESITE_FUNNEL.getDefaultState()
            .setValue(com.simibubi.create.content.logistics.funnel.FunnelBlock.FACING, Direction.NORTH), false);
        scene.world().showSection(util.select().position(side), Direction.SOUTH);
        var feed = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(net.createplant.CreatePlant.location("yellowcake")), 16);
        scene.overlay().showControls(util.vector().topOf(side), Pointing.DOWN, 60).withItem(feed);
        load(scene, util, centre, 0, "TrayLoad", feed);
        load(scene, util, centre, 1, "TrayLoad", feed.copyWithCount(8));
        caption(scene, util, TRAYS, side, "feed");
        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        var burners = util.select().position(3, 1, 3).add(util.select().position(5, 1, 3)).add(util.select().position(3, 1, 5)).add(util.select().position(5, 1, 5));
        scene.world().showSection(burners, Direction.UP);
        caption(scene, util, TRAYS, util.grid().at(2, 2, 4), "gas");
        var made = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(net.createplant.CreatePlant.location("uranium_dioxide")), 4);
        load(scene, util, centre, 0, "TrayLoad", feed.copyWithCount(12));
        load(scene, util, centre, 0, "TrayMade", made);
        load(scene, util, centre, 1, "TrayLoad", feed.copyWithCount(4));
        load(scene, util, centre, 1, "TrayMade", made);
        caption(scene, util, TRAYS, centre, "react");
        scene.overlay().showControls(util.vector().topOf(side), Pointing.DOWN, 60).withItem(made);
        caption(scene, util, TRAYS, side, "products");
        caption(scene, util, TRAYS, top, "catalyst");
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    /** Lays a stack on, or as the products of, one layer's tray. */
    private static void load(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos centre, int layer, String key, net.minecraft.world.item.ItemStack stack) {
        var lookup = scene.world().getHolderLookupProvider();
        scene.world().modifyBlockEntityNBT(util.select().position(centre.above(layer)), ReactionTowerBlockEntity.class, tag -> tag.put(key, stack.save(lookup)));
        scene.idle(10);
    }

    public static void separator(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("reaction_tower_separator", PonderText.title(SEPARATOR + "title", "Reaction tower as a separator"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.65f);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1);
        form(scene, util);
        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        caption(scene, util, SEPARATOR, top, "mode");
        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        caption(scene, util, SEPARATOR, util.grid().at(2, 2, 4), "feed");
        // A separating tower holds a little liquid ammonia under the recycled feed gas.
        scene.world().modifyBlockEntityNBT(util.select().position(centre), ReactionTowerBlockEntity.class, tag -> {
            tag.put("TowerTank2", fluid(FluidForm.LIQUID_AMMONIA, 4000));
            tag.put("TowerTank3", nitrogenHydrogen(64000));
        });
        PonderText.build(scene, util, 6, 2, 4, 8, 2, 4, Direction.WEST);
        caption(scene, util, SEPARATOR, util.grid().at(6, 2, 4), "liquid");
        PonderText.build(scene, util, 6, 5, 4, 7, 5, 4, Direction.WEST);
        PonderText.build(scene, util, 8, 3, 4, 8, 5, 4, Direction.DOWN);
        caption(scene, util, SEPARATOR, util.grid().at(6, 5, 4), "gas");
        scene.overlay().showOutline(PonderPalette.OUTPUT, "window", util.select().position(4, 3, 3), 100);
        caption(scene, util, SEPARATOR, util.grid().at(4, 3, 3), "window");
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    public static void synthesis(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("synthetic_reactions", PonderText.title(SYNTHESIS + "title", "From syngas to synthetic crude"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.65f);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1);
        form(scene, util);
        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        PonderText.build(scene, util, 6, 1, 4, 8, 2, 4, Direction.WEST);
        scene.world().showSection(util.select().position(3, 1, 3), Direction.UP);
        PonderText.caption(scene, util.vector().centerOf(centre), SYNTHESIS + "separate", 115);
        showCore(scene, util, centre, top, CEItems.SHIFT_CATALYST_CORE.toStack(), SYNTHESIS + "shift", true);
        PonderText.caption(scene, util.vector().centerOf(centre.west(2)), SYNTHESIS + "compress", 120);
        showCore(scene, util, centre, top, CEItems.IRON_FT_CATALYST_CORE.toStack(), SYNTHESIS + "ft", false);
        showCore(scene, util, centre, top, CEItems.COBALT_FT_CATALYST_CORE.toStack(), SYNTHESIS + "cobalt", false);
        showCore(scene, util, centre, top, CEItems.ZSM5_CATALYST_CORE.toStack(), SYNTHESIS + "btx", false);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    public static void materials(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("downstream_materials", PonderText.title(MATERIALS + "title", "Downstream materials"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.65f);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1);
        form(scene, util);
        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        PonderText.build(scene, util, 6, 1, 4, 8, 2, 4, Direction.WEST);
        BlockPos burner = util.grid().at(3, 1, 3);
        scene.world().showSection(util.select().position(burner), Direction.UP);
        var heat = com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL;
        var hot = com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING;
        var warm = com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED;
        scene.world().modifyBlock(burner, state -> state.setValue(heat, hot), false);
        showCore(scene, util, centre, top, CEItems.PLATINUM_ZEOLITE_CORE.toStack(), MATERIALS + "recycle", true);
        PonderText.caption(scene, util.vector().centerOf(centre.east(2)), MATERIALS + "outlet", 120);
        scene.world().modifyBlock(burner, state -> state.setValue(heat, warm), false);
        showCore(scene, util, centre, top, CEItems.POLYMERIZATION_CATALYST.toStack(), MATERIALS + "polymer", false);
        showCore(scene, util, centre, top, CEItems.CUMENE_CATALYST_CORE.toStack(), MATERIALS + "phenolic", false);
        PonderText.caption(scene, util.vector().centerOf(centre.east(2)), MATERIALS + "rubber", 120);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    private static void showCore(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos owner, BlockPos top,
            net.minecraft.world.item.ItemStack stack, String key, boolean first) {
        hatch(scene, util, owner, top, true);
        if (first) {
            scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 32)
                .rightClick().withItem(CEReactor.TRAY.get().getDefaultInstance());
            scene.idle(15);
        } else {
            scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 26)
                .rightClick().withItem(AllItems.WRENCH.asStack());
            scene.idle(16);
        }
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 80).rightClick().withItem(stack);
        scene.world().modifyBlockEntity(owner, ReactionTowerBlockEntity.class, be -> {
            var lookup = be.getLevel().registryAccess();
            var data = be.saveWithoutMetadata(lookup);
            data.putBoolean("Basket", true);
            data.put("Catalyst", stack.save(lookup));
            be.loadWithComponents(data, lookup);
        });
        hatch(scene, util, owner, top, false);
        PonderText.caption(scene, util.vector().topOf(top), key, 130);
    }

    /** An empty hand on the roof swings the hatch open or shut. */
    private static void hatch(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos owner, BlockPos top, boolean open) {
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 20).rightClick();
        scene.world().modifyBlockEntityNBT(util.select().position(owner), ReactionTowerBlockEntity.class, tag -> tag.putBoolean("HatchOpen", open));
        scene.idle(20);
    }

    /** Sets the loop pressure and the temperature of each layer, from the bottom. */
    private static void readings(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos owner, float pressure, float... temperatures) {
        scene.world().modifyBlockEntityNBT(util.select().position(owner), ReactionTowerBlockEntity.class, tag -> {
            tag.putString("Front", "north");
            tag.putFloat("Pressure", pressure);
            for (int y = 0; y < temperatures.length; y++) tag.putFloat("Temperature" + y, temperatures[y]);
        });
    }

    /** A fluid stack as it is saved, for block entity data written without a registry lookup. */
    private static CompoundTag fluid(FluidForm form, int amount) {
        return (CompoundTag) net.neoforged.neoforge.fluids.FluidStack.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, form.stack(amount)).getOrThrow();
    }
    /** Nitrogen and hydrogen 1 : 3 as one compressed gas mixture, the recycle gas of the ammonia loop. */
    private static CompoundTag nitrogenHydrogen(int amount) {
        var ids = BuiltInRegistries.FLUID;
        var mixture = net.createplant.mixture.MixtureHelper.createStack(new net.createplant.mixture.MixtureContents(java.util.Map.of(
            ids.getKey(net.createplant.registry.CEFluids.NITROGEN_GAS.get()), amount / 4, ids.getKey(net.createplant.registry.CEFluids.HYDROGEN_GAS.get()), amount - amount / 4)), false);
        return (CompoundTag) net.neoforged.neoforge.fluids.FluidStack.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, net.createplant.thermal.FluidState.with(mixture, 300, 8e5)).getOrThrow();
    }
    private static CompoundTag fluid(Fluid fluid, int amount) {
        var tag = new CompoundTag();
        tag.putString("id", BuiltInRegistries.FLUID.getKey(fluid).toString());tag.putInt("amount", amount);
        return tag;
    }

    /** Gives the drawn tower the Create controller data that ties its blocks into one 3x3 tank. */
    private static void form(CreateSceneBuilder scene, SceneBuildingUtil util) {
        BlockPos controller = util.grid().at(3, 2, 3);
        for (int x = 0; x < 3; x++) for (int y = 0; y < LAYERS; y++) for (int z = 0; z < 3; z++) {
            BlockPos part = controller.offset(x, y, z);
            scene.world().modifyBlockEntityNBT(util.select().position(part), FluidTankBlockEntity.class, tag -> {
                if (part.equals(controller)) { tag.remove("Controller");tag.putInt("Size", 3);tag.putInt("Height", LAYERS); }
                else tag.put("Controller", NbtUtils.writeBlockPos(controller));
            });
            // A formed tower has a sight glass in the middle of each side.
            if (x == 1 ^ z == 1) scene.world().modifyBlock(part, state -> state.setValue(net.createplant.block.ReactionTowerBlock.WINDOW, true), false);
        }
        scene.idle(10);
    }

    private static void caption(CreateSceneBuilder scene, SceneBuildingUtil util, String lang, BlockPos target, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), lang + key, 140);
    }

    private static void caption(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos target, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), LANG + key, 140);
    }
}
