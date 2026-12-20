package net.createkombinat;

import net.createkombinat.registry.CEBlocks;
import net.createkombinat.registry.CEBlockEntityTypes;
import net.createkombinat.registry.CECreativeModeTabs;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEItems;
import net.createkombinat.registry.CERecipeTypes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(CreateKombinat.MOD_ID)
public class CreateKombinat {
    public static final String MOD_ID = "create_kombinat";

    public CreateKombinat(IEventBus modEventBus, net.neoforged.fml.ModContainer container) {
        net.createkombinat.thermal.FluidStatesProvider.install();
        net.createkombinat.registry.CEMachineSounds.register(modEventBus);
        net.createkombinat.registry.CEParticles.register(modEventBus);
        net.createkombinat.registry.CEQuarry.register(modEventBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, net.createkombinat.transport.TransportConfig.SPEC);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, net.createkombinat.safety.HazardHudConfig.SPEC);
        net.createkombinat.registry.CETransport.register(modEventBus);
        net.createkombinat.registry.CEPressure.register(modEventBus);
        net.createkombinat.registry.CEFlare.register(modEventBus);
        net.createkombinat.registry.CEGasBell.register(modEventBus);
        net.createkombinat.registry.CEDisplays.register(modEventBus);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.block.entity.PipeGasFlow::attach);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.transport.PipeConnections::attach);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.transport.ContainmentWear::attach);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.mixture.GasPassThrough::attach);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.block.entity.ProductionMonitor::attach);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.safety.ToxicGas::maskKeepsGasOut);
        net.createkombinat.safety.ToxicGas.registerCloudStyles();
        modEventBus.addListener(net.createkombinat.dcs.DcsPackets::register);
        net.createkombinat.registry.CEThermal.register(modEventBus);
        net.createkombinat.registry.CEMixtures.register(modEventBus);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.block.ColumnLadder::climbSound);
        CEFluids.register(modEventBus);
        net.createkombinat.registry.CEProcessFluids.register(modEventBus);
        net.createkombinat.registry.CEProcessBlocks.register(modEventBus);
        modEventBus.addListener(net.createkombinat.block.entity.RadiatorBlockEntity::registerCapabilities);
        net.createkombinat.registry.CECompressor.register(modEventBus);
        net.createkombinat.registry.CESharedChemicals.register(modEventBus);
        net.createkombinat.registry.CEMetals.register(modEventBus);
        net.createkombinat.registry.CEWorldgen.register(modEventBus);
        net.createkombinat.registry.CEWetProcessing.register(modEventBus);
        net.createkombinat.registry.CEGasifier.register(modEventBus);
        net.createkombinat.compat.WaterGasBurner.register(modEventBus);
        net.createkombinat.registry.CEChlorAlkali.register(modEventBus);
        net.createkombinat.registry.CEFuelCell.register(modEventBus);
        net.createkombinat.registry.CEBattery.register(modEventBus);
        net.createkombinat.registry.CESafety.register(modEventBus);
        net.createkombinat.compat.electro.ElectroDevices.register(modEventBus);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.event.PlantStructureEvents::changed);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.transport.PipeConnections::changed);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.event.PlantStructureEvents::unloaded);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.event.FacilityAchievements::tick);
        net.createkombinat.registry.CEWaterTreatment.register(modEventBus);
        net.createkombinat.registry.CEBuildingMaterials.register(modEventBus);
        net.createkombinat.registry.CEElectrolysis.register(modEventBus);
        modEventBus.addListener(net.createkombinat.block.entity.HorizontalTankBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createkombinat.block.entity.CryogenicTankBlockEntity::registerCapabilities);
        net.createkombinat.registry.CEReactor.register(modEventBus);
        net.createkombinat.registry.CEHeating.register(modEventBus);
        net.createkombinat.registry.CETransmission.register(modEventBus);
        net.createkombinat.registry.CEDistillation.register(modEventBus);
        modEventBus.addListener(net.createkombinat.block.entity.FractionatingColumnBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createkombinat.block.entity.ReactorMachineBlockEntity::registerCapabilities);
        net.createkombinat.registry.CEOstwaldFluids.register(modEventBus);
        net.createkombinat.registry.CEPetroFluids.register(modEventBus);
        CEBlocks.register(modEventBus);
        CEBlockEntityTypes.register(modEventBus);
        CEItems.register(modEventBus);
        net.createkombinat.registry.CEWorldFluids.register(modEventBus);
        net.createkombinat.registry.CEGasBuckets.register(modEventBus);
        net.createkombinat.registry.CEPortableTools.register(modEventBus);
        net.createkombinat.registry.CEFluidBottles.register(modEventBus);
        net.createkombinat.registry.CEAgriculture.register(modEventBus);
        net.createkombinat.registry.CEPressureInfrastructure.register(modEventBus);
        net.createkombinat.registry.CEForcedDraftCooler.register(modEventBus);
        net.createkombinat.registry.CETurbomachine.register(modEventBus);
        net.createkombinat.registry.CEReciprocating.register(modEventBus);
        net.createkombinat.registry.CEAirSeparation.register(modEventBus);
        net.createkombinat.registry.CECarbonization.register(modEventBus);
        net.createkombinat.registry.CEVault.register(modEventBus);
        net.createkombinat.registry.CEAssembly.register(modEventBus);
        CECreativeModeTabs.register(modEventBus);
        modEventBus.addListener(CEItems::registerFluidCapabilities);
        modEventBus.addListener(net.createkombinat.registry.CEWorldFluids::registerCapabilities);
        CERecipeTypes.register(modEventBus);
        net.createkombinat.recipe.StateFluidIngredient.register(modEventBus);
        modEventBus.addListener(net.createkombinat.block.entity.TankCasingBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createkombinat.block.entity.DirectContactCoolerBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createkombinat.block.entity.PlantFluidTankBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createkombinat.block.entity.SmartControlPipeBlockEntity::registerCapabilities);
        modEventBus.addListener(net.createkombinat.thermal.VesselNode::registerCapabilities);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.chemistry.ChemicalSpeciesRegistry::attach);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.chemistry.ContinuousReactions::attach);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.createkombinat.chemistry.ContinuousReactions::onLevelTick);
        net.createkombinat.registry.CELegacyIds.register(modEventBus);
        net.createkombinat.registry.LegacyIdMigration.register(modEventBus);
    }

    public static ResourceLocation location(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
