package net.createplant.ponder;

import net.createplant.thermal.FluidForm;
import net.createplant.thermal.FluidState;
import net.createplant.block.entity.RadiatorBlockEntity;
import net.createplant.client.OpenTowerRain;
import net.createplant.registry.CEPetroFluids;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.createplant.block.CoolerRadiatorBlock;
import net.createplant.block.CoolingFanShroudBlock;
import net.createplant.block.ThermalCasingBlock;
import net.createplant.cloud.GasCloud;
import net.createplant.registry.CEFluids;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Each catalogue entry has a distinct storyboard and a real model-scale structure. */
public final class PlantPonderScenes {
    private PlantPonderScenes() { }

    /** What an addon adds to one catalogue tutorial; a fresh instance is made for every scene. */
    public interface Extension {
        default boolean ownsReveal() { return false; }
        /** Builds the whole structure at once up front, as a tutorial without per-step reveals does. */
        default boolean buildsWhole() { return false; }
        /** Replaces the base structure before anything is shown; runs once at the start of the scene. */
        default void begin(CreateSceneBuilder scene, SceneBuildingUtil util, Selection factory) { }
        default void step(CreateSceneBuilder scene, SceneBuildingUtil util, PlantTutorialCatalog.Tutorial tutorial, PlantTutorialCatalog.Step step, BlockPos target, Selection factory) { }
        default BlockState placed(BlockState state) { return state; }
    }

    private static final java.util.Map<String, java.util.function.Supplier<Extension>> EXTENSIONS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void register(String tutorialId, java.util.function.Supplier<Extension> extension) { EXTENSIONS.put(tutorialId, extension); }

