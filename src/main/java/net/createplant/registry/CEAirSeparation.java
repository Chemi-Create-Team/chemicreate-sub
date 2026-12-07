package net.createplant.registry;

import java.util.function.Supplier;
import net.createplant.CreatePlant;
import net.createplant.block.MolecularSieveAdsorberBlock;
import net.createplant.block.MolecularSieveAdsorberItem;
import net.createplant.block.MolecularSieveAdsorberPartBlock;
import net.createplant.block.entity.MolecularSieveAdsorberBlockEntity;
import net.createplant.block.entity.MolecularSieveAdsorberPartBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Air separation plant parts: the molecular sieve adsorber (controller at the skid middle cell, eight invisible parts). */
public final class CEAirSeparation {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreatePlant.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreatePlant.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreatePlant.MOD_ID);
    public static final DeferredBlock<MolecularSieveAdsorberBlock> MOLECULAR_SIEVE_ADSORBER = BLOCKS.registerBlock("molecular_sieve_adsorber", MolecularSieveAdsorberBlock::new, CETurbomachine.properties());
    public static final DeferredBlock<MolecularSieveAdsorberPartBlock> PART = BLOCKS.registerBlock("molecular_sieve_adsorber_part", MolecularSieveAdsorberPartBlock::new, CETurbomachine.properties());
    public static final DeferredItem<MolecularSieveAdsorberItem> ITEM = ITEMS.registerItem("molecular_sieve_adsorber", properties -> new MolecularSieveAdsorberItem(MOLECULAR_SIEVE_ADSORBER.get(), properties));
    public static final Supplier<BlockEntityType<MolecularSieveAdsorberBlockEntity>> CONTROLLER_ENTITY = TYPES.register("molecular_sieve_adsorber",
        () -> BlockEntityType.Builder.of(MolecularSieveAdsorberBlockEntity::new, MOLECULAR_SIEVE_ADSORBER.get()).build(null));
    public static final Supplier<BlockEntityType<MolecularSieveAdsorberPartBlockEntity>> PART_ENTITY = TYPES.register("molecular_sieve_adsorber_part",
        () -> BlockEntityType.Builder.of(MolecularSieveAdsorberPartBlockEntity::new, PART.get()).build(null));

    private CEAirSeparation() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CONTROLLER_ENTITY.get(), MolecularSieveAdsorberBlockEntity::port);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PART_ENTITY.get(), MolecularSieveAdsorberPartBlockEntity::port);
        });
    }
}
