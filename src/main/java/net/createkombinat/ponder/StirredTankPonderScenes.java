package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.createkombinat.block.StirredTankBlock;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.registry.CEReactor;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** Storage, piping and hatch operation for stirred tanks, and the separate stirred tank assembly. */
public final class StirredTankPonderScenes {
    private static final String LANG = "ponder.create_kombinat.stirred_tank_vessel.";
    private static final String COMPACT_LANG = "ponder.create_kombinat.stirred_tank_vessel_2x2.";
    private static final String INTERNAL_LANG = "ponder.create_kombinat.vessel_internals.";
    private static final String REACTION_LANG = "ponder.create_kombinat.continuous_reactions.";

    private StirredTankPonderScenes() { }

    public static void sulfur(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("stirred_tank_sulfur", PonderText.title(LANG + "sulfur_title", "Sulfur dioxide in a stainless-steel tank"));
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        var tank = new BlockPos(3, 2, 3);
        var heat = com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL;
        scene.world().setBlock(tank, CETransport.STIRRED_TANK.get().defaultBlockState(), false);
        scene.world().setBlock(tank.below(), com.simibubi.create.AllBlocks.BLAZE_BURNER.getDefaultState().setValue(heat,
            com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING), false);
        scene.world().setBlock(tank.above(), CETransport.STAINLESS_PIPE.get().defaultBlockState()
            .setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.UP,true).setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.DOWN,true),false);
        scene.world().setBlock(tank.east(), CETransport.STAINLESS_PIPE.get().defaultBlockState()
            .setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.EAST,true).setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.WEST,true),false);
        scene.world().setBlock(tank.west(), com.simibubi.create.AllBlocks.ANDESITE_FUNNEL.getDefaultState()
            .setValue(com.simibubi.create.content.logistics.funnel.FunnelBlock.FACING, Direction.WEST)
            .setValue(com.simibubi.create.content.logistics.funnel.FunnelBlock.EXTRACTING, false),false);
        scene.world().showSection(util.select().fromTo(3, 1, 3, 3, 3, 3), Direction.DOWN);
        scene.world().showSection(util.select().position(tank.west()), Direction.EAST);
        scene.overlay().showControls(util.vector().centerOf(tank.west()), Pointing.RIGHT, 100).withItem(net.createkombinat.registry.CEItems.SULFUR_DUST.toStack());
        scene.overlay().showControls(util.vector().centerOf(tank.above()), Pointing.DOWN, 100).withItem(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.createkombinat.CreateKombinat.location("air_gas_bucket"))));
        text(scene,util,tank,120,"sulfur_feed");
        scene.world().showSection(util.select().position(tank.east()), Direction.WEST);
        scene.overlay().showControls(util.vector().centerOf(tank.east()), Pointing.LEFT, 100).withItem(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.createkombinat.CreateKombinat.location("sulfur_dioxide_bucket"))));
        text(scene,util,tank.below(),120,"sulfur_heat");
        scene.idle(16);scene.markAsFinished();
    }

    public static void vessel(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("stirred_tank_vessel", PonderText.title(LANG + "title", "Stirred tank"));
        scene.configureBasePlate(1, 0, 5);
        scene.scaleSceneView(.76f);
        PonderText.startYaw(scene, -150);
        scene.showBasePlate();
        // Create joins the cells on placement; the drawn vessel is given the controller data that joining would write.
        BlockPos controller = util.grid().at(1, 1, 1);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            BlockPos part = controller.offset(x, 0, z);
            scene.world().modifyBlockEntityNBT(util.select().position(part), StirredTankBlockEntity.class, tag -> {
                if (part.equals(controller)) { tag.remove("Controller");tag.putInt("Size", 3);tag.putInt("Height", 1); }
                else tag.put("Controller", NbtUtils.writeBlockPos(controller));
            });
        }
        var vessel = util.select().fromTo(1, 1, 1, 3, 1, 3);
        var topPipe = util.select().fromTo(1, 2, 1, 1, 3, 1);
        var sidePipe = util.select().fromTo(4, 1, 1, 5, 1, 1);
        BlockPos top = util.grid().at(2, 1, 2);
        scene.idle(10);

        scene.world().showSection(vessel, Direction.DOWN);
        text(scene, util, top, 130, "place");
        scene.overlay().showControls(util.vector().blockSurface(controller,Direction.NORTH),Pointing.RIGHT,35).rightClick().withItem(AllItems.WRENCH.asStack());
        scene.idle(7);
        inspectionWindows(scene,controller,3,1);
        text(scene,util,controller,110,"window");

        scene.world().showSection(sidePipe, Direction.WEST);
        scene.world().setKineticSpeed(sidePipe, 48);
        PonderText.arrow(scene, util.vector().centerOf(5, 1, 1), util.vector().centerOf(3, 1, 1), net.createmod.ponder.api.PonderPalette.INPUT);
        for (int i = 0; i < 10; i++) {
            scene.world().modifyBlockEntity(controller, StirredTankBlockEntity.class,
                be -> be.getTankInventory().fill(new FluidStack(Fluids.WATER, 2000), FluidAction.EXECUTE));
            scene.idle(4);
        }
        scene.world().showSection(topPipe, Direction.DOWN);
        text(scene, util, util.grid().at(1, 2, 1), 110, "pipes");

        lid(scene, util, vessel, top, true);
        text(scene, util, top, 120, "open");
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 60).withItem(CETransport.STIRRED_TANK.get().asItem().getDefaultInstance());
        text(scene, util, top, 140, "internals");

        lid(scene, util, vessel, top, false);
        scene.idle(20);
        text(scene, util, top, 120, "blowout");
        lid(scene, util, vessel, top, true);
        scene.effects().emitParticles(new Vec3(2.5, 2, 2.5), scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, .25, 0)), 6, 20);
        scene.idle(100);

        lid(scene, util, vessel, top, false);
        scene.idle(20);
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 80).withItem(AllItems.GOGGLES.asStack());
        text(scene, util, top, 100, "goggles");
        scene.idle(16);scene.markAsFinished();
    }

    /** A hot gas mixture reacts continuously inside the vessel; the vessel shows no reaction machinery of its own. */
    public static void reactions(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("continuous_reactions", PonderText.title(REACTION_LANG + "title", "Heated gas mixtures react"));
        scene.configureBasePlate(1, 0, 5);
        scene.scaleSceneView(.76f);
        PonderText.startYaw(scene, -150);
        scene.showBasePlate();
        BlockPos controller = util.grid().at(1, 1, 1);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            BlockPos part = controller.offset(x, 0, z);
            scene.world().modifyBlockEntityNBT(util.select().position(part), StirredTankBlockEntity.class, tag -> {
                if (part.equals(controller)) { tag.remove("Controller");tag.putInt("Size", 3);tag.putInt("Height", 1); }
                else tag.put("Controller", NbtUtils.writeBlockPos(controller));
            });
        }
        BlockPos top = util.grid().at(2, 1, 2);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 3, 1, 3), Direction.DOWN);
        reactionText(scene, util, top, 110, "cold");
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 80).withItem(AllItems.GOGGLES.asStack());
        reactionText(scene, util, top, 110, "hot");
        scene.effects().emitParticles(new Vec3(2.5, 2, 2.5), scene.effects().simpleParticleEmitter(ParticleTypes.SMOKE, new Vec3(0, .1, 0)), 6, 40);
        reactionText(scene, util, top, 120, "heat");
        reactionText(scene, util, top, 110, "data");
        scene.idle(16);scene.markAsFinished();
    }

    public static void compactVessel(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("stirred_tank_vessel_2x2", PonderText.title(COMPACT_LANG + "title", "Stacking a storage-only 2x2 vessel"));
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        BlockPos controller = util.grid().at(1, 1, 1), top = controller.above();
        Selection lower = util.select().fromTo(1, 1, 1, 2, 1, 2), upper = util.select().fromTo(1, 2, 1, 2, 2, 2);
        Selection all = util.select().fromTo(1, 1, 1, 2, 2, 2);
        scene.world().modifyBlockEntityNBT(util.select().position(controller), StirredTankBlockEntity.class, tag -> tag.putInt("Height", 1));
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            var hatch = StirredTankBlock.Hatch.quarter(z == 0 ? Direction.SOUTH : Direction.NORTH, x == 0 ? Direction.EAST : Direction.WEST);
            scene.world().modifyBlocks(util.select().position(controller.offset(x, 0, z)), state -> state.setValue(StirredTankBlock.HATCH, hatch), false);
        }
        scene.world().showSection(lower, Direction.DOWN);
        compactText(scene, util, controller, 100, "base");

        scene.overlay().showControls(util.vector().topOf(controller), Pointing.DOWN, 45).rightClick()
            .withItem(CETransport.STIRRED_TANK.get().asItem().getDefaultInstance());
        scene.idle(15);
        scene.world().modifyBlockEntityNBT(util.select().position(controller), StirredTankBlockEntity.class, tag -> tag.putInt("Height", 2));
        scene.world().modifyBlocks(lower, state -> state.setValue(StirredTankBlock.HATCH, StirredTankBlock.Hatch.NONE), false);
        scene.world().showSection(upper, Direction.DOWN);
        compactText(scene, util, top, 130, "stack");
        scene.overlay().showControls(util.vector().blockSurface(controller,Direction.NORTH),Pointing.RIGHT,35).rightClick().withItem(AllItems.WRENCH.asStack());
        scene.idle(7);
        inspectionWindows(scene,controller,2,2);
        compactText(scene,util,controller,110,"window");

        lid(scene, util, all, top, true);
        compactText(scene, util, top, 100, "hatch");
        compactText(scene, util, controller, 100, "internals");
        lid(scene, util, all, top, false);
        compactText(scene, util, top, 100, "top");
        scene.idle(16);scene.markAsFinished();
    }

    /** Fitting the roof-mounted drive and inspecting the open bore. */
    public static void internals(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("vessel_internals", PonderText.title(INTERNAL_LANG + "title", "Stirred tank"));
        scene.configureBasePlate(2, 2, 5);
        scene.scaleSceneView(.70f);
        scene.showBasePlate();
        BlockPos stirrer = util.grid().at(4, 4, 4), cog = stirrer.north(), top = stirrer.below();
        var origin = util.grid().at(3, 2, 3);
        Selection drive = util.select().position(stirrer).add(util.select().position(cog)).add(util.select().position(cog.above()));
        Selection vessel = util.select().fromTo(3, 2, 3, 5, 3, 5);
        var controller = util.select().position(origin);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(3, 1, 3, 5, 1, 5), Direction.UP);
        scene.world().showSection(vessel, Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(drive, Direction.DOWN);
        scene.overlay().showOutline(net.createmod.ponder.api.PonderPalette.GREEN, "stirrer", util.select().position(stirrer), 140);
        PonderText.caption(scene, util.vector().centerOf(stirrer), INTERNAL_LANG + "install", 140);
        inspectionWindows(scene, origin, 3, 2);
        scene.rotateCameraY(180);
        PonderText.caption(scene, util.vector().topOf(top.east()), INTERNAL_LANG + "impeller", 160);
        scene.rotateCameraY(-180);
        scene.world().setKineticSpeed(util.select().position(stirrer).add(util.select().position(top)), 64);
        scene.world().setKineticSpeed(util.select().position(cog).add(util.select().position(cog.above())), -64);
        PonderText.caption(scene, util.vector().blockSurface(cog, Direction.NORTH), INTERNAL_LANG + "operate", 160);
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 80).withItem(AllItems.GOGGLES.asStack());
        scene.idle(100);
        scene.markAsFinished();
    }

    private static void inspectionWindows(CreateSceneBuilder scene,BlockPos origin,int width,int height) {
        for(int x=0;x<width;x++)for(int y=0;y<height;y++)for(int z=0;z<width;z++)
            scene.world().modifyBlockEntity(origin.offset(x,y,z),StirredTankBlockEntity.class,be->{
                var lookup=be.getLevel().registryAccess();var tag=be.writeClient(new CompoundTag(),lookup);tag.putBoolean("Windows",true);be.readClient(tag,lookup);
            });
        scene.addInstruction(s->s.forEach(net.createmod.ponder.api.element.WorldSectionElement.class,net.createmod.ponder.api.element.WorldSectionElement::queueRedraw));
    }

    /** An empty hand swings the hatch; the pipe beside it on the top stays connected. */
    private static void lid(CreateSceneBuilder scene, SceneBuildingUtil util, Selection vessel, BlockPos top, boolean open) {
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 30).rightClick();
        scene.idle(7);
        scene.world().modifyBlocks(vessel, state -> state.setValue(StirredTankBlock.OPEN, open), false);
    }

    private static void text(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), LANG + key, ticks);
    }

    private static void reactionText(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), REACTION_LANG + key, ticks);
    }

    private static void compactText(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), COMPACT_LANG + key, ticks);
    }
}
