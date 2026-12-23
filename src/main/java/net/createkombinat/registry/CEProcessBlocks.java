package net.createkombinat.registry;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.*;
import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CentrifugalTurbomachineBlock;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.CoolingFanBlock;
import net.createkombinat.block.CoolingFanShroudBlock;
import net.createkombinat.block.entity.CoolingFanBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class CEProcessBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<CoolerRadiatorBlock> COOLER_RADIATOR = BLOCKS.registerBlock("closed_cooling_tower_layer", CoolerRadiatorBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredBlock<CoolerRadiatorBlock> OPEN_COOLING_RADIATOR = BLOCKS.registerBlock("open_cooling_tower_layer", CoolerRadiatorBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredBlock<CoolingFanBlock> COOLING_FAN = BLOCKS.registerBlock("cooling_fan", CoolingFanBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredBlock<CoolingFanShroudBlock> COOLING_FAN_SHROUD = BLOCKS.registerBlock("cooling_fan_shroud", CoolingFanShroudBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().dynamicShape().forceSolidOn());
    public static final DeferredBlock<CentrifugalTurbomachineBlock> CENTRIFUGAL_COMPRESSOR = BLOCKS.registerBlock("centrifugal_compressor", properties -> new CentrifugalTurbomachineBlock(properties, false), CETurbomachine.properties());
    public static final DeferredBlock<net.createkombinat.block.DirectContactCoolerBlock> DIRECT_CONTACT_COOLER = BLOCKS.registerBlock("direct_contact_cooler", net.createkombinat.block.DirectContactCoolerBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    static {
        BLOCKS.addAlias(CreateKombinat.location("expansion_turbine"), CreateKombinat.location("centrifugal_compressor"));
        ITEMS.addAlias(CreateKombinat.location("expansion_turbine"), CreateKombinat.location("centrifugal_compressor"));
        ITEMS.registerSimpleBlockItem(DIRECT_CONTACT_COOLER);
        ITEMS.registerItem("centrifugal_compressor", properties -> new net.createkombinat.block.CentrifugalTurbomachineItem(CENTRIFUGAL_COMPRESSOR.get(), properties));
        // Old worlds: the centrifugal turbomachine (compressor and expander in one) becomes the compressor.
        BLOCKS.addAlias(CreateKombinat.location("centrifugal_turbomachine"), CreateKombinat.location("centrifugal_compressor"));
        ITEMS.addAlias(CreateKombinat.location("centrifugal_turbomachine"), CreateKombinat.location("centrifugal_compressor"));
        ITEMS.registerItem("closed_cooling_tower_layer", properties -> new net.createkombinat.item.CoolingTowerItem(COOLER_RADIATOR.get(), properties));
        ITEMS.registerItem("open_cooling_tower_layer", properties -> new net.createkombinat.item.CoolingTowerItem(OPEN_COOLING_RADIATOR.get(), properties));
        ITEMS.registerSimpleBlockItem(COOLING_FAN);
    }
    public static final DeferredItem<net.createkombinat.item.ShroudedCoolingFanItem> SHROUDED_COOLING_FAN = ITEMS.registerItem("shrouded_cooling_fan", net.createkombinat.item.ShroudedCoolingFanItem::new);
    public static final Supplier<BlockEntityType<CoolingFanBlockEntity>> COOLING_FAN_ENTITY = TYPES.register("cooling_fan", () ->
        BlockEntityType.Builder.of(CoolingFanBlockEntity::new, COOLING_FAN.get()).build(null));
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.RadiatorBlockEntity>> COOLER_RADIATOR_DRIVE = TYPES.register("closed_cooling_tower_layer", () ->
        BlockEntityType.Builder.of(net.createkombinat.block.entity.RadiatorBlockEntity::new, COOLER_RADIATOR.get(), OPEN_COOLING_RADIATOR.get()).build(null));
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.DirectContactCoolerBlockEntity>> DIRECT_CONTACT_COOLER_ENTITY = TYPES.register("direct_contact_cooler", () ->
        BlockEntityType.Builder.of(net.createkombinat.block.entity.DirectContactCoolerBlockEntity::new, DIRECT_CONTACT_COOLER.get()).build(null));
    public static void register(IEventBus bus) { BLOCKS.register(bus); ITEMS.register(bus); TYPES.register(bus); }
}
