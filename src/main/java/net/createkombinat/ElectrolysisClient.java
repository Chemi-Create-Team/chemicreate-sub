package net.createkombinat;

import net.createkombinat.client.LargeFlywheelRenderer;
import net.createkombinat.client.TankCasingRenderer;
import net.createkombinat.ponder.ElectrolysisPonderPlugin;
import net.createkombinat.registry.CEBlockEntityTypes;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = CreateKombinat.MOD_ID, dist = Dist.CLIENT)
public class ElectrolysisClient {
    public ElectrolysisClient(IEventBus modEventBus) {
        modEventBus.addListener(ElectrolysisClient::clientSetup);
        modEventBus.addListener(ElectrolysisClient::registerRenderers);
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) -> event.registerSpriteSet(net.createkombinat.registry.CEParticles.TOWER_STEAM.get(), net.createkombinat.client.TowerSteamParticle.Provider::new));
        net.createkombinat.client.CoolingFanRenderer.init();
        net.createkombinat.client.RadiatorRenderer.init();
        net.createkombinat.client.ForcedDraftCoolerRenderer.init();
        net.createkombinat.client.WetProcessRenderer.init();
        net.createkombinat.client.ReciprocatingCompressorRenderer.init();
        net.createkombinat.client.ReactorMachineRenderer.init();
        net.createkombinat.client.StirredTankRenderer.init();
        net.createkombinat.client.HorizontalTankRenderer.init();
        net.createkombinat.client.ReactionTowerRenderer.init();
        net.createkombinat.client.ElectrolysisCellRenderer.init();
        net.createkombinat.client.ElectrodeHeadRenderer.init();
        net.createkombinat.client.ElectrolysisControllerRenderer.init();
        net.createkombinat.client.SmartControlPipeRenderer.init();
        net.createkombinat.client.InstrumentPanelRenderer.init();
        net.createkombinat.client.GasHolderRenderer.init();
        net.createkombinat.client.SprayerItemRenderer.init();
        net.createkombinat.client.PlantTankModels.init();
        modEventBus.addListener(net.createkombinat.client.PlantTankModels::wrap);
        net.createkombinat.client.MachineSoundSource.register(net.createkombinat.block.entity.QuarryDriveBlockEntity.class, quarry -> quarry.working() ? net.createkombinat.client.MachineSoundSource.Kind.QUARRY : null);
        net.createkombinat.client.QuarryRenderer.init();
        net.createkombinat.client.CasingModels.init();
        modEventBus.addListener(net.createkombinat.client.CasingModels::wrap);
        net.createkombinat.client.FinFanModels.init();
        modEventBus.addListener(net.createkombinat.client.FinFanModels::wrap);
        modEventBus.addListener(net.createkombinat.client.StainlessPipeModels::wrap);
        if (Boolean.getBoolean("kombinat.clientQualityCheck")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.ClientQualityCheck::tick);
        if (Boolean.getBoolean("kombinat.allBlocksClientCheck")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.AllBlocksClientCheck::tick);
        if (Boolean.getBoolean("kombinat.dcsClientCheck")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.DcsClientCheck::tick);
        if (Boolean.getBoolean("kombinat.instrumentClientCheck")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.InstrumentClientCheck::tick);
        if (Boolean.getBoolean("kombinat.sulfurCyclePlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.SulfurCyclePlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.syntheticFuelPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.SyntheticFuelPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.oilDistillationPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.OilDistillationPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.ammoniaGunpowderPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.AmmoniaGunpowderPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.wheatFuelPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.WheatFuelPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.fertilizerPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.FertilizerPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.batteryPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.BatteryPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.steamLoopPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.SteamLoopPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.liquidNitrogenPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.LiquidNitrogenPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.kombinatPlaytest")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.KombinatPlaytestWorld::tick);
        if (Boolean.getBoolean("kombinat.coolerShowcase")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.DirectContactCoolerShowcaseWorld::tick);
        if (Boolean.getBoolean("kombinat.turbomachineShowcase")) NeoForge.EVENT_BUS.addListener(net.createkombinat.client.TurbomachineShowcaseWorld::tick);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.GasCloudRenderer::renderGroundMist);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.GasCloudRenderer::fogColor);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.GasCloudRenderer::fogDistance);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.StructureGuideRenderer::tick);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.MachineSounds::tick);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.StructureGuideRenderer::render);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.ProcessPortOverlay::tick);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.ProcessPortOverlay::drawPorts);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.ProcessPortOverlay::drawPrompt);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.PipeQualityOverlay::goggles);
        NeoForge.EVENT_BUS.addListener(net.createkombinat.client.PipeQualityOverlay::tooltip);
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PonderIndex.addPlugin(new ElectrolysisPonderPlugin()));
        event.enqueueWork(net.createkombinat.client.StainlessPipeModels::setup);
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createkombinat.registry.CEReactor.STIRRER_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual.of(com.simibubi.create.AllPartialModels.SHAFTLESS_COGWHEEL)).skipVanillaRender(be -> true).apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createkombinat.registry.CETransport.MATERIAL_PUMP_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual.ofZ(com.simibubi.create.AllPartialModels.MECHANICAL_PUMP_COG))
            .skipVanillaRender(be -> true).apply());
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createkombinat.registry.CEAssembly.CONSTRUCTOR_ENTITY.get())
            .factory(com.simibubi.create.content.schematics.cannon.SchematicannonVisual::new).skipVanillaRender(be -> false).apply());
        // The quarry drive's two shaft halves may turn opposite ways, the outer one driving the side belt.
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createkombinat.registry.CEQuarry.QUARRY_DRIVE_ENTITY.get())
            .factory(net.createkombinat.client.QuarryVisual::new).skipVanillaRender(be -> false).apply());
        event.enqueueWork(net.createkombinat.client.CasingModels::setup);
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(net.createkombinat.registry.CEReciprocating.SHAFT_ENTITY.get())
            .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual::shaft).skipVanillaRender(be -> true).apply());
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(net.createkombinat.registry.CESafety.GAS_CLOUD.get(), net.createkombinat.client.GasCloudRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEQuarry.QUARRY_DRIVE_ENTITY.get(), net.createkombinat.client.QuarryRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.MATERIAL_PUMP_ENTITY.get(), com.simibubi.create.content.fluids.pump.PumpRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEAssembly.CONSTRUCTOR_ENTITY.get(), net.createkombinat.client.FacilityConstructorRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEElectrolysis.CELL_ENTITY.get(), net.createkombinat.client.ElectrolysisCellRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEElectrolysis.HEAD_ENTITY.get(), net.createkombinat.client.ElectrodeHeadRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEElectrolysis.CONTROLLER_ENTITY.get(), net.createkombinat.client.ElectrolysisControllerRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEHeating.SMART_PIPE_ENTITY.get(),net.createkombinat.client.SmartControlPipeRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEHeating.PANEL_ENTITY.get(),net.createkombinat.client.InstrumentPanelRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEHeating.DCS_TERMINAL_ENTITY.get(),net.createkombinat.client.DcsTerminalRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEHeating.INSTRUMENT_BOARD_ENTITY.get(),net.createkombinat.client.InstrumentBoardRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEGasBell.TANK_ENTITY.get(),net.createkombinat.client.GasHolderRenderer::new);
        event.registerEntityRenderer(net.createkombinat.registry.CEGasBell.MOVING_SLEEVE.get(),com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEFlare.TIP_ENTITY.get(),net.createkombinat.client.FlareTipRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEProcessBlocks.COOLING_FAN_ENTITY.get(), net.createkombinat.client.CoolingFanRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(), net.createkombinat.client.RadiatorRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEForcedDraftCooler.ENTITY.get(), net.createkombinat.client.ForcedDraftCoolerRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.STAINLESS_GLASS_PIPE_ENTITY.get(), com.simibubi.create.content.fluids.pipes.TransparentStraightPipeRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.IRON_TANK_ENTITY.get(), com.simibubi.create.content.fluids.tank.FluidTankRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.STAINLESS_BOILER_ENTITY.get(), net.createkombinat.client.HorizontalTankRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.STIRRED_TANK_ENTITY.get(), net.createkombinat.client.StirredTankRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.COVERED_STIRRED_TANK_ENTITY.get(), net.createkombinat.client.StirredTankRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEReactor.STIRRER_ENTITY.get(), net.createkombinat.client.VesselStirrerRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.REACTION_TOWER_ENTITY.get(), net.createkombinat.client.ReactionTowerRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CETransport.AMMONIA_SEPARATOR_ENTITY.get(), net.createkombinat.client.AmmoniaSeparatorRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEReactor.ENTITY.get(), net.createkombinat.client.ReactorMachineRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEReciprocating.COMPRESSOR_ENTITY.get(), net.createkombinat.client.ReciprocatingCompressorRenderer::new);
        event.registerBlockEntityRenderer(net.createkombinat.registry.CEReciprocating.SHAFT_ENTITY.get(), com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(CEBlockEntityTypes.LARGE_FLYWHEEL.get(), LargeFlywheelRenderer::new);
        event.registerBlockEntityRenderer(CEBlockEntityTypes.TANK_CASING.get(), TankCasingRenderer::new);
    }
}