    public static void show(SceneBuilder builder, SceneBuildingUtil util, PlantTutorialCatalog.Tutorial tutorial) {
        if (tutorial.family() != null) {
            ManufacturingPonderScenes.show(builder, util, tutorial);
            return;
        }
        var scene = new CreateSceneBuilder(builder);
        scene.title("plant_" + tutorial.id(), PonderText.title(tutorial.translation("title"), tutorial.id()));
        int size=tutorial.size()==null ? 7 : tutorial.size();
        scene.configureBasePlate(0, 0, size);
        scene.scaleSceneView(tutorial.scale() == null ? .65f : tutorial.scale());
        scene.showBasePlate();
        if (tutorial.id().startsWith("tubular_boiler")) {
            int width=tutorial.id().endsWith("3x3") ? 3 : tutorial.id().endsWith("2x2") ? 2 : 1;
            BlockPos controller=new BlockPos(2,2,3);
            for (int x=0;x<3;x++) for (int y=0;y<width;y++) for (int z=0;z<width;z++) {
                BlockPos part=controller.offset(x,y,z);
                scene.world().modifyBlockEntityNBT(util.select().position(part),com.simibubi.create.content.fluids.tank.FluidTankBlockEntity.class,tag->{
                    tag.putInt("Size",width);tag.putInt("Height",3);
                    if (part.equals(controller)) tag.remove("Controller");
                    else tag.put("Controller",net.minecraft.nbt.NbtUtils.writeBlockPos(controller));
                });
            }
        }
        int height=tutorial.height()==null ? 7 : tutorial.height();
        var factory = util.select().fromTo(0, 1, 0, size-1, height-1, size-1);
        var extension = EXTENSIONS.containsKey(tutorial.id()) ? EXTENSIONS.get(tutorial.id()).get() : null;
        if (extension != null) extension.begin(scene, util, factory);
        if (tutorial.formed() != null) scene.world().modifyBlocks(factory, state -> extension == null ? placed(state) : extension.placed(placed(state)), false);
        if (extension != null && extension.buildsWhole() || tutorial.steps().stream().noneMatch(step -> step.reveal() != null)) {
            PonderText.build(scene, util, 0, 1, 0, size-1, height-1, size-1, Direction.DOWN);
        }
        scene.idle(15);
        for (var step : tutorial.steps()) {
            BlockPos target = new BlockPos(step.target()[0], step.target()[1], step.target()[2]);
            if (step.reveal() != null && (extension == null || !extension.ownsReveal())) {
                int[] box = step.reveal();
                PonderText.build(scene, util, box[0], box[1], box[2], box[3], box[4], box[5], Direction.DOWN);
                scene.idle(15);
            }
            if (step.replace() != null) {
                scene.world().setBlock(target, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(step.replace())).defaultBlockState(), false);
            }
            if (step.key().equals(tutorial.formed())) scene.world().restoreBlocks(factory);
            if (tutorial.id().startsWith("tubular_boiler") && step.key().equals("step_3")) {
                scene.world().modifyBlockEntityNBT(util.select().position(2, 2, 3), net.createplant.block.entity.HorizontalTankBlockEntity.class, tag -> {
                    tag.putBoolean("TubeMode", true);
                    tag.putInt("TubeGauge", 42);
                });
            }
            if (extension != null) extension.step(scene, util, tutorial, step, target, factory);
            if (tutorial.id().equals("process_gas_recovery")) steamRecovery(scene, util, step.key(), target);
            if (tutorial.id().equals("gas_pipes") && step.key().equals("step_5")) {
                scene.world().destroyBlock(target);
                scene.world().createEntity(world -> GasCloud.preview(world, target, FluidForm.STEAM.stack(1000)));
            }
            if (tutorial.id().equals("toxic_gas")) toxicGas(scene, step.key(), target);
            if (step.speed() != null) {
                scene.world().setKineticSpeed(factory, step.speed());
                scene.world().modifyBlockEntityNBT(factory, net.createplant.block.entity.LiddedVesselBlockEntity.class, tag -> tag.putFloat("InputSpeed", step.speed()));
            }
            if (tutorial.id().startsWith("module_cooling"))
                coolingTowerStep(scene, tutorial.id(), step.key());
            if (step.smoke() != null)
                scene.effects().emitParticles(Vec3.atBottomCenterOf(new BlockPos(step.smoke()[0], step.smoke()[1] + 1, step.smoke()[2])),
                    scene.effects().simpleParticleEmitter(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, new Vec3(0, .05, 0)), 1, 120);
            boolean last = step == tutorial.steps().getLast();
            var palette = last ? PonderPalette.OUTPUT : step.wrench() != null || step.use() != null ? PonderPalette.BLUE : PonderPalette.INPUT;
            scene.overlay().showOutline(palette, tutorial.id() + "_" + step.key(), util.select().position(target), 120);
            if (Boolean.TRUE.equals(step.wrench())) scene.overlay().showControls(util.vector().centerOf(target),net.createmod.catnip.math.Pointing.DOWN,100).rightClick().withItem(com.simibubi.create.AllItems.WRENCH.asStack());
            if (step.use() != null)
                scene.overlay().showControls(util.vector().centerOf(target), net.createmod.catnip.math.Pointing.DOWN, 100).rightClick()
                    .withItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(step.use()))));
            if (step.item() != null) {
                // Material icons are illustrative; no free production is simulated.
                var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(step.item())));
                scene.world().createItemEntity(Vec3.atCenterOf(target).add(0, 1, 0), new Vec3(0, .04, 0), stack);
            }
            PonderText.caption(scene, util.vector().centerOf(target), tutorial.translation(step.key()), 120);
        }
        scene.markAsFinished();
    }

    private static void coolingTowerStep(CreateSceneBuilder scene, String chapter, String step) {
        switch (chapter) {
            case "module_cooling" -> {
                if (step.equals("step_1")) fillCoolingSupplies(scene, new BlockPos(5, 5, 1), new BlockPos(5, 3, 1));
                if (step.equals("step_3")) showRadiatorWater(scene, new BlockPos(5, 3, 5));
                if (step.equals("step_4")) {
                    showCooledProduct(scene, new BlockPos(5, 3, 9), 1);
                    scene.rotateCameraY(180);
                    scene.idle(40);
                }
            }
            case "module_cooling_expansion" -> {
                if (step.equals("step_0")) fillCoolingSupplies(scene, new BlockPos(8, 5, 1), new BlockPos(8, 3, 1));
                if (step.equals("step_2")) {
                    showRadiatorWater(scene, new BlockPos(5, 3, 6));
                    var openCell = new BlockPos(11, 3, 6);
                    showRadiatorWater(scene, openCell);
                    scene.effects().emitParticles(Vec3.atCenterOf(openCell),
                        (level, x, y, z) -> OpenTowerRain.emitPonderTick(level, openCell), 1, 180);
                }
                if (step.equals("step_3")) {
                    showCooledProduct(scene, new BlockPos(8, 3, 11), 1);
                    scene.rotateCameraY(180);
                    scene.idle(40);
                }
            }
            case "module_cooling_integration" -> {
                if (step.equals("step_0")) {
                    fillCoolingSupplies(scene, new BlockPos(6, 5, 1), new BlockPos(2, 3, 1));
                    showRadiatorWater(scene, new BlockPos(6, 3, 5));
                }
                if (step.equals("step_2")) showRadiatorWater(scene, new BlockPos(6, 3, 12));
                if (step.equals("step_3")) {
                    showCooledProduct(scene, new BlockPos(6, 3, 16), 2);
                    scene.rotateCameraY(160);
                    scene.idle(40);
                }
            }
        }
    }

    private static FluidStack hotTowerFeed() {
        var oil = new FluidStack(CEPetroFluids.LUBRICATING_OIL.get(), 4000);
        return FluidState.with(oil, 12, FluidState.NORMAL_PRESSURE);
    }

    private static void fillCoolingSupplies(CreateSceneBuilder scene, BlockPos feed, BlockPos water) {
        scene.world().modifyBlockEntity(feed, FluidTankBlockEntity.class,
            tank -> tank.getTankInventory().setFluid(hotTowerFeed()));
        scene.world().modifyBlockEntity(water, FluidTankBlockEntity.class,
            tank -> tank.getTankInventory().setFluid(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 4000)));
    }

    private static void showCooledProduct(CreateSceneBuilder scene, BlockPos output, int passes) {
        scene.world().modifyBlockEntity(output, FluidTankBlockEntity.class, tank -> {
            var oil = hotTowerFeed();
            for (int i = 0; i < passes; i++) {
                var cooling = RadiatorBlockEntity.cooling(oil, FluidState.kelvin(FluidState.temperature(oil)));
                FluidState.setTemperature(oil, cooling.level());
            }
            tank.getTankInventory().setFluid(oil);
        });
    }

    static void showRadiatorWater(CreateSceneBuilder scene, BlockPos controller) {
        scene.world().modifyBlockEntity(controller, RadiatorBlockEntity.class, part -> {
            var registry = part.getLevel().registryAccess();
            var tag = part.writeClient(new net.minecraft.nbt.CompoundTag(), registry);
            tag.putLong("Controller", controller.asLong());
            tag.putInt("FanCells", 1);
            tag.putInt("SprayWater", 20000);
            tag.putInt("Flow", 100);
            tag.putBoolean("Spraying", true);
            part.readClient(tag, registry);
        });
    }

    private static void toxicGas(CreateSceneBuilder scene, String step, BlockPos target) {
        switch (step) {
            case "step_2" -> {
                scene.world().destroyBlock(target);
                scene.world().createEntity(world -> GasCloud.preview(world, target,
                    new FluidStack(net.createplant.registry.CEChlorAlkali.CHLORINE.get(), 1000)));
            }
            case "step_5" -> scene.world().modifyEntities(GasCloud.class, GasCloud::discard);
            default -> { }
        }
    }

    private static void steamRecovery(CreateSceneBuilder scene, SceneBuildingUtil util, String step, BlockPos target) {
        switch (step) {
            case "step_1" -> {
                scene.world().destroyBlock(target);
                scene.world().createEntity(world -> GasCloud.preview(world, target, FluidForm.STEAM.stack(1100)));
            }
            case "step_3" -> {
                scene.world().modifyBlocks(util.select().fromTo(target, target.above()),
                    state -> state.setValue(BlockStateProperties.OPEN, true), false);
                scene.world().modifyEntities(GasCloud.class, cloud -> cloud.refreshPreview(1100));
            }
            case "step_4" -> {
                scene.world().modifyBlock(target.west(2), state -> state.setValue(BlockStateProperties.POWER, 12), false);
                scene.world().modifyBlock(target.west(), state -> state.setValue(BlockStateProperties.POWERED, true), false);
                scene.world().modifyBlock(target, state -> state.setValue(BlockStateProperties.LIT, true), false);
            }
            case "step_5" -> {
                scene.world().modifyBlock(target.below(), state -> state.setValue(net.createplant.block.GasRecoveryDuctBlock.ACTIVE, true), false);
                scene.world().modifyEntities(GasCloud.class, cloud -> cloud.refreshPreview(550));
            }
            case "step_6" -> {
                scene.world().setBlocks(util.select().fromTo(1, 4, 3, 5, 4, 7), Blocks.AIR.defaultBlockState(), false);
                scene.world().modifyEntities(GasCloud.class, cloud -> cloud.refreshPreview(200));
                scene.idle(25);
                scene.world().modifyEntities(GasCloud.class, cloud -> cloud.refreshPreview(50));
                scene.idle(20);
                scene.world().modifyEntities(GasCloud.class, GasCloud::discard);
                scene.world().modifyBlock(new BlockPos(7, 1, 4), state -> state.setValue(BlockStateProperties.LIT, false), false);
            }
            default -> { }
        }
    }

    /** The look a multiblock part has as placed, before the structure forms; the structure NBT keeps the formed look. */
    private static BlockState placed(BlockState state) {
        if (state.getBlock() instanceof net.createplant.block.GasTankContainerBlock) return state.setValue(net.createplant.block.GasTankContainerBlock.SIZE, 0);
        if (state.is(net.createplant.registry.CEHeating.JACKET.get()) || state.is(net.createplant.registry.CEHeating.JACKET_CONTROLLER.get())) {
            var axis = state.getValue(ThermalCasingBlock.FACING).getAxis();
            var pipe = com.simibubi.create.AllBlocks.FLUID_PIPE.getDefaultState();
            for (Direction side : Direction.values())
                pipe = pipe.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side), side.getAxis() == axis);
            return pipe;
        }
        if (state.hasProperty(ThermalCasingBlock.FORMED)) return state.setValue(ThermalCasingBlock.FORMED, false);
        if (state.getBlock() instanceof net.createplant.block.ExchangerControllerBlock controller)
            return controller.kind.casing().defaultBlockState().setValue(ThermalCasingBlock.FACING, state.getValue(net.createplant.block.ThermalMachineBlock.FACING));
        if (state.getBlock() instanceof CoolerRadiatorBlock || state.getBlock() instanceof CoolingFanShroudBlock) return state.getBlock().defaultBlockState();
        return state;
    }
}
