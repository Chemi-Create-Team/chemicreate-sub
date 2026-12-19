package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.MolecularSieveAdsorberBlock;
import net.createkombinat.block.MolecularSieveAdsorberItem;
import net.createkombinat.block.MolecularSieveAdsorberPartBlock;
import net.createkombinat.block.entity.MolecularSieveAdsorberBlockEntity;
import net.createkombinat.block.entity.MolecularSieveAdsorberPartBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Air separation plant parts: the molecular sieve adsorber (controller at the skid middle cell, eight invisible parts). */
public final class CEAirSeparation {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<MolecularSieveAdsorberBlock> MOLECULAR_SIEVE_ADSORBER = BLOCKS.registerBlock("molecular_sieve_adsorber", MolecularSieveAdsorberBlock::new, CETurbomachine.properties());
    public static final DeferredBlock<MolecularSieveAdsorberPartBlock> PART = BLOCKS.registerBlock("molecular_sieve_adsorber_part", MolecularSieveAdsorberPartBlock::new, CETurbomachine.properties());
    public static final DeferredItem<MolecularSieveAdsorberItem> ITEM = ITEMS.registerItem("molecular_sieve_adsorber", properties -> new MolecularSieveAdsorberItem(MOLECULAR_SIEVE_ADSORBER.get(), properties));
    public static final Supplier<BlockEntityType<MolecularSieveAdsorberBlockEntity>> CONTROLLER_ENTITY = TYPES.register("molecular_sieve_adsorber",
        () -> BlockEntityType.Builder.of(MolecularSieveAdsorberBlockEntity::new, MOLECULAR_SIEVE_ADSORBER.get()).build(null));
    public static final Supplier<BlockEntityType<MolecularSieveAdsorberPartBlockEntity>> PART_ENTITY = TYPES.register("molecular_sieve_adsorber_part",
        () -> BlockEntityType.Builder.of(MolecularSieveAdsorberPartBlockEntity::new, PART.get()).build(null));

    public static final DeferredBlock<net.createkombinat.block.PlateFinHeatExchangerBlock> PLATE_FIN_HEAT_EXCHANGER = BLOCKS.registerBlock("plate_fin_heat_exchanger", net.createkombinat.block.PlateFinHeatExchangerBlock::new,
        net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> PLATE_FIN_ITEM = ITEMS.registerSimpleBlockItem(PLATE_FIN_HEAT_EXCHANGER);
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity>> PLATE_FIN_ENTITY = TYPES.register("plate_fin_heat_exchanger",
        () -> BlockEntityType.Builder.of(net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity::new, PLATE_FIN_HEAT_EXCHANGER.get()).build(null));

    private CEAirSeparation() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener(net.createkombinat.block.entity.PlateFinHeatExchangerBlockEntity::registerCapabilities);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CONTROLLER_ENTITY.get(), MolecularSieveAdsorberBlockEntity::port);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PART_ENTITY.get(), MolecularSieveAdsorberPartBlockEntity::port);
        });
    }
}
