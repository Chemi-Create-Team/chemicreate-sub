package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.BatteryChemistry;
import net.createkombinat.block.BatteryTerminalBlock;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.createkombinat.item.BatteryBlockItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Lead-acid battery banks: a box of casings under a terminal that joins the Electro Energetics circuit. */
public final class CEBattery {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<Block> LEAD_ACID_CASING = casing("lead_acid_battery_casing");
    public static final DeferredBlock<BatteryTerminalBlock> LEAD_ACID_TERMINAL = terminal("lead_acid_battery_terminal", BatteryChemistry.LEAD_ACID);
    public static final DeferredItem<BatteryBlockItem> EMPTY_LEAD_ACID_BATTERY = ITEMS.register("empty_lead_acid_battery", () -> new BatteryBlockItem(LEAD_ACID_TERMINAL.get(), new Item.Properties(), false));
    public static final Supplier<BlockEntityType<BatteryTerminalBlockEntity>> TERMINAL_ENTITY = TYPES.register("battery_terminal",
        () -> BlockEntityType.Builder.of(BatteryTerminalBlockEntity::new, LEAD_ACID_TERMINAL.get()).build(null));
    private CEBattery() { }

    private static DeferredBlock<Block> casing(String name) {
        var block = BLOCKS.registerSimpleBlock(name, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredBlock<BatteryTerminalBlock> terminal(String name, BatteryChemistry chemistry) {
        var block = BLOCKS.registerBlock(name, properties -> new BatteryTerminalBlock(properties, chemistry), BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
        ITEMS.register(name, () -> new BatteryBlockItem(block.get(), new Item.Properties(), true));
        return block;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);ITEMS.register(bus);TYPES.register(bus);
        bus.addListener(BatteryTerminalBlockEntity::registerCapabilities);
    }
}
