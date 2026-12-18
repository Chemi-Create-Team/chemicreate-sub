package net.createplant;

import net.createplant.client.LargeFlywheelRenderer;
import net.createplant.client.TankCasingRenderer;
import net.createplant.ponder.ElectrolysisPonderPlugin;
import net.createplant.registry.CEBlockEntityTypes;
import net.createplant.registry.CEIsotopeGases;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = CreatePlant.MOD_ID, dist = Dist.CLIENT)
public class ElectrolysisClient {
    public ElectrolysisClient(IEventBus modEventBus) {
        modEventBus.addListener(ElectrolysisClient::clientSetup);
        modEventBus.addListener(ElectrolysisClient::registerRenderers);
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) -> event.registerSpriteSet(net.createplant.registry.CEParticles.TOWER_STEAM.get(), net.createplant.client.TowerSteamParticle.Provider::new));
        net.createplant.client.CoolingFanRenderer.init();
        net.createplant.client.RadiatorRenderer.init();
        net.createplant.client.ForcedDraftCoolerRenderer.init();
        net.createplant.client.WetProcessRenderer.init();
        net.createplant.client.ReciprocatingCompressorRenderer.init();
        net.createplant.client.ReactorMachineRenderer.init();
        net.createplant.client.StirredTankRenderer.init();
        net.createplant.client.HorizontalTankRenderer.init();
        net.createplant.client.ReactionTowerRenderer.init();
        net.createplant.client.ElectrolysisCellRenderer.init();
        net.createplant.client.ElectrodeHeadRenderer.init();
        net.createplant.client.ElectrolysisControllerRenderer.init();
        net.createplant.client.SmartControlPipeRenderer.init();
        net.createplant.client.InstrumentPanelRenderer.init();
        net.createplant.client.GasHolderRenderer.init();
        net.createplant.client.SprayerItemRenderer.init();
        net.createplant.client.PlantTankModels.init();
        modEventBus.addListener(net.createplant.client.PlantTankModels::wrap);
        net.createplant.client.MachineSoundSource.register(net.createplant.block.entity.QuarryDriveBlockEntity.class, quarry -> quarry.working() ? net.createplant.client.MachineSoundSource.Kind.QUARRY : null);
        net.createplant.client.QuarryRenderer.init();
        net.createplant.client.CasingModels.init();
        modEventBus.addListener(net.createplant.client.CasingModels::wrap);
        net.createplant.client.FinFanModels.init();
        modEventBus.addListener(net.createplant.client.FinFanModels::wrap);
        modEventBus.addListener(net.createplant.client.StainlessPipeModels::wrap);
        if (Boolean.getBoolean("createplant.clientQualityCheck")) NeoForge.EVENT_BUS.addListener(net.createplant.client.ClientQualityCheck::tick);
        if (Boolean.getBoolean("createplant.allBlocksClientCheck")) NeoForge.EVENT_BUS.addListener(net.createplant.client.AllBlocksClientCheck::tick);
        if (Boolean.getBoolean("createplant.dcsClientCheck")) NeoForge.EVENT_BUS.addListener(net.createplant.client.DcsClientCheck::tick);
        if (Boolean.getBoolean("createplant.instrumentClientCheck")) NeoForge.EVENT_BUS.addListener(net.createplant.client.InstrumentClientCheck::tick);
        if (Boolean.getBoolean("createplant.sulfurCyclePlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.SulfurCyclePlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.syntheticFuelPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.SyntheticFuelPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.oilDistillationPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.OilDistillationPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.ammoniaGunpowderPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.AmmoniaGunpowderPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.wheatFuelPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.WheatFuelPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.fertilizerPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.FertilizerPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.batteryPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.BatteryPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.steamLoopPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.SteamLoopPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.liquidNitrogenPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.LiquidNitrogenPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.kombinatPlaytest")) NeoForge.EVENT_BUS.addListener(net.createplant.client.KombinatPlaytestWorld::tick);
        if (Boolean.getBoolean("createplant.coolerShowcase")) NeoForge.EVENT_BUS.addListener(net.createplant.client.DirectContactCoolerShowcaseWorld::tick);
        if (Boolean.getBoolean("createplant.turbomachineShowcase")) NeoForge.EVENT_BUS.addListener(net.createplant.client.TurbomachineShowcaseWorld::tick);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.GasCloudRenderer::renderGroundMist);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.GasCloudRenderer::fogColor);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.GasCloudRenderer::fogDistance);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.StructureGuideRenderer::tick);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.MachineSounds::tick);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.StructureGuideRenderer::render);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.ProcessPortOverlay::tick);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.ProcessPortOverlay::drawPorts);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.ProcessPortOverlay::drawPrompt);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.PipeQualityOverlay::goggles);
        NeoForge.EVENT_BUS.addListener(net.createplant.client.PipeQualityOverlay::tooltip);
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PonderIndex.addPlugin(new ElectrolysisPonderPlugin()));
        event.enqueueWork(net.createplant.client.StainlessPipeModels::setup);
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.registry.CEReactor.STIRRER_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual.of(com.simibubi.create.AllPartialModels.SHAFTLESS_COGWHEEL)).skipVanillaRender(be -> true).apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.registry.CETransport.MATERIAL_PUMP_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual.ofZ(com.simibubi.create.AllPartialModels.MECHANICAL_PUMP_COG))
            .skipVanillaRender(be -> true).apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.registry.CEAssembly.CONSTRUCTOR_ENTITY.get())
            .factory(com.simibubi.create.content.schematics.cannon.SchematicannonVisual::new).skipVanillaRender(be -> false).apply());
        // The quarry drive's two shaft halves may turn opposite ways, the outer one driving the side belt.
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.registry.CEQuarry.QUARRY_DRIVE_ENTITY.get())
            .factory(net.createplant.client.QuarryVisual::new).skipVanillaRender(be -> false).apply());
        event.enqueueWork(net.createplant.client.CasingModels::setup);
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createplant.registry.CEReciprocating.SHAFT_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft).skipVanillaRender(be -> true).apply());
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(net.createplant.registry.CESafety.GAS_CLOUD.get(), net.createplant.client.GasCloudRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEQuarry.QUARRY_DRIVE_ENTITY.get(), net.createplant.client.QuarryRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.MATERIAL_PUMP_ENTITY.get(), com.simibubi.create.content.fluids.pump.PumpRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEAssembly.CONSTRUCTOR_ENTITY.get(), net.createplant.client.FacilityConstructorRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEElectrolysis.CELL_ENTITY.get(), net.createplant.client.ElectrolysisCellRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEElectrolysis.HEAD_ENTITY.get(), net.createplant.client.ElectrodeHeadRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEElectrolysis.CONTROLLER_ENTITY.get(), net.createplant.client.ElectrolysisControllerRenderer::new);
        event.registerBlockEntityRenderer(CEIsotopeGases.COLD_BOX_ENTITY.get(), com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEHeating.SMART_PIPE_ENTITY.get(),net.createplant.client.SmartControlPipeRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEHeating.PANEL_ENTITY.get(),net.createplant.client.InstrumentPanelRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEHeating.DCS_TERMINAL_ENTITY.get(),net.createplant.client.DcsTerminalRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEHeating.INSTRUMENT_BOARD_ENTITY.get(),net.createplant.client.InstrumentBoardRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEGasBell.TANK_ENTITY.get(),net.createplant.client.GasHolderRenderer::new);
        event.registerEntityRenderer(net.createplant.registry.CEGasBell.MOVING_SLEEVE.get(),com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEFlare.TIP_ENTITY.get(),net.createplant.client.FlareTipRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEProcessBlocks.COOLING_FAN_ENTITY.get(), net.createplant.client.CoolingFanRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(), net.createplant.client.RadiatorRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEForcedDraftCooler.ENTITY.get(), net.createplant.client.ForcedDraftCoolerRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.STAINLESS_GLASS_PIPE_ENTITY.get(), com.simibubi.create.content.fluids.pipes.TransparentStraightPipeRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.IRON_TANK_ENTITY.get(), com.simibubi.create.content.fluids.tank.FluidTankRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.STAINLESS_BOILER_ENTITY.get(), net.createplant.client.HorizontalTankRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.STIRRED_TANK_ENTITY.get(), net.createplant.client.StirredTankRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.COVERED_STIRRED_TANK_ENTITY.get(), net.createplant.client.StirredTankRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEReactor.STIRRER_ENTITY.get(), net.createplant.client.VesselStirrerRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.REACTION_TOWER_ENTITY.get(), net.createplant.client.ReactionTowerRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CETransport.AMMONIA_SEPARATOR_ENTITY.get(), net.createplant.client.AmmoniaSeparatorRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEReactor.ENTITY.get(), net.createplant.client.ReactorMachineRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEReciprocating.COMPRESSOR_ENTITY.get(), net.createplant.client.ReciprocatingCompressorRenderer::new);
        event.registerBlockEntityRenderer(net.createplant.registry.CEReciprocating.SHAFT_ENTITY.get(), com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(CEBlockEntityTypes.LARGE_FLYWHEEL.get(), LargeFlywheelRenderer::new);
        event.registerBlockEntityRenderer(CEBlockEntityTypes.TANK_CASING.get(), TankCasingRenderer::new);
    }
}
