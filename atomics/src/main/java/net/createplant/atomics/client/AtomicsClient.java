package net.createplant.atomics.client;

import net.createplant.client.CasingModels;
import net.createplant.client.ClientQualityCheck;
import net.createplant.client.GoggleSpec;
import net.createplant.client.MachineSoundSource;
import net.createplant.atomics.registry.AtomicsSounds;
import net.createplant.client.ProcessGoggles;
import net.createplant.client.ProcessPortOverlay;
import net.createplant.client.StructureGuideRenderer;
import java.util.List;
import java.util.function.Supplier;
import net.createplant.atomics.registry.CEFusion;
import net.createplant.atomics.registry.CETurbine;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.network.chat.Component;
import net.createplant.block.entity.*;
import net.createplant.atomics.block.entity.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

public class AtomicsClient {
    private static final MachineSoundSource.Kind TURBINE_HIGH = new MachineSoundSource.Kind(AtomicsSounds.TURBINE_HIGH, .28f);
    private static final MachineSoundSource.Kind TURBINE_LOW = new MachineSoundSource.Kind(AtomicsSounds.TURBINE_LOW, .30f);
    private static final MachineSoundSource.Kind COOLING_TOWER = new MachineSoundSource.Kind(AtomicsSounds.COOLING_TOWER, .29f);
    private static final MachineSoundSource.Kind CONDENSER = new MachineSoundSource.Kind(AtomicsSounds.CONDENSER, .19f);
    private static final MachineSoundSource.Kind CENTRIFUGE = new MachineSoundSource.Kind(AtomicsSounds.CENTRIFUGE, 0.21f);
    private static final MachineSoundSource.Kind CUBIC_PRESS = new MachineSoundSource.Kind(AtomicsSounds.CUBIC_PRESS, 0.27f);
    private static final MachineSoundSource.Kind FUSION = new MachineSoundSource.Kind(AtomicsSounds.FUSION_DRIVE, 0.27f);
    private static final MachineSoundSource.Kind WASTE_MELTER = new MachineSoundSource.Kind(AtomicsSounds.WASTE_MELTER, 0.2f);
    private static final MachineSoundSource.Kind SOLVENT_EXTRACTOR = new MachineSoundSource.Kind(AtomicsSounds.SOLVENT_EXTRACTOR, 0.19f);
    private static final MachineSoundSource.Kind CONVERTER = new MachineSoundSource.Kind(AtomicsSounds.CONVERTER, 0.29f);
    private static final MachineSoundSource.Kind CRANE = new MachineSoundSource.Kind(AtomicsSounds.CRANE_DRIVE, 0.23f);
    private static final MachineSoundSource.Kind FUSION_CRANE = new MachineSoundSource.Kind(AtomicsSounds.FUSION_CRANE, 0.24f);

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ProtectiveCapModel::register);
        if (Boolean.getBoolean("createplant.seasonalPlantClientCheck")) NeoForge.EVENT_BUS.addListener(net.createplant.atomics.client.SeasonalPlantClientCheck::tick);
        if (Boolean.getBoolean("createplant.powerPlantClientCheck")) NeoForge.EVENT_BUS.addListener(net.createplant.atomics.client.PowerPlantClientCheck::tick);
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.radiationClientCheck", 90, RadiationClientCheck::start, RadiationClientCheck::tick, ClientQualityCheck.Finish.SHOW));
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.craneClientCheck", 17, CraneClientCheck::start, CraneClientCheck::tick, ClientQualityCheck.Finish.SHOW));
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.fuelPoolClientCheck", 16, FuelPoolClientCheck::start, FuelPoolClientCheck::tick, ClientQualityCheck.Finish.SHOW));
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.reactorConsoleClientCheck", 19, ReactorConsoleClientCheck::start, ReactorConsoleClientCheck::tick, ClientQualityCheck.Finish.THEN_RECIPROCATING));
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.fusionClientCheck", 22, FusionClientCheck::start, FusionClientCheck::tick, ClientQualityCheck.Finish.SHOW));
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.converterClientCheck", 23, ConverterClientCheck::start, ConverterClientCheck::tick, ClientQualityCheck.Finish.STOP));
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.continuousFactoryClientCheck", 35, ContinuousFactoryClientCheck::start, ContinuousFactoryClientCheck::tick, ClientQualityCheck.Finish.SHOW));
        ClientQualityCheck.register(new ClientQualityCheck.AddonCheck("createplant.whiteThemeWorldCheck", 25, WhiteThemeWorldClientCheck::start, WhiteThemeWorldClientCheck::tick, ClientQualityCheck.Finish.SHOW));
        ClientQualityCheck.registerPonderCheck((mc, scene) -> {
            if (scene.endsWith("turbine_unit") && mc.screen instanceof net.createmod.ponder.foundation.ui.PonderUI ui) {
                var world = ui.getActiveScene().getWorld();
                for (var unit : net.createplant.atomics.ponder.TurbineUnitPonderScenes.layouts())
                    for (var entry : net.createplant.atomics.block.TurbineUnit.states(unit).entrySet())
                        if (!world.getBlockState(entry.getKey()).equals(entry.getValue()))
                            throw new IllegalStateException("Incomplete turbine Ponder at " + entry.getKey());
            }
            if (Boolean.getBoolean("createplant.craneClientCheck") || Boolean.getBoolean("createplant.cranePonderCheck")) CraneClientCheck.verifyPonder(mc);
            if (!Boolean.getBoolean("createplant.clientQualityExpectConverterTilt") || !scene.equals("converter_shell")) return;
            // Seeking restores the independent section transform, but does not replay
            // instantaneous block-entity mutations. The captured frame verifies the pose.
            if (!(mc.screen instanceof net.createmod.ponder.foundation.ui.PonderUI ui)
                || !(ui.getActiveScene().getWorld().getBlockEntity(new net.minecraft.core.BlockPos(1, 6, 6))
                    instanceof net.createplant.atomics.block.entity.ConverterTrunnionBearingBlockEntity))
                throw new IllegalStateException("The converter Ponder is missing its trunnion bearing");
        });
        MachineSoundSource.register(CoolingTowerBlockEntity.class, tower -> tower.formed() && tower.watts() > 0 ? COOLING_TOWER : null);
        MachineSoundSource.register(CondenserWaterboxBlockEntity.class, condenser -> condenser.formed() && condenser.watts() > 0 ? CONDENSER : null);
        MachineSoundSource.registerGroup(SteamTurbineBlockEntity.class, AtomicsClient::turbineVoice);
        MachineSoundSource.register(GasCentrifugeBlockEntity.class, centrifuge -> centrifuge.spinningCascade() ? CENTRIFUGE : null);
        MachineSoundSource.register(CubicPressBlockEntity.class, press -> press.running() ? CUBIC_PRESS : null);
        MachineSoundSource.register(FuelChannelBlockEntity.class, channel -> channel.core() != null && channel.core().formed() && channel.core().power() > 0 ? MachineSoundSource.Kind.REACTOR : null);
        MachineSoundSource.registerPosition(FuelChannelBlockEntity.class, channel -> channel.core().box() != null ? Vec3.atCenterOf(channel.core().box().getCenter()) : null);
        MachineSoundSource.register(FusionReactorControllerBlockEntity.class, fusion ->
            fusion.formed() && (fusion.fusionWatts() > 0 || fusion.electricalWatts() > 0) ? FUSION : null);
        MachineSoundSource.register(FuelCycleMachineBlockEntity.class, cycle ->
            !cycle.formed() ? null : cycle.status().equals("vitrifying") ? WASTE_MELTER
                : cycle.status().equals("extracting") ? SOLVENT_EXTRACTOR : null);
        MachineSoundSource.register(ConverterTrunnionBearingBlockEntity.class, converter ->
            converter.formed() && (converter.status().equals("blowing") || converter.isRunning() && !converter.tilted()) ? CONVERTER : null);
        MachineSoundSource.register(CraneDriveBlockEntity.class, crane ->
            crane.structure() != null && crane.working() ? (crane.fusion() ? FUSION_CRANE : CRANE) : null);
        MachineSoundSource.register(FusionMotorGeneratorBlockEntity.class, motor -> motor.electricalWatts() > 0 ? MachineSoundSource.Kind.MOTOR_GENERATOR : null);
        MachineSoundSource.register(FusionVacuumPumpBlockEntity.class, pump -> pump.getSpeed() != 0 ? MachineSoundSource.Kind.VACUUM_PUMP : null);
        GoggleSpec.registerStatus((owner, lines) -> {
            if (owner instanceof SteamTurbineBlockEntity turbine && GoggleSpec.firstIs(lines, "turbine.create_refinery_n_reactors.state")) {
                var state = turbine.thermodynamics().status();
                return new GoggleSpec.Status(state.equals("running"), Component.translatable("turbine.create_refinery_n_reactors." + state));
            }
            if (owner instanceof net.createplant.atomics.block.entity.FusionReactorControllerBlockEntity fusion && GoggleSpec.firstIs(lines, "fusion_reactor.create_refinery_n_reactors.goggle.status"))
                return new GoggleSpec.Status(fusion.status().equals("burning"), Component.translatable("fusion_reactor.create_refinery_n_reactors.status." + fusion.status()));
            if (owner instanceof net.createplant.atomics.block.entity.ReactorControlConsoleBlockEntity console && GoggleSpec.firstIs(lines, "reactor_control_console.create_refinery_n_reactors.status."))
                return new GoggleSpec.Status(console.linked() && java.util.Set.of("critical", "supercritical", "prompt_critical", "unstable").contains(console.reactorStatus()),
                    console.linked() ? Component.translatable("reactor_core.create_refinery_n_reactors.status." + console.reactorStatus()) : lines.getFirst());
            return null;
        });
        ProcessPortOverlay.hatchWithoutPrompt(net.createplant.atomics.block.entity.RodCapBlockEntity.class);
        StructureGuideRenderer.register(new net.createplant.atomics.guide.FusionGuide());
        ProcessGoggles.registerRedirect((level, pos, state) -> state.getBlock() instanceof net.createplant.atomics.block.LargePressFrameBlock && !state.getValue(net.createplant.atomics.block.LargePressFrameBlock.DEPOT)
            ? net.createplant.atomics.block.LargePressFrameBlock.center(level, pos, state) : null);
        // Ports and the controller show the reactor casing on their sides, so they join the same outer skin.
        CasingModels.register(CasingModels.plated("fusion/reinforced_casing"), List.<Supplier<? extends Block>>of(CEFusion.REINFORCED_CASING, CEFusion.CONTROLLER,
            CEFusion.DEUTERIUM_PORT, CEFusion.TRITIUM_PORT, CEFusion.ASH_PORT, CEFusion.HELIUM_INLET, CEFusion.HELIUM_OUTLET,
            CEFusion.COOLANT_INLET, CEFusion.COOLANT_OUTLET));
        CasingModels.register(CasingModels.plated("fusion/breeding_blanket"), List.<Supplier<? extends Block>>of(CEFusion.BREEDING_BLANKET));
        CasingModels.register(CasingModels.plated("fusion/vacuum_vessel"), List.<Supplier<? extends Block>>of(CEFusion.VACUUM_VESSEL));
        CasingModels.register(CasingModels.plated("fusion/divertor"), List.<Supplier<? extends Block>>of(CEFusion.DIVERTOR));
        CasingModels.register(List.of(CasingModels.shift("fusion/viewport")), List.<Supplier<? extends Block>>of(CEFusion.VIEWPORT));
        CasingModels.register(List.of(CasingModels.shift("fusion/toroidal_field_coil")), List.<Supplier<? extends Block>>of(CEFusion.TOROIDAL_FIELD_COIL));
        CasingModels.register(List.of(CasingModels.shift("fusion/central_solenoid")), List.<Supplier<? extends Block>>of(CEFusion.CENTRAL_SOLENOID));
        modEventBus.addListener(AtomicsClient::clientSetup);
        modEventBus.addListener(AtomicsClient::tintPowders);
        modEventBus.addListener(AtomicsClient::registerRenderers);
        net.createplant.atomics.client.CubicPressRenderer.init();
        net.createplant.atomics.client.LargeMechanicalPressRenderer.init();
        net.createplant.atomics.client.FuelChannelRenderer.init();
        net.createplant.atomics.client.RBMKPlugRenderer.init();
        net.createplant.atomics.client.CraneRenderer.init();
        net.createplant.atomics.client.FuelCycleMachineRenderer.init();
        net.createplant.atomics.client.ReactorControlConsoleRenderer.init();
        if (System.getProperty("createplant.rbmkVariantsPlaytest")!=null) NeoForge.EVENT_BUS.addListener(net.createplant.atomics.client.RbmkVariantsPlaytestWorld::tick);
        if (System.getProperty("createplant.fusionPlaytest")!=null) NeoForge.EVENT_BUS.addListener(net.createplant.atomics.client.FusionPlaytestWorld::tick);
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        net.createplant.atomics.ponder.ConverterPonderScenes.register();
        net.createplant.atomics.ponder.TurbineTutorialPonder.register();
        event.enqueueWork(() -> net.createmod.ponder.foundation.PonderIndex.addPlugin(new net.createplant.atomics.ponder.AtomicsPonderPlugin()));
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleEntityVisualizer.builder(net.createplant.atomics.registry.CEContinuousFactory.BODY_ENTITY.get())
            .factory(net.createplant.atomics.client.FactoryBodyVisual::new).neverSkipVanillaRender().apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.atomics.registry.CEHighStressMachines.CENTRIFUGE_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft).skipVanillaRender(be -> true).apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.atomics.registry.CENuclear.SHIELD_DRIVE_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft).skipVanillaRender(be -> true).apply());
        // The crane drive keeps its shaft in Flywheel while its bridge, trolley and mast use the block-entity renderer.
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.atomics.registry.CECrane.DRIVE_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft).skipVanillaRender(be -> false).apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.atomics.registry.CEFusion.VACUUM_PUMP_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft).skipVanillaRender(be -> true).apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.atomics.registry.CEConverter.TRUNNION_ENTITY.get())
            .factory(com.simibubi.create.content.contraptions.bearing.BearingVisual::new).skipVanillaRender(be -> true).apply());
    }


    private static MachineSoundSource turbineVoice(SteamTurbineBlockEntity be) {
        var level = be.getLevel();var pos = be.getBlockPos();var state = be.getBlockState();
        if (level == null) return null;
        var axis = state.getValue(net.createplant.atomics.block.SteamTurbineBlock.AXIS);
        var previous = pos.relative(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
        if (level.hasChunkAt(previous) && level.getBlockEntity(previous) instanceof SteamTurbineBlockEntity before
            && before.getBlockState().getValue(net.createplant.atomics.block.SteamTurbineBlock.AXIS) == axis
            && CETurbine.isHighPressureSteamTurbine(before.getBlockState()) == CETurbine.isHighPressureSteamTurbine(state)) return null;
        var assembly = net.createplant.atomics.block.HighPressureTurbineMultiblock.assemblyInfo(level, pos, state);
        if (!assembly.formed()) return null;
        var rotors = new java.util.ArrayList<SteamTurbineBlockEntity>(assembly.shaftCount());
        var step = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        for (int i = 0; i < assembly.shaftCount(); i++) {
            var at = assembly.start().relative(step, i);
            if (!level.hasChunkAt(at) || !(level.getBlockEntity(at) instanceof SteamTurbineBlockEntity rotor)) return null;
            rotors.add(rotor);
        }
        var kind = CETurbine.isHighPressureSteamTurbine(state) ? TURBINE_HIGH : TURBINE_LOW;
        var center = Vec3.atCenterOf(assembly.start()).add(Vec3.atCenterOf(assembly.end())).scale(.5);
        var parts = List.copyOf(rotors);
        return new MachineSoundSource(be, kind, center, new MachineSoundSource.Group(parts,
            () -> parts.stream().anyMatch(rotor -> rotor.thermodynamics().work() > 0),
            () -> net.createplant.atomics.block.HighPressureTurbineMultiblock.isFormed(be.getLevel(), be.getBlockPos(), be.getBlockState())));
    }

    private static void tintPowders(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> 0xFFFFB850, net.createplant.atomics.registry.CEUranium.URANIUM_TRIOXIDE.get());
        event.register((stack, layer) -> 0xFF8A7464, net.createplant.atomics.registry.CEUranium.URANIUM_DIOXIDE.get());
        event.register((stack, layer) -> 0xFF96C882, net.createplant.atomics.registry.CEUranium.URANIUM_TETRAFLUORIDE.get());
        event.register((stack, layer) -> 0xFF7A8296, net.createplant.atomics.registry.CEUranium.ENRICHED_URANIUM_DIOXIDE.get());
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(net.createplant.atomics.registry.CEContinuousFactory.BODY_ENTITY.get(), net.createplant.atomics.client.FactoryBodyRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CETurbine.STEAM_TURBINE_ENTITY.get(), SteamTurbineRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CETurbine.HIGH_PRESSURE_TURBINE_PART_ENTITY.get(), HighPressureTurbinePartRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CETurbine.HIGH_PRESSURE_TURBINE_END_ENTITY.get(), HighPressureTurbineEndRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CEHighStressMachines.CENTRIFUGE_ENTITY.get(), com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CEHighStressMachines.PRESS_ENTITY.get(), net.createplant.atomics.client.CubicPressRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CELargePress.PRESS_ENTITY.get(), net.createplant.atomics.client.LargeMechanicalPressRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CEContinuousFactory.CONTROLLER_ENTITY.get(), net.createplant.atomics.client.FactoryPonderRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CELargePress.DEPOT_ENTITY.get(), com.simibubi.create.content.logistics.depot.DepotRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.FUEL_CHANNEL_ENTITY.get(), net.createplant.atomics.client.FuelChannelRenderer::new);
        // The cap renderer offsets each pressure-channel plug independently and lets Create draw its frequency slots.
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.TOP_CAP_ENTITY.get(), net.createplant.atomics.client.RBMKPlugRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.ROD_LINK_ENTITY.get(), com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.ROD_CONTROLLER_ENTITY.get(), com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.FUEL_POOL_ENTITY.get(), net.createplant.atomics.client.FuelPoolRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.REACTOR_CONTROL_CONSOLE_ENTITY.get(), net.createplant.atomics.client.ReactorControlConsoleRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.REACTOR_CONSOLE_DISPLAY_ENTITY.get(), net.createplant.atomics.client.ReactorConsoleDisplayRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CENuclear.SHIELD_DRIVE_ENTITY.get(), com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CECrane.DRIVE_ENTITY.get(), net.createplant.atomics.client.CraneRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CEConverter.TRUNNION_ENTITY.get(), com.simibubi.create.content.contraptions.bearing.BearingRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CEFusion.CONTROLLER_ENTITY.get(), net.createplant.atomics.client.FusionReactorRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CEFuelCycle.MACHINE_ENTITY.get(), net.createplant.atomics.client.FuelCycleMachineRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.atomics.registry.CEFusion.VACUUM_PUMP_ENTITY.get(), com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer::new);
    }
}
