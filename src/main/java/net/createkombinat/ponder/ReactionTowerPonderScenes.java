package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.registry.CEItems;
import net.createkombinat.thermal.FluidForm;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CEReactor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.material.Fluid;

/** A four-layer reaction tower: with a built-in tray, catalyst and gauges per layer, loaded through its roof hatch. */
public final class ReactionTowerPonderScenes {
    private static final String LANG = "ponder.create_kombinat.reaction_tower.";
    private static final String SYNTHESIS = "ponder.create_kombinat.synthetic_reactions.";
    private static final String MATERIALS = "ponder.create_kombinat.downstream_materials.";
    private static final int LAYERS = 4;

    private ReactionTowerPonderScenes() { }

    public static void tower(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("reaction_tower", PonderText.title(LANG + "title", "Reaction tower"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.60f);
        PonderText.startYaw(scene, 165);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1);
        form(scene, util);

        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        caption(scene, util, top, "layers");

        hatch(scene, util, centre, top, true);
        caption(scene, util, top, "hatch");

        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 50).rightClick().withItem(CEItems.IRON_CATALYST.get().getDefaultInstance());
        caption(scene, util, top, "catalyst");
        hatch(scene, util, centre, top, false);

        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        PonderText.arrow(scene, util.vector().centerOf(0, 2, 4), util.vector().centerOf(3, 2, 4), net.createmod.ponder.api.PonderPalette.INPUT);
        caption(scene, util, util.grid().at(2, 2, 4), "feed");
        caption(scene, util, util.grid().at(2, 2, 4), "mixture");
        PonderText.build(scene, util, 6, 1, 4, 8, 2, 4, Direction.WEST);
        PonderText.arrow(scene, util.vector().centerOf(5, 2, 4), util.vector().centerOf(8, 2, 4), net.createmod.ponder.api.PonderPalette.OUTPUT);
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
        scene.idle(16);scene.markAsFinished();
    }

    public static void synthesis(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("synthetic_reactions", PonderText.title(SYNTHESIS + "title", "From syngas to synthetic crude"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.60f);
        PonderText.startYaw(scene, 165);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1);
        form(scene, util);
        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        PonderText.arrow(scene, util.vector().centerOf(0, 2, 4), util.vector().centerOf(3, 2, 4), net.createmod.ponder.api.PonderPalette.INPUT);
        PonderText.build(scene, util, 6, 1, 4, 8, 2, 4, Direction.WEST);
        PonderText.arrow(scene, util.vector().centerOf(5, 2, 4), util.vector().centerOf(8, 2, 4), net.createmod.ponder.api.PonderPalette.OUTPUT);
        scene.world().showSection(util.select().position(3, 1, 3), Direction.UP);
        PonderText.caption(scene, util.vector().centerOf(centre), SYNTHESIS + "separate", 115);
        showCore(scene, util, centre, top, CEItems.SHIFT_CATALYST_CORE.toStack(), SYNTHESIS + "shift", true);
        PonderText.caption(scene, util.vector().centerOf(centre.west(2)), SYNTHESIS + "compress", 120);
        showCore(scene, util, centre, top, CEItems.IRON_FT_CATALYST_CORE.toStack(), SYNTHESIS + "ft", false);
        showCore(scene, util, centre, top, CEItems.COBALT_FT_CATALYST_CORE.toStack(), SYNTHESIS + "cobalt", false);
        showCore(scene, util, centre, top, CEItems.ZSM5_CATALYST_CORE.toStack(), SYNTHESIS + "btx", false);
        scene.idle(16);scene.markAsFinished();
    }

    public static void materials(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("downstream_materials", PonderText.title(MATERIALS + "title", "Downstream materials"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.60f);
        PonderText.startYaw(scene, 165);
        scene.showBasePlate();
        BlockPos centre = util.grid().at(4, 2, 4), top = centre.above(LAYERS - 1);
        form(scene, util);
        PonderText.build(scene, util, 3, 2, 3, 5, 5, 5, Direction.DOWN);
        PonderText.build(scene, util, 0, 1, 4, 2, 2, 4, Direction.EAST);
        PonderText.arrow(scene, util.vector().centerOf(0, 2, 4), util.vector().centerOf(3, 2, 4), net.createmod.ponder.api.PonderPalette.INPUT);
        PonderText.build(scene, util, 6, 1, 4, 8, 2, 4, Direction.WEST);
        PonderText.arrow(scene, util.vector().centerOf(5, 2, 4), util.vector().centerOf(8, 2, 4), net.createmod.ponder.api.PonderPalette.OUTPUT);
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
        scene.idle(16);scene.markAsFinished();
    }

    private static void showCore(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos owner, BlockPos top,
            net.minecraft.world.item.ItemStack stack, String key, boolean first) {
        hatch(scene, util, owner, top, true);
        if (!first) {
            scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 26)
                .rightClick().withItem(AllItems.WRENCH.asStack());
            scene.idle(16);
        }
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 80).rightClick().withItem(stack);
        scene.world().modifyBlockEntity(owner, ReactionTowerBlockEntity.class, be -> {
            var lookup = be.getLevel().registryAccess();
            var data = be.saveWithoutMetadata(lookup);
            data.put("Catalyst", stack.save(lookup));
            be.loadWithComponents(data, lookup);
        });
        hatch(scene, util, owner, top, false);
        PonderText.caption(scene, util.vector().topOf(top), key, 130);
    }


    private static void hatch(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos owner, BlockPos top, boolean open) {
        if (open) wheel(scene, util, owner, top, false);
        scene.overlay().showControls(util.vector().topOf(top).add(.46, 0, .46), Pointing.DOWN, 20).rightClick();
        scene.world().modifyBlockEntityNBT(util.select().position(owner), ReactionTowerBlockEntity.class, tag -> tag.putBoolean("HatchOpen", open));
        scene.idle(20);
        if (!open) wheel(scene, util, owner, top, true);
    }

    private static void wheel(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos owner, BlockPos top, boolean tighten) {
        var control = scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 32).rightClick();
        if (tighten) control.whileSneaking();
        for (int i = 1; i <= ReactionTowerBlockEntity.UNLOCKED; i++) {
            int turns = tighten ? ReactionTowerBlockEntity.UNLOCKED - i : i;
            scene.world().modifyBlockEntityNBT(util.select().position(owner), ReactionTowerBlockEntity.class, tag -> tag.putInt("HatchHalfTurns", turns));
            scene.idle(4);
        }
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
        var mixture = net.createkombinat.mixture.MixtureHelper.createStack(new net.createkombinat.mixture.MixtureContents(java.util.Map.of(
            ids.getKey(net.createkombinat.registry.CEFluids.NITROGEN_GAS.get()), amount / 4, ids.getKey(net.createkombinat.registry.CEFluids.HYDROGEN_GAS.get()), amount - amount / 4)), false);
        return (CompoundTag) net.neoforged.neoforge.fluids.FluidStack.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, net.createkombinat.thermal.FluidState.with(mixture, 300, 8e5)).getOrThrow();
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
            if (x == 1 ^ z == 1) scene.world().modifyBlock(part, state -> state.setValue(net.createkombinat.block.ReactionTowerBlock.WINDOW, true), false);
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
