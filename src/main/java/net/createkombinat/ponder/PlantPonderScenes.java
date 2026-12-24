package net.createkombinat.ponder;

import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.block.entity.RadiatorBlockEntity;
import net.createkombinat.client.OpenTowerRain;
import net.createkombinat.registry.CEPetroFluids;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.createkombinat.block.CoolingFanShroudBlock;
import net.createkombinat.block.ThermalCasingBlock;
import net.createkombinat.cloud.GasCloud;
import net.createkombinat.registry.CEFluids;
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
        switch (tutorial.id()) {
            case "toxic_gas" -> scene.configureBasePlate(1, 0, 5);
            case "create_boiler_steam" -> scene.configureBasePlate(1, 2, 5);
            case "gas_pipes", "battery_bank", "iron_handling", "open_tank_size_4", "open_tank_size_5" -> scene.configureBasePlate(1, 1, 5);
            default -> scene.configureBasePlate(0, 0, size);
        }
        float scale = scene.getScene().getBasePlateSize() == 5 ? .90f : tutorial.scale() == null ? .65f : tutorial.scale();
        scene.scaleSceneView(Math.min(scale, 6.5f / scene.getScene().getBasePlateSize()));
        switch (tutorial.id()) {
            case "create_boiler_steam", "fluid_heat_exchanger", "tubular_reactor", "pressure_basics", "tank_materials",
                "gas_pipes", "pressure_valves", "pipe_materials", "iron_handling", "flywheel_storage" -> PonderText.startYaw(scene, 165);
            case "pipe_pressure" -> PonderText.startYaw(scene, -20);
            case "module_cooling", "module_cooling_expansion", "module_cooling_integration" -> PonderText.startYaw(scene, 130);
        }
        scene.showBasePlate();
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
                if (tutorial.id().equals("module_cooling") && step.key().equals("step_0")) {
                    for (int y=box[1];y<=box[4];y++) {
                        scene.world().showSection(util.select().fromTo(box[0], y, box[2], box[3], y, box[5]), Direction.DOWN);
                        scene.idle(10);
                    }
                } else PonderText.build(scene, util, box[0], box[1], box[2], box[3], box[4], box[5], Direction.DOWN);
                scene.idle(15);
            }
            if (step.replace() != null) {
                scene.world().setBlock(target, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(step.replace())).defaultBlockState(), false);
            }
            if (step.key().equals(tutorial.formed())) scene.world().restoreBlocks(factory);
            if (extension != null) extension.step(scene, util, tutorial, step, target, factory);
            if (tutorial.id().equals("gas_pipes") && step.key().equals("step_5")) {
                scene.world().destroyBlock(target);
                scene.world().createEntity(world -> GasCloud.preview(world, target, FluidForm.STEAM.stack(1000)));
            }
            if (tutorial.id().equals("toxic_gas")) toxicGas(scene, step.key(), target);
            if (step.speed() != null) {
                scene.world().setKineticSpeed(factory, step.speed());
                scene.world().modifyBlockEntityNBT(factory, net.createkombinat.block.entity.StirredTankBlockEntity.class, tag -> tag.putFloat("InputSpeed", step.speed()));
            }
            if (tutorial.id().startsWith("module_cooling"))
                coolingTowerStep(scene, tutorial.id(), step.key());
            if (step.smoke() != null)
                scene.effects().emitParticles(Vec3.atBottomCenterOf(new BlockPos(step.smoke()[0], step.smoke()[1] + 1, step.smoke()[2])),
                    scene.effects().simpleParticleEmitter(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, new Vec3(0, .05, 0)), 1, 120);
            boolean last = step == tutorial.steps().getLast();
            var palette = last ? PonderPalette.OUTPUT : step.wrench() != null || step.use() != null ? PonderPalette.BLUE : PonderPalette.INPUT;

            if (Boolean.TRUE.equals(step.wrench())) scene.overlay().showControls(util.vector().centerOf(target),net.createmod.catnip.math.Pointing.DOWN,100).rightClick().withItem(com.simibubi.create.AllItems.WRENCH.asStack());
            if (step.use() != null) {
                boolean reverseBattery = tutorial.id().equals("battery_bank") && step.key().equals("step_3");
                Vec3 click = reverseBattery ? Vec3.atLowerCornerOf(target).add(.75, 0, .9) : util.vector().centerOf(target);
                scene.overlay().showControls(click, net.createmod.catnip.math.Pointing.DOWN, reverseBattery ? 35 : 100).rightClick()
                    .withItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(step.use()))));
            }
            if (tutorial.id().equals("battery_bank")) batteryStep(scene, util, step.key());
            if (step.item() != null) {
                // Material icons are illustrative; no free production is simulated.
                var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(step.item())));
                scene.world().createItemEntity(Vec3.atCenterOf(target).add(0, 1, 0), new Vec3(0, .04, 0), stack);
            }
            PonderText.caption(scene, util.vector().centerOf(target), tutorial.translation(step.key()), 120, palette);
        }
        scene.idle(15);
        scene.markAsFinished();
    }

    private static void batteryStep(CreateSceneBuilder scene, SceneBuildingUtil util, String step) {
        var bank = new BlockPos(2, 1, 3);
        if (step.equals("step_3")) {
            scene.idle(40);
            scene.world().modifyBlock(bank, state -> state
                .setValue(net.createkombinat.block.BatteryTerminalBlock.DOUBLE, true)
                .setValue(net.createkombinat.block.BatteryTerminalBlock.SECOND_REVERSED, true), false);
        } else if (step.equals("step_4")) {
            var acid = net.createkombinat.registry.CEMetals.DILUTE_SULFURIC_ACID.get();
            var tank = new BlockPos(5, 1, 3);
            scene.world().setKineticSpeed(util.select().fromTo(4, 1, 2, 4, 1, 3), 64);
            for (int i = 0; i <= 20; i++) {
                int amount = i * 50;
                scene.world().modifyBlockEntity(tank, FluidTankBlockEntity.class,
                    be -> be.getTankInventory().setFluid(new FluidStack(acid, 1000 - amount)));
                scene.world().modifyBlockEntity(bank, net.createkombinat.block.entity.BatteryTerminalBlockEntity.class, be -> {
                    be.electrolyte(0).setFluid(new FluidStack(acid, Math.min(500, amount)));
                    be.electrolyte(1).setFluid(new FluidStack(acid, Math.max(0, amount - 500)));
                });
                scene.idle(2);
            }
            scene.world().setKineticSpeed(util.select().fromTo(4, 1, 2, 4, 1, 3), 0);
        } else if (step.equals("step_6")) {
            Vec3 negative = Vec3.atLowerCornerOf(bank).add(.75, 11 / 16d, .25);
            Vec3 positive = Vec3.atLowerCornerOf(bank).add(.75, 11 / 16d, .75);
            Vec3 middle = negative.lerp(positive, .5).add(0, .3, 0);
            scene.overlay().showBigLine(PonderPalette.GREEN, negative, middle, 240);
            scene.overlay().showBigLine(PonderPalette.GREEN, middle, positive, 240);
        }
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
                if (step.equals("step_0")) fillCoolingSupplies(scene, new BlockPos(5, 5, 1), new BlockPos(5, 3, 1));
                if (step.equals("step_2")) {
                    showRadiatorWater(scene, new BlockPos(5, 3, 5));
                    showRadiatorWater(scene, new BlockPos(5, 3, 8));
                }
                if (step.equals("step_3")) {
                    showCooledProduct(scene, new BlockPos(5, 3, 12), 1);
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
        // Wet towers take only warm cooling water (<= 60 C), so the demo feed is 50 C water.
        var water = new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 4000);
        return FluidState.with(water, 323.15, FluidState.ATMOSPHERIC_PA);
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
                var cooling = RadiatorBlockEntity.cooling(oil, FluidState.kelvin(oil));
                FluidState.setKelvin(oil, cooling.kelvin());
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
                    new FluidStack(net.createkombinat.registry.CEChlorAlkali.CHLORINE.get(), 1000)));
            }
            case "step_5" -> scene.world().modifyEntities(GasCloud.class, GasCloud::discard);
            default -> { }
        }
    }

    /** The look a multiblock part has as placed, before the structure forms; the structure NBT keeps the formed look. */
    private static BlockState placed(BlockState state) {
        if (state.getBlock() instanceof net.createkombinat.block.CryogenicTankBlock) return state.setValue(net.createkombinat.block.CryogenicTankBlock.SIZE, 0);
        if (state.hasProperty(ThermalCasingBlock.FORMED)) return state.setValue(ThermalCasingBlock.FORMED, false);
        if (state.getBlock() instanceof net.createkombinat.block.ExchangerControllerBlock controller)
            return controller.kind.casing().defaultBlockState().setValue(ThermalCasingBlock.FACING, state.getValue(net.createkombinat.block.ThermalMachineBlock.FACING));
        if (state.getBlock() instanceof CoolingFanShroudBlock) return state.getBlock().defaultBlockState();
        return state;
    }
}
